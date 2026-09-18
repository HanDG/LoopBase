package com.loopbase.channel.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * 凭证解绑裁决 IT（计划 T14 / §4a 平台级第 2 项·解绑形态）：权限矩阵、显式 target 查询
 * 与全量审计（target 身份 + 受影响租户清单 + 证据类型与描述）、非 ACTIVE / 已 UNBOUND
 * 重复解绑拒绝（不重复留痕）、证据契约（仅 WRITTEN_RECORD / IN_PERSON_VERIFICATION 且
 * 描述非空）、解绑后 MINIAPP 会话失效、重绑（同 openid / 新 openid 认领窗口）FIRST_BIND
 * 成功且角色保持、OPENID_CONFLICT 处置出口、并发/锁内重验交错（至多一个成功、零重复
 * 审计、零半完成状态）。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true（scripts/backend-pg-tests.sh 传入）时执行；
 * 条件注解必须标在本具体类（JUnit 不沿超类查找条件注解，见 AbstractPostgresIT javadoc）。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase",
                "spring.datasource.password=loopbase",
                "loopbase.admin.bootstrap-phone=13900009000"})
class CredentialUnbindIT extends AbstractPostgresIT {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private SessionService sessionService;

    // ---------------------------------------------------------------- helpers

    private ResponseEntity<Map<String, Object>> exchange(HttpMethod method, String path,
                                                         Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        HttpEntity<Object> entity = body == null ? new HttpEntity<>(headers) : new HttpEntity<>(body, headers);
        return rest.exchange(path, method, entity,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private ResponseEntity<Map<String, Object>> get(String path, String token) {
        return exchange(HttpMethod.GET, path, null, token);
    }

    private ResponseEntity<Map<String, Object>> post(String path, Object body, String token) {
        return exchange(HttpMethod.POST, path, body, token);
    }

    private static int status(ResponseEntity<?> response) {
        return response.getStatusCode().value();
    }

    /** Jackson 反序列化数字为 Integer——统一转 long 集合（受影响租户断言）。 */
    private static Set<Long> longSetOf(Object value) {
        Set<Long> ids = new HashSet<>();
        for (Object id : (List<?>) value) {
            ids.add(((Number) id).longValue());
        }
        return ids;
    }

    private long insertIdentity(String phone) throws SQLException {
        exec("INSERT INTO identity(phone, status) VALUES ('" + phone + "', 'ACTIVE')", "插入身份 " + phone);
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private long identityIdByPhone(String phone) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private void insertActiveGrant(long identityId) throws SQLException {
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) VALUES ("
                + identityId + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')", "插入 active 管理员授权");
    }

    private long insertTenant(String name) throws SQLException {
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('" + name + "', 'DENTAL', 'ACTIVE')",
                "插入租户 " + name);
        return Long.parseLong(queryStrings(
                "SELECT id FROM tenant WHERE name = '" + name + "'").get(0));
    }

    /** 直插角色行（测试素材，不经 API——本 IT 只验解绑裁决面）。 */
    private void insertRole(long identityId, long tenantId, String roleType) throws SQLException {
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + identityId + ", " + tenantId + ", '" + roleType + "', 'ACTIVE')",
                "插入角色 " + roleType + "@" + tenantId);
    }

    /** 全权管理员 PC 会话 token（PLATFORM_ADMIN，channel=PC）。 */
    private String adminToken(long identityId) {
        return sessionService.issue(new SessionService.IssueSpec(identityId,
                SessionKind.PLATFORM_ADMIN, false, null, null, null, null, SessionChannel.PC, null)).token();
    }

    /** 管理员就绪：身份 + active grant + 全权 PC 会话（token + 身份 id）。 */
    private record AdminReady(String token, long identityId) {
    }

    private AdminReady adminReady(String phone) throws SQLException {
        long identityId = insertIdentity(phone);
        insertActiveGrant(identityId);
        return new AdminReady(adminToken(identityId), identityId);
    }

    /** 小程序绑定（FIRST_BIND 或预置身份认领）：返回响应体（token/凭证 id）。 */
    private ResponseEntity<Map<String, Object>> bind(String openid, String phone) {
        return post("/api/auth/miniapp/bind", Map.of("code", "dev:openid:" + openid, "phone", phone), null);
    }

    private long credentialIdByOpenid(String openid) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM wechat_credential WHERE openid = '" + openid + "'").get(0));
    }

    private List<String> auditRows(String opCode) throws SQLException {
        return queryStrings("SELECT op_code || '|' || scope || '|' || operator_kind || '|' "
                + "|| operator_identity_id || '|' || target_identity_id || '|' "
                + "|| COALESCE(affected_tenant_ids::text, '') || '|' "
                + "|| COALESCE(evidence_type, '') || '|' || COALESCE(evidence_description, '') "
                + "|| '|' || COALESCE(params_summary, '') FROM admin_audit WHERE op_code = '"
                + opCode + "' ORDER BY id");
    }

    // ------------------------------------------------------------ 验收：权限矩阵

    /** 权限矩阵：无会话 401；无 grant 的 PLATFORM 会话 / 租户会话 / 受限会话均 403；全权管理员可达服务层。 */
    @Test
    void nonAdminSessionsRejected() throws SQLException {
        AdminReady admin = adminReady("13900013001");
        // 管理员通过守卫（查询无该手机号 → 服务层 400；解绑不存在凭证 → 服务层 409）
        assertEquals(400, status(get("/api/admin/identities?phone=13900000000", admin.token())),
                "全权管理员查询可达服务层（无记录 400）");
        assertEquals(409, status(post("/api/admin/credentials/999999/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "x"), admin.token())),
                "全权管理员解绑可达服务层（不存在 409）");

        assertEquals(401, status(get("/api/admin/identities?phone=13900000000", null)), "无会话 401");
        assertEquals(401, status(post("/api/admin/credentials/999999/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "x"), null)), "无会话 401");

        long plain = insertIdentity("13900013002");
        String plainToken = sessionService.issue(new SessionService.IssueSpec(plain,
                SessionKind.PLATFORM, false, null, null, null, null, SessionChannel.PC, null)).token();
        assertEquals(403, status(get("/api/admin/identities?phone=13900000000", plainToken)),
                "无 grant 的普通平台会话 403");
        assertEquals(403, status(post("/api/admin/credentials/999999/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "x"), plainToken)),
                "无 grant 的普通平台会话 403");

        long tenantId = insertTenant("解绑矩阵租户");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + plain + ", " + tenantId + ", 'OWNER', 'ACTIVE')", "直插老板角色");
        String tenantToken = sessionService.issue(new SessionService.IssueSpec(plain,
                SessionKind.TENANT, false, tenantId, RoleType.OWNER, 0L, 0L,
                SessionChannel.MINIAPP, null)).token();
        assertEquals(403, status(get("/api/admin/identities?phone=13900000000", tenantToken)),
                "租户会话 403");

        String restrictedToken = sessionService.issue(new SessionService.IssueSpec(plain,
                SessionKind.PLATFORM, true, null, null, null, null, SessionChannel.PC, null)).token();
        assertEquals(403, status(get("/api/admin/identities?phone=13900000000", restrictedToken)),
                "受限会话 403");
    }

    // ---------------------------------------------------- 验收：正向解绑 + 全量审计

    /** 正向：查询视图 → 解绑 200 → 凭证 UNBOUND + unbound_at → 平台审计（target 身份、受影响租户清单、证据）。 */
    @Test
    void activeCredentialUnboundWithFullAudit() throws SQLException {
        AdminReady admin = adminReady("13900013101");
        ResponseEntity<Map<String, Object>> bound = bind("o-t14-happy", "13900013102");
        assertEquals(200, status(bound), "目标身份绑定成功: " + bound);
        long targetId = identityIdByPhone("13900013102");
        long credentialId = credentialIdByOpenid("o-t14-happy");
        long tenantA = insertTenant("受影响租户A");
        long tenantB = insertTenant("受影响租户B");
        insertRole(targetId, tenantA, "OWNER");
        insertRole(targetId, tenantB, "FRONTDESK");

        // 查询视图（显式 target = 手机号）
        ResponseEntity<Map<String, Object>> view =
                get("/api/admin/identities?phone=13900013102", admin.token());
        assertEquals(200, status(view), "按手机号查询身份及其凭证: " + view);
        Map<String, Object> body = view.getBody();
        Map<?, ?> identity = (Map<?, ?>) body.get("identity");
        assertEquals(targetId, ((Number) identity.get("id")).longValue(), "视图身份 = 目标身份");
        assertEquals("ACTIVE", identity.get("status"));
        assertEquals(Set.of(tenantA, tenantB), longSetOf(body.get("affectedTenantIds")),
                "受影响租户清单（去重升序）");
        List<?> credentials = (List<?>) body.get("credentials");
        assertEquals(1, credentials.size(), "视图凭证列表");
        Map<?, ?> credentialView = (Map<?, ?>) credentials.get(0);
        assertEquals(credentialId, ((Number) credentialView.get("id")).longValue());
        assertEquals("MINIAPP", credentialView.get("application"));
        assertEquals("o-t14-happy", credentialView.get("openid"));
        assertEquals("ACTIVE", credentialView.get("status"));

        // 解绑裁决
        ResponseEntity<Map<String, Object>> unbound = post("/api/admin/credentials/" + credentialId + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "携纸质营业执照到店核验"), admin.token());
        assertEquals(200, status(unbound), "解绑成功: " + unbound);

        assertEquals(List.of("UNBOUND"), queryStrings(
                "SELECT status FROM wechat_credential WHERE id = " + credentialId), "凭证置 UNBOUND");
        String unboundAt = queryStrings(
                "SELECT unbound_at::text FROM wechat_credential WHERE id = " + credentialId).get(0);
        assertFalse(unboundAt == null || unboundAt.isBlank() || "null".equals(unboundAt),
                "unbound_at 已记录: " + unboundAt);

        // 平台审计：target 身份 + 受影响租户清单 + 证据类型与描述
        List<String> audits = auditRows("CREDENTIAL_UNBIND");
        assertEquals(1, audits.size(), "恰好一条解绑审计");
        String audit = audits.get(0);
        assertTrue(audit.startsWith("CREDENTIAL_UNBIND|PLATFORM|IDENTITY|" + admin.identityId()
                + "|" + targetId), "审计操作人/目标/域: " + audit);
        assertTrue(audit.contains("{" + Math.min(tenantA, tenantB) + "," + Math.max(tenantA, tenantB) + "}"),
                "受影响租户清单（去重升序）: " + audit);
        assertTrue(audit.contains("WRITTEN_RECORD|携纸质营业执照到店核验"), "证据类型与描述落审计: " + audit);
        assertTrue(audit.contains("credentialId=" + credentialId), "params_summary 锚定凭证: " + audit);

        // 视图刷新：凭证可见为 UNBOUND（已解绑留痕行不阻塞展示）
        ResponseEntity<Map<String, Object>> view2 =
                get("/api/admin/identities?phone=13900013102", admin.token());
        assertEquals(200, status(view2));
        Map<?, ?> credential2 = (Map<?, ?>) ((List<?>) view2.getBody().get("credentials")).get(0);
        assertEquals("UNBOUND", credential2.get("status"), "解绑后视图凭证状态 UNBOUND");
        assertNotNull(credential2.get("unboundAt"), "解绑时间可见");
    }


    // ---------------------------------------------- 验收：非 ACTIVE / 重复解绑拒绝

    /** 已解绑凭证重复解绑 / 非 ACTIVE 凭证 → 409，不重复留痕、不重复撤会话。 */
    @Test
    void nonActiveOrRepeatedUnbindRejected() throws SQLException {
        AdminReady admin = adminReady("13900013201");
        ResponseEntity<Map<String, Object>> bound = bind("o-t14-repeat", "13900013202");
        assertEquals(200, status(bound), "目标绑定成功: " + bound);
        long credentialId = credentialIdByOpenid("o-t14-repeat");

        assertEquals(200, status(post("/api/admin/credentials/" + credentialId + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "首次解绑"), admin.token())), "首次解绑成功");

        assertEquals(409, status(post("/api/admin/credentials/" + credentialId + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "重复解绑"), admin.token())),
                "已解绑凭证再次解绑 409");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'CREDENTIAL_UNBIND'"),
                "重复解绑不重复留痕");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = (SELECT identity_id FROM wechat_credential "
                        + "WHERE id = " + credentialId + ") AND revoked = true"),
                "重复解绑不重复撤会话");

        // 非 ACTIVE（直接置 UNBOUND 的素材凭证）→ 409 且零新审计
        ResponseEntity<Map<String, Object>> bound2 = bind("o-t14-preunbound", "13900013203");
        assertEquals(200, status(bound2), "第二目标绑定成功: " + bound2);
        long preId = credentialIdByOpenid("o-t14-preunbound");
        exec("UPDATE wechat_credential SET status = 'UNBOUND', unbound_at = now() WHERE id = " + preId,
                "素材：预置 UNBOUND 凭证");
        assertEquals(409, status(post("/api/admin/credentials/" + preId + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "x"), admin.token())),
                "非 ACTIVE 凭证解绑 409");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'CREDENTIAL_UNBIND'"),
                "非 ACTIVE 解绑不落审计");
    }

    // ------------------------------------------------------ 验收：证据契约（§4a）

    /** 证据契约：仅 WRITTEN_RECORD / IN_PERSON_VERIFICATION 且描述非空（≤500）→ 缺失/非法/空/过长一律 400，凭证零变化、零审计。 */
    @Test
    void evidenceContractRejected() throws SQLException {
        AdminReady admin = adminReady("13900013301");
        ResponseEntity<Map<String, Object>> bound = bind("o-t14-evidence", "13900013302");
        assertEquals(200, status(bound), "目标绑定成功: " + bound);
        long credentialId = credentialIdByOpenid("o-t14-evidence");

        List<Map<String, Object>> rejected = List.of(
                Map.of("description", "只有描述无类型"),
                Map.of("evidenceType", "EMAIL_RECEIPT", "description", "非法类型"),
                Map.of("evidenceType", "WRITTEN_RECORD"),
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "   "),
                Map.of("evidenceType", "IN_PERSON_VERIFICATION", "description", "x".repeat(501)));
        for (Map<String, Object> bad : rejected) {
            assertEquals(400, status(post("/api/admin/credentials/" + credentialId + "/unbind",
                    bad, admin.token())), "证据契约拒绝: " + bad);
        }

        assertEquals(List.of("ACTIVE"), queryStrings(
                "SELECT status FROM wechat_credential WHERE id = " + credentialId), "凭证原样 ACTIVE");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'CREDENTIAL_UNBIND'"),
                "证据拒绝零审计");
        // 合法类型（IN_PERSON_VERIFICATION 也在接受闭集）
        assertEquals(200, status(post("/api/admin/credentials/" + credentialId + "/unbind",
                Map.of("evidenceType", "IN_PERSON_VERIFICATION", "description", "当面核验身份证"), admin.token())),
                "IN_PERSON_VERIFICATION 合法");
    }

    // ------------------------------------------------ 验收：解绑后 MINIAPP 会话失效

    /** 解绑单事务撤销该身份全部 MINIAPP 通道会话：旧小程序 token 立即 401，会话行置 revoked。 */
    @Test
    void miniappSessionsRevokedAfterUnbind() throws SQLException {
        AdminReady admin = adminReady("13900013401");
        ResponseEntity<Map<String, Object>> bound = bind("o-t14-session", "13900013402");
        assertEquals(200, status(bound), "目标绑定成功: " + bound);
        long targetId = identityIdByPhone("13900013402");
        long credentialId = credentialIdByOpenid("o-t14-session");
        String miniappToken = (String) bound.getBody().get("token");
        assertEquals(200, status(get("/api/me", miniappToken)), "解绑前旧小程序 token 有效");

        assertEquals(200, status(post("/api/admin/credentials/" + credentialId + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "老板微信更换"), admin.token())),
                "解绑成功");

        assertEquals(401, status(get("/api/me", miniappToken)), "解绑后旧小程序 token 401");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + targetId
                        + " AND channel = 'MINIAPP' AND revoked = true AND revoked_at IS NOT NULL"),
                "该身份 MINIAPP 会话全部撤销并记录 revoked_at");
    }

    // ------------------------------------------------ 验收：重绑闭环（§3a / 契约 5-6）

    /** 解绑后同 openid 重绑 FIRST_BIND 成功：凭证新 active 行、身份不变、角色保持。 */
    @Test
    void rebindSameOpenidSucceedsKeepingRoles() throws SQLException {
        AdminReady admin = adminReady("13900013501");
        ResponseEntity<Map<String, Object>> bound = bind("o-t14-rebind", "13900013502");
        assertEquals(200, status(bound), "首绑成功: " + bound);
        long targetId = identityIdByPhone("13900013502");
        long oldCredentialId = credentialIdByOpenid("o-t14-rebind");
        long tenantA = insertTenant("重绑租户A");
        long tenantB = insertTenant("重绑租户B");
        insertRole(targetId, tenantA, "OWNER");
        insertRole(targetId, tenantB, "FRONTDESK");

        assertEquals(200, status(post("/api/admin/credentials/" + oldCredentialId + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "换绑闭环"), admin.token())), "解绑成功");

        ResponseEntity<Map<String, Object>> rebound = bind("o-t14-rebind", "13900013502");
        assertEquals(200, status(rebound), "解绑后同 openid 重绑 FIRST_BIND 成功: " + rebound);
        assertEquals(targetId, identityIdByPhone("13900013502"), "身份不变");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE openid = 'o-t14-rebind' AND identity_id = "
                        + targetId + " AND status = 'ACTIVE'"), "同 openid 恰好一条新 active 凭证行");
        assertEquals(List.of("2"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = " + targetId),
                "UNBOUND 留痕 + 新 ACTIVE 行（同 openid 重绑不冲突）");
        assertEquals(List.of("2"), queryStrings(
                "SELECT count(*) FROM role WHERE identity_id = " + targetId + " AND status = 'ACTIVE'"),
                "角色保持（两租户 active 角色不丢失）");
    }

    /** OPENID_CONFLICT 处置出口：解绑冲突凭证后，原目标身份可成功重绑（契约 8）。 */
    @Test
    void openidConflictResolvedByUnbind() throws SQLException {
        AdminReady admin = adminReady("13900013601");
        assertEquals(200, status(bind("o-t14-shared", "13900013602")), "A 先绑定 openid");
        long identityA = identityIdByPhone("13900013602");
        long credentialA = credentialIdByOpenid("o-t14-shared");

        // B 以同一 openid 声明另一手机号 → OPENID_CONFLICT 拒绝（v1 统一 400，不泄露类别）
        ResponseEntity<Map<String, Object>> conflict =
                post("/api/auth/miniapp/bind", Map.of("code", "dev:openid:o-t14-shared", "phone", "13900013603"), null);
        assertEquals(400, status(conflict), "冲突 openid 拒绝: " + conflict);
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13900013603'"), "冲突身份不建档");

        // 管理员解绑冲突凭证 → B 重绑成功（OPENID_CONFLICT 处置出口）
        assertEquals(200, status(post("/api/admin/credentials/" + credentialA + "/unbind",
                Map.of("evidenceType", "IN_PERSON_VERIFICATION", "description", "柜台当面核验"), admin.token())),
                "解绑冲突凭证");
        ResponseEntity<Map<String, Object>> rebound =
                post("/api/auth/miniapp/bind", Map.of("code", "dev:openid:o-t14-shared", "phone", "13900013603"), null);
        assertEquals(200, status(rebound), "解绑后冲突 openid 可被原目标身份重绑: " + rebound);
        assertEquals(identityIdByPhone("13900013603"), Long.parseLong(queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE openid = 'o-t14-shared' AND status = 'ACTIVE'")
                .get(0)), "openid 已归属 B 身份");
        assertEquals(List.of("UNBOUND"), queryStrings(
                "SELECT status FROM wechat_credential WHERE id = " + credentialA), "A 凭证留 UNBOUND 痕");
    }

    /** 认领窗口正例（§3a 接受边界，非缺陷）：解绑后、原持有人重绑前，另一微信号声明同手机号 FIRST_BIND 成功且角色保持。 */
    @Test
    void claimWindowAnotherOpenidBindsSamePhone() throws SQLException {
        AdminReady admin = adminReady("13900013701");
        assertEquals(200, status(bind("o-t14-claim-a", "13900013702")), "A 绑定手机号 P");
        long identityA = identityIdByPhone("13900013702");
        long tenantA = insertTenant("认领租户");
        insertRole(identityA, tenantA, "OWNER");
        long credentialA = credentialIdByOpenid("o-t14-claim-a");

        assertEquals(200, status(post("/api/admin/credentials/" + credentialA + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "手机号转交"), admin.token())), "解绑");

        // 另一 openid 声明同一手机号：认领窗口内 FIRST_BIND 成功（同身份、角色保留）
        ResponseEntity<Map<String, Object>> claimed = bind("o-t14-claim-c", "13900013702");
        assertEquals(200, status(claimed), "另一微信号认领同手机号成功（§3a 边界）: " + claimed);
        assertEquals(identityA, identityIdByPhone("13900013702"), "认领落入同一身份");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM role WHERE identity_id = " + identityA + " AND status = 'ACTIVE'"),
                "角色保持");
        assertEquals(List.of("o-t14-claim-c"), queryStrings(
                "SELECT openid FROM wechat_credential WHERE identity_id = " + identityA
                        + " AND status = 'ACTIVE'"), "新 openid 为 active 凭证");
    }

    // ------------------------------------------------ 验收：并发 / 锁内重验交错

    /** 并发双解绑：身份行锁串行化，至多一个成功；零重复审计、零半完成状态。 */
    @Test
    void concurrentUnbindSingleWinner() throws Exception {
        AdminReady admin = adminReady("13900013801");
        ResponseEntity<Map<String, Object>> bound = bind("o-t14-race", "13900013802");
        assertEquals(200, status(bound), "目标绑定成功: " + bound);
        long targetId = identityIdByPhone("13900013802");
        long credentialId = credentialIdByOpenid("o-t14-race");
        String token = admin.token();

        CountDownLatch locked = new CountDownLatch(1);
        LockTxn holder = holdLockThen(
                "SELECT status FROM identity WHERE id = " + targetId + " FOR UPDATE",
                "UPDATE identity SET status = status WHERE id = " + targetId,
                "identity", 1, locked);
        assertTrue(locked.await(10, TimeUnit.SECONDS), "持锁事务已取得行锁");

        CopyOnWriteArrayList<Integer> statuses = new CopyOnWriteArrayList<>();
        Thread first = new Thread(() -> statuses.add(status(post("/api/admin/credentials/"
                + credentialId + "/unbind", Map.of("evidenceType", "WRITTEN_RECORD", "description", "并发A"),
                token))));
        Thread second = new Thread(() -> statuses.add(status(post("/api/admin/credentials/"
                + credentialId + "/unbind", Map.of("evidenceType", "WRITTEN_RECORD", "description", "并发B"),
                token))));
        first.start();
        second.start();
        joinQuietly(first);
        joinQuietly(second);
        assertTrue(holder.failures.isEmpty(), "持锁事务无异常: " + holder.failures);

        assertEquals(List.of(200, 409), statuses.stream().sorted().toList(),
                "并发双解绑至多一个成功（另一 409）");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'CREDENTIAL_UNBIND'"),
                "并发下仅一条解绑审计（败者零留痕）");
        assertEquals(List.of("UNBOUND"), queryStrings(
                "SELECT status FROM wechat_credential WHERE id = " + credentialId));
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + targetId + " AND revoked = true"),
                "仅胜者撤会话（败者零副作用）");
    }

    /** 锁内重验：持锁事务把凭证置 UNBOUND 并提交后，在途解绑锁后重验必见新值 → 409 且零副作用。 */
    @Test
    void concurrentUnbindReVerifiesAfterConcurrentUnbind() throws Exception {
        AdminReady admin = adminReady("13900013901");
        ResponseEntity<Map<String, Object>> bound = bind("o-t14-reverify", "13900013902");
        assertEquals(200, status(bound), "目标绑定成功: " + bound);
        long targetId = identityIdByPhone("13900013902");
        long credentialId = credentialIdByOpenid("o-t14-reverify");

        // 持锁事务：锁身份行 + 直接把凭证置 UNBOUND（等价于并发已提交的解绑）→ 提交
        CountDownLatch locked = new CountDownLatch(1);
        LockTxn holder = holdLockThen(
                "SELECT status FROM identity WHERE id = " + targetId + " FOR UPDATE",
                "UPDATE wechat_credential SET status = 'UNBOUND', unbound_at = now() WHERE id = "
                        + credentialId, "identity", 1, locked);
        assertTrue(locked.await(10, TimeUnit.SECONDS), "持锁事务已取得行锁");

        ResponseEntity<Map<String, Object>> unbound = post("/api/admin/credentials/" + credentialId + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "交错重验"), admin.token());
        joinQuietly(holder.thread);
        assertTrue(holder.failures.isEmpty(), "持锁事务无异常: " + holder.failures);

        assertEquals(409, status(unbound), "锁后重验见 UNBOUND → 拒绝");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'CREDENTIAL_UNBIND'"),
                "重验失败零审计（不重复留痕）");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + targetId + " AND revoked = true"),
                "重验失败零撤会话（不重复撤销）");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + targetId),
                "首绑会话原样保留");
    }

    // ---------------------------------------------------------- 并发模板（复用既有 IT 模板）

    /** 持锁交错事务（线程 + 异常收集，LoginConfirmationIT 模板移植）。 */
    private record LockTxn(Thread thread, List<Throwable> failures) {
    }

    /**
     * 持锁交错事务：独立 JDBC 事务执行 lockSql 取行锁 → updateSql（须为真实 UPDATE——
     * 分配 xid，纯 FOR UPDATE 不分配，等待者无从探测）→ latch（已持锁——被测调用的锁前
     * 读必见旧值）→ 等待 ≥minWaiters 个被测事务阻塞在本事务行锁上（pg_locks：xid 等待 ∨
     * 同表 tuple 锁等待）→ commit（此后被测调用的锁后重验必见新值）。阻塞即其锁前读
     * 已完成（读后才会发后续语句）。两个同步点把交错钉死。
     */
    private LockTxn holdLockThen(String lockSql, String updateSql, String relation,
                                 long minWaiters, CountDownLatch locked) {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> {
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.executeQuery(lockSql);
                    st.executeUpdate(updateSql);
                    locked.countDown();
                    awaitNBlockedOnOurLock(st, relation, minWaiters);
                }
                conn.commit();
            } catch (Throwable e) {
                failures.add(e);
                locked.countDown();
            }
        });
        t.start();
        return new LockTxn(t, failures);
    }

    /** 等待 ≥minWaiters 个被测事务阻塞在本事务行锁上（xid 等待 ∨ 同表 tuple 锁等待链；
     * 50ms 轮询 / 10s 超时显式失败，不留假阳性窗口）。 */
    private static void awaitNBlockedOnOurLock(Statement st, String relation, long minWaiters)
            throws Exception {
        String sql = "SELECT count(DISTINCT l.pid) FROM pg_locks l"
                + " WHERE NOT l.granted AND l.pid <> pg_backend_pid()"
                + " AND ( (l.locktype = 'tuple' AND l.relation = '" + relation + "'::regclass)"
                + "    OR (l.locktype = 'transactionid' AND l.transactionid::text = txid_current()::text) )";
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try (ResultSet rs = st.executeQuery(sql)) {
                rs.next();
                if (rs.getLong(1) >= minWaiters) {
                    return;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError(minWaiters + " 个被测事务 10s 内未阻塞在本事务锁上——交错未固定，"
                + "本测试不得以未确认的时序出结果");
    }

    private static void joinQuietly(Thread thread) throws InterruptedException {
        thread.join(TimeUnit.SECONDS.toMillis(30));
        assertFalse(thread.isAlive(), "被测请求线程 30s 未结束——疑似死锁");
    }
}
