package com.loopbase.channel.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * 身份合并 IT（计划 T15 / §4a 平台级第 3 项·合并形态）：合并预检（只读）+ 单事务执行
 * （按 id 升序锁双方 identity 行、锁内重验、凭证行 identity_id→keep 且行 id 不变、
 * from→MERGED 释放手机号、角色去重 keep 的 active 优先、from 全部会话撤销、
 * from 手机号 PENDING 邀请失效(MERGED)、IDENTITY_MERGE 双身份审计）与各拒绝面
 * （keep 已 MERGED / from 持 active 管理授权 / 同应用双 ACTIVE 凭证冲突——后者写
 * IDENTITY_MERGE_REJECTED 处置出口审计，随后 T14 解绑 → 重合并成功）、MERGED
 * 终态拒绝 login/session/bind、合并后手机号重声明 = 新身份、三个写点注入失败整体回滚、
 * 双合并单胜者、merge-vs-bind 两个真实交错（合并先提交 → 暂停的绑定锁内见 MERGED 拒绝、
 * 绑定先提交 → 合并锁内吸收其凭证）。P1 修复回归：grant-vs-merge 三个真实交错（合并先
 * 提交 → 在途授予锁内重验见 MERGED 拒绝——零僵尸 grant / 零审计 / 零会话副作用、在位计数
 * 不被 MERGED 污染；授予先提交 → 合并锁内见 from 持 active 管理授权拒绝——零合并；同一
 * 管理员并发授予与合并 → 死锁回归：审计先行 + 仅 grantee 行锁使死锁边不可达，合并推进
 * 完整、授予锁内重验 409；操作人=keep、grantee=from 且 from.id&lt;keep.id → case-2 反序
 * 向死锁回归：双行 id 升序（操作人 NOKU + grantee FU）使中间态互持不可能，合并推进
 * 完整、授予锁内重验 409）。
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
class MergeIT extends AbstractPostgresIT {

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

    /** 与 uk_identity_phone_active 同口径：定位该号非 MERGED 身份（合并后同号可并存
     * MERGED 留痕行 + 新 ACTIVE 行——重声明必须取新行）。 */
    private long identityIdByPhone(String phone) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "' AND status <> 'MERGED'").get(0));
    }

    private void insertActiveGrant(long identityId) throws SQLException {
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) VALUES ("
                + identityId + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')", "插入 active 管理员授权");
    }

    private long grantIdOf(long identityId) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM platform_admin_grant WHERE grantee_identity_id = " + identityId
                        + " ORDER BY id LIMIT 1").get(0));
    }

    private long insertTenant(String name) throws SQLException {
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('" + name + "', 'DENTAL', 'ACTIVE')",
                "插入租户 " + name);
        return Long.parseLong(queryStrings(
                "SELECT id FROM tenant WHERE name = '" + name + "'").get(0));
    }

    /** 直插角色行（测试素材，不经 API——本 IT 只验合并面）。 */
    private void insertRole(long identityId, long tenantId, String roleType) throws SQLException {
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + identityId + ", " + tenantId + ", '" + roleType + "', 'ACTIVE')",
                "插入角色 " + roleType + "@" + tenantId);
    }

    /** 直插邀请行（created_by_identity_id 必填 FK）。 */
    private void insertInvitation(long tenantId, String phone, String status, String reason,
                                  long createdByIdentityId) throws SQLException {
        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, invalidate_reason,"
                + " invalidated_at, created_by_identity_id) VALUES (" + tenantId + ", '" + phone
                + "', 'FRONTDESK', '" + status + "', "
                + (reason == null ? "NULL" : "'" + reason + "'") + ", "
                + ("INVALIDATED".equals(status) ? "now()" : "NULL") + ", " + createdByIdentityId + ")",
                "插入邀请 " + phone);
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

    private static String precheckPath(String fromPhone, String keepPhone) {
        return "/api/admin/identities/merge/precheck?fromPhone=" + fromPhone + "&keepPhone=" + keepPhone;
    }

    private static Map<String, Object> mergeBody(String fromPhone, String keepPhone) {
        return Map.of("fromPhone", fromPhone, "keepPhone", keepPhone);
    }

    // ------------------------------------------------------------ 验收：权限矩阵

    /** 权限矩阵：无会话 401；无 grant 的 PLATFORM 会话 / 租户会话 / 受限会话均 403；全权管理员可达服务层。 */
    @Test
    void nonAdminSessionsRejected() throws SQLException {
        AdminReady admin = adminReady("13900015101");
        // 管理员通过守卫（预检/执行均可达服务层：不存在手机号 → 400）
        assertEquals(400, status(get(precheckPath("13900000000", "13900000001"), admin.token())),
                "全权管理员预检可达服务层（无记录 400）");
        assertEquals(400, status(post("/api/admin/identities/merge",
                mergeBody("13900000000", "13900000001"), admin.token())),
                "全权管理员执行可达服务层（无记录 400）");

        assertEquals(401, status(get(precheckPath("13900000000", "13900000001"), null)), "无会话预检 401");
        assertEquals(401, status(post("/api/admin/identities/merge",
                mergeBody("13900000000", "13900000001"), null)), "无会话执行 401");

        long plain = insertIdentity("13900015102");
        String plainToken = sessionService.issue(new SessionService.IssueSpec(plain,
                SessionKind.PLATFORM, false, null, null, null, null, SessionChannel.PC, null)).token();
        assertEquals(403, status(get(precheckPath("13900000000", "13900000001"), plainToken)),
                "无 grant 的普通平台会话预检 403");
        assertEquals(403, status(post("/api/admin/identities/merge",
                mergeBody("13900000000", "13900000001"), plainToken)),
                "无 grant 的普通平台会话执行 403");

        long tenantId = insertTenant("合并矩阵租户");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + plain + ", " + tenantId + ", 'OWNER', 'ACTIVE')", "直插老板角色");
        String tenantToken = sessionService.issue(new SessionService.IssueSpec(plain,
                SessionKind.TENANT, false, tenantId, RoleType.OWNER, 0L, 0L,
                SessionChannel.MINIAPP, null)).token();
        assertEquals(403, status(get(precheckPath("13900000000", "13900000001"), tenantToken)),
                "租户会话预检 403");

        String restrictedToken = sessionService.issue(new SessionService.IssueSpec(plain,
                SessionKind.PLATFORM, true, null, null, null, null, SessionChannel.PC, null)).token();
        assertEquals(403, status(get(precheckPath("13900000000", "13900000001"), restrictedToken)),
                "受限会话预检 403");
    }

    // ------------------------------------------------ 验收：参数契约（缺失/相同/不存在）

    /** 参数契约：手机号缺失（任一）/ 相同 / 无平台身份 → 400，零审计。 */
    @Test
    void missingOrSameParamsRejected() throws SQLException {
        AdminReady admin = adminReady("13900015201");
        String token = admin.token();

        assertEquals(400, status(get("/api/admin/identities/merge/precheck", token)), "双缺 400");
        assertEquals(400, status(get("/api/admin/identities/merge/precheck?fromPhone=13900000001", token)),
                "缺 keepPhone 400");
        assertEquals(400, status(get("/api/admin/identities/merge/precheck?keepPhone=13900000001", token)),
                "缺 fromPhone 400");
        assertEquals(400, status(post("/api/admin/identities/merge", Map.of(), token)), "空请求体 400");
        assertEquals(400, status(post("/api/admin/identities/merge",
                Map.of("fromPhone", "13900000001"), token)), "缺 keepPhone 400");
        assertEquals(400, status(post("/api/admin/identities/merge",
                mergeBody("13900000001", "13900000001"), token)), "相同手机号 400");
        assertEquals(400, status(post("/api/admin/identities/merge",
                mergeBody("13900000001", "13900000002"), token)), "无平台身份 400");

        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code IN ('IDENTITY_MERGE','IDENTITY_MERGE_REJECTED')"),
                "参数拒绝零审计");
    }

    // ---------------------------------------------------- 验收：无冲突合并 + 全量审计

    /** 无冲突合并全量：预检只读视图 → 执行 200 → 凭证行 id 不变全迁 keep、from MERGED、
     * 手机号释放、角色去重（唯一迁 / 重复停用保留 / DISABLED 留 from）、from 会话撤销且
     * keep 会话保留、from 号 PENDING 邀请失效(MERGED) 且其余邀请原样、IDENTITY_MERGE
     * 双身份审计（target=keep、受影响租户并集、params 双手机号）。 */
    @Test
    void conflictFreeMergeSucceeds() throws SQLException {
        AdminReady admin = adminReady("13900015301");
        String token = admin.token();

        // 素材：from A（1 ACTIVE + 1 UNBOUND 凭证、角色、会话、邀请）、keep K（角色、会话、邀请）
        ResponseEntity<Map<String, Object>> boundA = bind("o-m3-a", "13900015302");
        assertEquals(200, status(boundA), "from 绑定成功: " + boundA);
        long A = identityIdByPhone("13900015302");
        String oldAToken = (String) boundA.getBody().get("token");
        long credentialActive = credentialIdByOpenid("o-m3-a");
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status, unbound_at) VALUES ("
                + A + ", 'MINIAPP', 'o-m3-unbound', 'UNBOUND', now())", "from 的 UNBOUND 留痕凭证");
        long credentialUnbound = Long.parseLong(queryStrings(
                "SELECT id FROM wechat_credential WHERE openid = 'o-m3-unbound'").get(0));

        long K = insertIdentity("13900015303");
        String keepToken = sessionService.issue(new SessionService.IssueSpec(K,
                SessionKind.PLATFORM, false, null, null, null, null, SessionChannel.PC, null)).token();

        long t1 = insertTenant("合并租户A");
        long t2 = insertTenant("合并租户B");
        long t3 = insertTenant("合并租户C");
        long t4 = insertTenant("合并租户D");
        long t5 = insertTenant("合并租户E");
        insertRole(A, t1, "OWNER");          // 唯一 → 迁 keep
        insertRole(A, t2, "FRONTDESK");      // 唯一 → 迁 keep
        insertRole(A, t3, "OWNER");          // 与 keep 重复 → 停用保留在 from 下
        insertRole(A, t4, "FRONTDESK");      // 先插 ACTIVE 再停用 = from 的 DISABLED 留痕行
        insertRole(K, t3, "OWNER");          // keep 的 active 优先
        insertRole(K, t5, "OWNER");          // keep 独有，不动
        exec("UPDATE role SET status = 'DISABLED' WHERE identity_id = " + A
                + " AND tenant_id = " + t4 + " AND role_type = 'FRONTDESK'",
                "from 的 DISABLED 留痕角色");
        insertInvitation(t1, "13900015302", "PENDING", null, A);   // from 号待确认 → 失效
        insertInvitation(t2, "13900015303", "PENDING", null, K);   // keep 号待确认 → 不动
        insertInvitation(t3, "13900015302", "CONSUMED", null, A);  // from 号已消费 → 不动

        // 预检（只读视图）
        ResponseEntity<Map<String, Object>> pre =
                get(precheckPath("13900015302", "13900015303"), token);
        assertEquals(200, status(pre), "预检成功: " + pre);
        Map<String, Object> preBody = pre.getBody();
        assertEquals(A, ((Number) ((Map<?, ?>) preBody.get("from")).get("id")).longValue(), "预检 from");
        assertEquals("ACTIVE", ((Map<?, ?>) preBody.get("from")).get("status"));
        assertEquals(K, ((Number) ((Map<?, ?>) preBody.get("keep")).get("id")).longValue(), "预检 keep");
        assertEquals("ACTIVE", ((Map<?, ?>) preBody.get("keep")).get("status"));
        assertEquals(List.of(), preBody.get("conflicts"), "无冲突");
        assertEquals(true, preBody.get("mergeable"), "前置条件满足");
        assertEquals(Set.of(t1, t2, t3, t4, t5), longSetOf(preBody.get("affectedTenantIds")),
                "预检受影响租户 = 双方并集（含 from 的 DISABLED 留痕行）");

        // 执行合并
        assertEquals(200, status(post("/api/admin/identities/merge",
                mergeBody("13900015302", "13900015303"), token)), "合并成功");

        // 身份：from MERGED、keep ACTIVE
        assertEquals(List.of("MERGED"), queryStrings("SELECT status FROM identity WHERE id = " + A), "from 置 MERGED");
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + K), "keep 原样 ACTIVE");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13900015302' AND status <> 'MERGED'"),
                "from 手机号已释放（不再参与定位）");

        // 凭证：全部行迁 keep，行 id 不变，无新行
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE id = " + credentialActive),
                "ACTIVE 凭证行迁 keep（行 id 不变）");
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE id = " + credentialUnbound),
                "UNBOUND 留痕凭证行同样迁 keep（行 id 不变）");
        assertEquals(List.of("2"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id IN (" + A + ", " + K + ")"),
                "零新增/零删除凭证行");

        // 角色：唯一迁、重复停用保留、DISABLED 留 from、keep 原样
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM role WHERE identity_id = " + A + " AND status = 'ACTIVE'"),
                "from 无 active 角色残留");
        assertEquals(List.of("4"), queryStrings(
                "SELECT count(*) FROM role WHERE identity_id = " + K + " AND status = 'ACTIVE'"),
                "keep 收 4 条 active 角色（t1/t2 迁入 + t3/t5 原有）");
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM role WHERE tenant_id = " + t1 + " AND role_type = 'OWNER'"),
                "唯一角色迁 keep");
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM role WHERE tenant_id = " + t2 + " AND role_type = 'FRONTDESK'"),
                "唯一角色迁 keep（FRONTDESK）");
        assertEquals(List.of("DISABLED"), queryStrings(
                "SELECT status FROM role WHERE identity_id = " + A + " AND tenant_id = " + t3
                        + " AND role_type = 'OWNER'"),
                "重复角色停用并保留在 from 下（keep 的 active 优先）");
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM role WHERE tenant_id = " + t3 + " AND role_type = 'OWNER'"
                        + " AND status = 'ACTIVE'"),
                "keep 的 active 角色原样");
        assertEquals(List.of(String.valueOf(A)), queryStrings(
                "SELECT identity_id FROM role WHERE tenant_id = " + t4 + " AND role_type = 'FRONTDESK'"),
                "from 的 DISABLED 留痕角色留在 from 下");
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM role WHERE tenant_id = " + t5 + " AND role_type = 'OWNER'"),
                "keep 独有角色不动");

        // 会话：from 全部撤销、keep 原样有效
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + A + " AND revoked = true"),
                "from 会话全部撤销");
        assertEquals(200, status(get("/api/me", keepToken)), "keep 会话不受合并影响");
        assertEquals(401, status(get("/api/me", oldAToken)), "from 旧会话 401");

        // 邀请：from 号 PENDING 失效(MERGED)、keep 号 PENDING 原样、from 号已消费原样
        assertEquals(List.of("INVALIDATED"), queryStrings(
                "SELECT status FROM invitation WHERE phone = '13900015302' AND tenant_id = " + t1),
                "from 号 PENDING 邀请失效");
        assertEquals(List.of("MERGED"), queryStrings(
                "SELECT invalidate_reason FROM invitation WHERE phone = '13900015302' AND tenant_id = " + t1),
                "失效原因 MERGED");
        assertEquals(List.of("PENDING"), queryStrings(
                "SELECT status FROM invitation WHERE phone = '13900015303' AND tenant_id = " + t2),
                "keep 号 PENDING 邀请原样");
        assertEquals(List.of("CONSUMED"), queryStrings(
                "SELECT status FROM invitation WHERE phone = '13900015302' AND tenant_id = " + t3),
                "from 号已消费邀请原样");

        // 审计：恰好一条 IDENTITY_MERGE，target=keep，受影响租户并集，params 双身份
        List<String> audits = auditRows("IDENTITY_MERGE");
        assertEquals(1, audits.size(), "恰好一条合并审计");
        String audit = audits.get(0);
        assertTrue(audit.startsWith("IDENTITY_MERGE|PLATFORM|IDENTITY|" + admin.identityId() + "|" + K),
                "审计操作人/域/target=keep: " + audit);
        assertTrue(audit.contains("{" + t1 + "," + t2 + "," + t3 + "," + t4 + "," + t5 + "}"),
                "受影响租户并集: " + audit);
        assertTrue(audit.contains("fromId=" + A + ",fromPhone=13900015302,keepId=" + K
                + ",keepPhone=13900015303"), "双身份 params 锚定: " + audit);
    }

    // ---------------------------------------------------- 验收：MERGED 终态拒绝

    /** MERGED 身份拒绝 login/session/bind：合并后 from 旧会话 401、新签发会话 401（MERGED
     * 状态校验）、PC 登录用已释放手机号 401、绑定用已释放手机号 + 新 openid 建档为全新身份
     * （v19 重声明——凭证/角色/授权不随手机号转移）。 */
    @Test
    void mergedIdentityRejectsLoginSessionBind() throws SQLException {
        AdminReady admin = adminReady("13900015401");
        String token = admin.token();
        ResponseEntity<Map<String, Object>> bound = bind("o-m4-a", "13900015402");
        assertEquals(200, status(bound), "from 绑定成功: " + bound);
        long A = identityIdByPhone("13900015402");
        String oldAToken = (String) bound.getBody().get("token");
        long K = insertIdentity("13900015403");
        assertEquals(200, status(post("/api/admin/identities/merge",
                mergeBody("13900015402", "13900015403"), token)), "合并成功");

        // login / session / bind 全拒绝（MERGED 终态）
        assertEquals(401, status(get("/api/me", oldAToken)), "from 旧会话 401（合并已撤销）");
        String issued = sessionService.issue(new SessionService.IssueSpec(A,
                SessionKind.PLATFORM, false, null, null, null, null, SessionChannel.PC, null)).token();
        assertEquals(401, status(get("/api/me", issued)),
                "合并后为 from 新签发的会话也 401（validateRow 身份状态拒绝）");
        assertEquals(401, status(post("/api/auth/login/pc", Map.of("phone", "13900015402"), null)),
                "PC 登录用已释放手机号 401（无 ACTIVE 身份）");

        // 手机号释放 → 新 openid 重声明 = 全新身份（凭证/角色不随号码转移）
        ResponseEntity<Map<String, Object>> redeclared = bind("o-m4-b", "13900015402");
        assertEquals(200, status(redeclared), "已释放手机号重声明成功（新身份）: " + redeclared);
        long B = identityIdByPhone("13900015402");
        assertTrue(B != A, "重声明建档为全新身份（非原 MERGED 行）");
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + B),
                "新身份 ACTIVE");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE openid = 'o-m4-b' AND identity_id = " + B),
                "新 openid 凭证落在新身份下");
    }

    // ------------------------------------------------------ 验收：前置条件拒绝

    /** from 持 active 管理授权 → 预检列冲突、执行 409，零变化、零审计。 */
    @Test
    void fromActiveGrantRejected() throws SQLException {
        AdminReady admin = adminReady("13900015501");
        String token = admin.token();
        // from = 管理员本人（持 active grant）且绑有凭证——管理员不能合并自己的身份
        assertEquals(200, status(bind("o-m5-a", "13900015501")), "管理员身份绑凭证: ");
        long A = identityIdByPhone("13900015501");
        long K = insertIdentity("13900015502");

        ResponseEntity<Map<String, Object>> pre = get(precheckPath("13900015501", "13900015502"), token);
        assertEquals(200, status(pre));
        List<?> conflicts = (List<?>) pre.getBody().get("conflicts");
        assertTrue(conflicts.stream().map(c -> (Map<?, ?>) c)
                        .anyMatch(c -> "FROM_ACTIVE_GRANT".equals(c.get("type"))),
                "预检列出 from 持 active 授权冲突: " + conflicts);
        assertEquals(false, pre.getBody().get("mergeable"), "不可合并");

        assertEquals(409, status(post("/api/admin/identities/merge",
                mergeBody("13900015501", "13900015502"), token)), "执行 409");
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + A),
                "from 原样 ACTIVE");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = " + A),
                "from 凭证原样");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code IN ('IDENTITY_MERGE','IDENTITY_MERGE_REJECTED')"),
                "授权冲突拒绝零审计");
    }

    /** keep 已 MERGED → 预检列冲突、执行 409（任意状态定位 + 锁内重验），来源零变化；
     * 拒绝本身零审计（仅初始合并建档 MERGED 终态的成功审计）。 */
    @Test
    void keepMergedRejected() throws SQLException {
        AdminReady admin = adminReady("13900015601");
        String token = admin.token();
        // 先造一个普通身份 X（绑凭证、无授权），以 K 为来源合并进 X——合并置来源为
        // MERGED，故 K 成为 MERGED 终态（X 保持 ACTIVE 并保留其凭证）
        assertEquals(200, status(bind("o-m6-x", "13900015602")), "X 绑定: ");
        long K = insertIdentity("13900015603");
        assertEquals(200, status(post("/api/admin/identities/merge",
                mergeBody("13900015603", "13900015602"), token)), "先把 K 合并为 MERGED 终态");

        // 新来源身份 C（绑凭证、无授权）尝试并入已 MERGED 的 K
        assertEquals(200, status(bind("o-m6-c", "13900015604")), "第三身份绑定: ");
        long fromC = identityIdByPhone("13900015604");

        ResponseEntity<Map<String, Object>> pre =
                get(precheckPath("13900015604", "13900015603"), token);
        assertEquals(200, status(pre));
        List<?> conflicts = (List<?>) pre.getBody().get("conflicts");
        assertTrue(conflicts.stream().map(c -> (Map<?, ?>) c)
                        .anyMatch(c -> "KEEP_MERGED".equals(c.get("type"))),
                "预检列出 keep 已合并冲突: " + conflicts);
        assertEquals(false, pre.getBody().get("mergeable"), "不可合并");

        assertEquals(409, status(post("/api/admin/identities/merge",
                mergeBody("13900015604", "13900015603"), token)), "执行 409");
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + fromC),
                "来源原样 ACTIVE");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = " + fromC),
                "来源凭证原样");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE_REJECTED'"),
                "keep 已合并拒绝零处置审计");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"),
                "仅初始合并（K→X 建档 MERGED 终态）的成功审计");
    }

    /** 凭证冲突处置闭环：同应用双 ACTIVE → 预检列冲突、执行 409 + IDENTITY_MERGE_REJECTED
     * 处置出口审计（双身份 + reason）、零变化；随后 T14 解绑一方 → 重合并成功。 */
    @Test
    void credentialConflictRejectedThenUnbindThenRemerge() throws SQLException {
        AdminReady admin = adminReady("13900015701");
        String token = admin.token();
        assertEquals(200, status(bind("o-m7-a", "13900015702")), "from 绑定: ");
        long A = identityIdByPhone("13900015702");
        long credentialA = credentialIdByOpenid("o-m7-a");
        assertEquals(200, status(bind("o-m7-k", "13900015703")), "keep 绑定: ");
        long K = identityIdByPhone("13900015703");
        long credentialK = credentialIdByOpenid("o-m7-k");

        // 预检：同应用双 ACTIVE 冲突
        ResponseEntity<Map<String, Object>> pre =
                get(precheckPath("13900015702", "13900015703"), token);
        assertEquals(200, status(pre));
        List<?> conflicts = (List<?>) pre.getBody().get("conflicts");
        assertTrue(conflicts.stream().map(c -> (Map<?, ?>) c)
                        .anyMatch(c -> "SAME_APP_BOTH_ACTIVE".equals(c.get("type"))),
                "预检列出同应用双 ACTIVE 冲突: " + conflicts);
        assertEquals(false, pre.getBody().get("mergeable"), "不可合并");

        // 执行 409 + 处置出口审计
        assertEquals(409, status(post("/api/admin/identities/merge",
                mergeBody("13900015702", "13900015703"), token)), "执行 409");
        List<String> rejections = auditRows("IDENTITY_MERGE_REJECTED");
        assertEquals(1, rejections.size(), "恰好一条拒绝审计（处置出口）");
        String rejection = rejections.get(0);
        assertTrue(rejection.startsWith("IDENTITY_MERGE_REJECTED|PLATFORM|IDENTITY|"
                + admin.identityId() + "|" + K), "拒绝审计 target=keep: " + rejection);
        assertTrue(rejection.contains("fromId=" + A + ",fromPhone=13900015702,keepId=" + K
                + ",keepPhone=13900015703,reason=SAME_APP_BOTH_ACTIVE:MINIAPP"),
                "拒绝审计双身份 + 原因: " + rejection);
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"), "零成功审计");

        // 零变化
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + A));
        assertEquals(List.of(String.valueOf(A)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE id = " + credentialA));
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE id = " + credentialK));
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + A + " AND revoked = true"),
                "from 会话原样");

        // 处置出口：T14 解绑 keep 凭证 → 重合并成功
        assertEquals(200, status(post("/api/admin/credentials/" + credentialK + "/unbind",
                Map.of("evidenceType", "WRITTEN_RECORD", "description", "合并前置解绑"), token)),
                "T14 解绑冲突凭证");
        assertEquals(200, status(post("/api/admin/identities/merge",
                mergeBody("13900015702", "13900015703"), token)), "解绑后重合并成功");
        assertEquals(List.of("MERGED"), queryStrings("SELECT status FROM identity WHERE id = " + A));
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE id = " + credentialA));
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE id = " + credentialK),
                "UNBOUND 留痕行同样迁 keep");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"), "重合并落成功审计");
    }

    // ------------------------------------------------ 验收：失败注入整体回滚

    /** 三个写点各注入一次失败（首写=凭证迁移、中写=角色去重、末写=审计 INSERT——同事务
     * 边界内任意一步失败整体回滚）：HTTP 500 + 身份/凭证/角色/会话/邀请/审计全零变化。 */
    @Test
    void writeFailureAtEachStepRollsBackEntireMerge() throws SQLException {
        AdminReady admin = adminReady("13900015801");
        String token = admin.token();
        ResponseEntity<Map<String, Object>> bound = bind("o-m8-a", "13900015802");
        assertEquals(200, status(bound), "from 绑定: ");
        long A = identityIdByPhone("13900015802");
        long K = insertIdentity("13900015803");
        long tenant = insertTenant("注入租户");
        insertRole(A, tenant, "OWNER");
        insertInvitation(tenant, "13900015802", "PENDING", null, A);
        String oldAToken = (String) bound.getBody().get("token");

        exec("CREATE OR REPLACE FUNCTION t15_fail_merge() RETURNS trigger "
                + "LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 't15 injected failure'; END $$",
                "注入失败函数");
        try {
            for (String[] inject : List.of(
                    new String[] {"UPDATE", "wechat_credential"},
                    new String[] {"UPDATE", "role"},
                    new String[] {"INSERT", "admin_audit"})) {
                exec("CREATE TRIGGER t15_fail_trg BEFORE " + inject[0] + " ON " + inject[1]
                        + " FOR EACH ROW EXECUTE FUNCTION t15_fail_merge()",
                        "注入失败触发器 " + inject[1]);
                try {
                    assertEquals(500, status(post("/api/admin/identities/merge",
                            mergeBody("13900015802", "13900015803"), token)),
                            "注入点 " + inject[1] + " " + inject[0] + " → 500");
                } finally {
                    exec("DROP TRIGGER IF EXISTS t15_fail_trg ON " + inject[1], "清理触发器 " + inject[1]);
                }
                assertMergeZeroChange(A, K, "13900015802", tenant, oldAToken);
            }
        } finally {
            exec("DROP FUNCTION IF EXISTS t15_fail_merge()", "清理注入函数");
        }
    }

    /** 合并失败注入后的整体零变化断言（身份/凭证/角色/会话/邀请/审计）。 */
    private void assertMergeZeroChange(long A, long K, String fromPhone, long tenant, String oldAToken)
            throws SQLException {
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + A),
                "from 原样 ACTIVE");
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + K),
                "keep 原样 ACTIVE");
        assertEquals(List.of(String.valueOf(A)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE openid = 'o-m8-a'"),
                "凭证原样在 from 下");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM role WHERE identity_id = " + A + " AND status = 'ACTIVE'"),
                "角色原样");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + A + " AND revoked = true"),
                "from 会话零撤销");
        assertEquals(200, status(get("/api/me", oldAToken)), "from 会话仍有效");
        assertEquals(List.of("PENDING"), queryStrings(
                "SELECT status FROM invitation WHERE phone = '" + fromPhone + "' AND tenant_id = " + tenant),
                "邀请原样 PENDING");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code IN ('IDENTITY_MERGE','IDENTITY_MERGE_REJECTED')"),
                "零审计");
    }

    // ------------------------------------------------------ 验收：并发 / 锁内重验

    /** 并发双合并（同一 from 两个不同 keep）：身份行锁串行化，至多一个成功（败者锁内见
     * from 已 MERGED → 409），恰好一条成功审计、凭证只落一个 keep、零半完成状态。 */
    @Test
    void concurrentDoubleMergeSingleWinner() throws Exception {
        AdminReady admin = adminReady("13900015901");
        String token = admin.token();
        assertEquals(200, status(bind("o-m9-a", "13900015902")), "from 绑定: ");
        long A = identityIdByPhone("13900015902");   // 先建 → id 最小 → 两合并首把锁都在 A
        long K1 = insertIdentity("13900015903");
        long K2 = insertIdentity("13900015904");

        CopyOnWriteArrayList<Integer> statuses = new CopyOnWriteArrayList<>();
        Thread first = new Thread(() -> statuses.add(status(post("/api/admin/identities/merge",
                mergeBody("13900015902", "13900015903"), token))));
        Thread second = new Thread(() -> statuses.add(status(post("/api/admin/identities/merge",
                mergeBody("13900015902", "13900015904"), token))));
        first.start();
        second.start();
        joinQuietly(first);
        joinQuietly(second);

        assertEquals(List.of(200, 409), statuses.stream().sorted().toList(),
                "并发双合并至多一个成功（另一锁内见 MERGED → 409）");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"),
                "恰好一条成功审计");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE_REJECTED'"),
                "败者（from 已合并）不写拒绝审计——仅凭证冲突写处置出口审计");
        assertEquals(List.of("MERGED"), queryStrings("SELECT status FROM identity WHERE id = " + A));
        long owner = Long.parseLong(queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE openid = 'o-m9-a'").get(0));
        assertTrue(owner == K1 || owner == K2, "凭证只落一个 keep: " + owner);
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id IN (" + K1 + ", " + K2 + ")"),
                "另一 keep 零凭证");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + A + " AND revoked = true"),
                "仅胜者撤 from 会话");
    }

    /** merge-commit-first → 暂停的绑定在锁内重验见 MERGED 并拒绝（凭证零变化）：
     * 持锁事务以合并的 from→MERGED 写先提交（与绑定同一身份行锁协议），在途绑定定位 A 后
     * 阻塞在 A 的行锁上，苏醒后锁内重验 → BindingRejectedException。 */
    @Test
    void mergeVsBindMergeFirstPausedBindRejectsInLock() throws Exception {
        AdminReady admin = adminReady("13900016001");
        assertEquals(200, status(bind("o-m10-a", "13900016002")), "from 绑定: ");
        long A = identityIdByPhone("13900016002");

        // 持锁事务 = 合并先提交（其 from→MERGED 状态写；绑定与合并共用同一身份行锁）
        CountDownLatch locked = new CountDownLatch(1);
        LockTxn holder = holdLockThen(
                "SELECT status FROM identity WHERE id = " + A + " FOR UPDATE",
                "UPDATE identity SET status = 'MERGED' WHERE id = " + A + " AND status = 'ACTIVE'",
                "identity", 1, locked);
        assertTrue(locked.await(10, TimeUnit.SECONDS), "持锁事务已取得行锁");

        // 真实绑定在途：定位 A（读于合并提交前）后阻塞在 A 的行锁上
        CopyOnWriteArrayList<Integer> statuses = new CopyOnWriteArrayList<>();
        Thread binder = new Thread(() -> statuses.add(status(bind("o-m10-b", "13900016002"))));
        binder.start();
        joinQuietly(holder.thread);    // 持锁事务等 binder 阻塞后提交（merge-commit-first）
        joinQuietly(binder);           // binder 苏醒：锁内重验 MERGED → 拒绝
        assertTrue(holder.failures.isEmpty(), "持锁事务无异常: " + holder.failures);

        assertEquals(List.of(400), statuses, "暂停的绑定锁内重验见 MERGED → 拒绝（统一 400）");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE openid = 'o-m10-b'"),
                "被拒绑定零凭证变化");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13900016002' AND status = 'ACTIVE'"),
                "被拒绑定不建档新身份");
        assertEquals(List.of("MERGED"), queryStrings("SELECT status FROM identity WHERE id = " + A),
                "合并先提交置 MERGED（持锁事务的 from→MERGED 写）");
        assertEquals(List.of(String.valueOf(A)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE openid = 'o-m10-a'"),
                "原凭证仍记录于 from（凭证迁移面由正向 IT 覆盖）");
    }

    /** bind-commit-first → 合并锁内看到并发新增凭证并合法吸收（无同应用冲突时）：
     * K 行锁被持锁（合并第一把锁在 K，因 K.id < A.id）→ 合并阻塞期间真实绑定先行提交 →
     * 释放 K 后合并锁内重验吸收两行凭证（并发新增的 ACTIVE MINIAPP + 既有的 UNBOUND
     * 留痕行），无 ACTIVE 凭证留在 MERGED 下。素材口径：A 无 active 凭证（否则并发绑定
     * 会被 classify 拒为 REPLACE/ADD——同应用双 ACTIVE 结构性不可达，测试 7 单独覆盖）。 */
    @Test
    void mergeVsBindBindFirstMergeAssimilates() throws Exception {
        AdminReady admin = adminReady("13900016101");
        String token = admin.token();
        long K = insertIdentity("13900016103");            // 先建 K → K.id < A.id → 合并先锁 K
        long A = insertIdentity("13900016102");            // SQL 建档，无 active 凭证
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status, unbound_at) VALUES ("
                + A + ", 'OFFICE_ACCOUNT', 'o-m11-office', 'UNBOUND', now())",
                "from 的 UNBOUND 留痕凭证");

        // 持锁事务锁 K（合并的第一把行锁位置）→ 合并阻塞在 K 上，未及触碰 A
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdLockThenRelease(
                "SELECT status FROM identity WHERE id = " + K + " FOR UPDATE",
                "UPDATE identity SET status = status WHERE id = " + K,
                "identity", 1, locked, release);
        assertTrue(locked.await(10, TimeUnit.SECONDS), "持锁事务已取得行锁");

        CopyOnWriteArrayList<Integer> mergeStatuses = new CopyOnWriteArrayList<>();
        Thread merger = new Thread(() -> mergeStatuses.add(status(post("/api/admin/identities/merge",
                mergeBody("13900016102", "13900016103"), token))));
        merger.start();

        // 等合并阻塞在 K 的 tuple 锁上（合并与持锁事务是仅有的并发者）——之后绑定先行提交
        try (Connection probe = openConnection()) {
            awaitTupleWaiters(probe, "identity", 1);
        }
        assertEquals(200, status(bind("o-m11-b", "13900016102")), "绑定先行提交（bind-commit-first）");

        release.countDown();                               // 释放 K → 合并苏醒
        joinQuietly(holder.thread);
        joinQuietly(merger);
        assertTrue(holder.failures.isEmpty(), "持锁事务无异常: " + holder.failures);

        assertEquals(List.of(200), mergeStatuses, "合并锁内吸收并发绑定凭证");
        long credOffice = credentialIdByOpenid("o-m11-office");
        long credNew = credentialIdByOpenid("o-m11-b");
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE id = " + credOffice),
                "既有 UNBOUND 留痕凭证迁 keep（行 id 不变）");
        assertEquals(List.of(String.valueOf(K)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE id = " + credNew),
                "并发绑定新增凭证同样迁 keep（行 id 不变）");
        assertEquals(List.of("MERGED"), queryStrings("SELECT status FROM identity WHERE id = " + A));
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = " + A
                        + " AND status = 'ACTIVE'"),
                "无 ACTIVE 凭证留在 MERGED 身份下");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"), "单条成功审计");
    }

    // ------------------------------------------------ P1 修复回归：grant-vs-merge 两个真实交错

    /**
     * 交错 A（P1 残差复现）：merge-commit-first → 在途授予锁内重验见 MERGED 拒绝——零 grant /
     * 零 ADMIN_GRANT 审计 / 零会话副作用；MERGED 身份不贡献「在位管理员」计数（无僵尸 grant），
     * 停用最后一名真实管理员仍被拒绝。持锁事务以合并的 from→MERGED 写先提交（v3.1 行锁
     * 协议），在途授予定位 G 后阻塞在 G 行锁上（修复前阻塞点 = insertGrant 的 FK KEY SHARE，
     * 修复后 = 锁内重验的 FOR UPDATE——同一同步点），苏醒后锁内重验 → 409。
     */
    @Test
    void grantVsMergeMergeFirstPausedGrantRejectsInLock() throws Exception {
        AdminReady admin = adminReady("13900016201");
        long G = insertIdentity("13900016202");
        sessionService.issue(new SessionService.IssueSpec(G, SessionKind.PLATFORM,
                false, null, null, null, null, SessionChannel.PC, null));

        // 持锁事务 = 合并先提交（其 from→MERGED 状态写；授予与合并共用同一身份行锁协议）
        CountDownLatch locked = new CountDownLatch(1);
        LockTxn holder = holdLockThen(
                "SELECT status FROM identity WHERE id = " + G + " FOR UPDATE",
                "UPDATE identity SET status = 'MERGED' WHERE id = " + G + " AND status = 'ACTIVE'",
                "identity", 1, locked);
        assertTrue(locked.await(10, TimeUnit.SECONDS), "持锁事务已取得行锁");

        // 真实授予在途：定位 G（读于合并提交前）后阻塞在 G 行锁上
        CopyOnWriteArrayList<Integer> grantStatuses = new CopyOnWriteArrayList<>();
        Thread granter = new Thread(() -> grantStatuses.add(status(post("/api/admin/grants",
                Map.of("phone", "13900016202"), admin.token()))));
        granter.start();
        joinQuietly(holder.thread);    // 持锁事务等授予阻塞后提交（merge-commit-first）
        joinQuietly(granter);          // 授予苏醒：锁内重验 MERGED → 拒绝
        assertTrue(holder.failures.isEmpty(), "持锁事务无异常: " + holder.failures);

        assertEquals(List.of(409), grantStatuses, "在途授予锁内重验见 MERGED → 拒绝（零 grant）");
        assertEquals(List.of("MERGED"), queryStrings("SELECT status FROM identity WHERE id = " + G),
                "合并先提交置 MERGED（持锁事务的 from→MERGED 写）");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM platform_admin_grant WHERE grantee_identity_id = " + G),
                "零 grant——不产生指向 MERGED 身份的僵尸授权");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'ADMIN_GRANT'"), "零授予审计");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + G + " AND revoked = true"),
                "零会话副作用——预置平台会话未被触碰");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13900016202' AND status = 'ACTIVE'"),
                "被拒授予不建档新身份");
        // 僵尸污染反证：MERGED 身份不贡献在位计数 → 停用最后一名真实管理员仍被拒绝
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM platform_admin_grant WHERE status = 'ACTIVE'"),
                "在位计数仅含真实管理员（MERGED 身份零贡献）");
        assertEquals(409, status(post("/api/admin/grants/" + grantIdOf(admin.identityId()) + "/revoke",
                null, admin.token())), "拒绝停用最后一名真实管理员（僵尸 grant 未污染计数）");
        assertEquals(List.of("ACTIVE"), queryStrings(
                "SELECT status FROM platform_admin_grant WHERE grantee_identity_id = " + admin.identityId()),
                "admin 的 grant 保持 ACTIVE");
    }

    /**
     * 交错 B（P1 证据，合并侧收口）：grant-commit-first → 合并后续取锁（真实锁等待：持锁
     * 事务锁 from 行——合并首锁位置——阻塞合并至释放）锁内见 from 持 active 管理授权 →
     * 拒绝，零合并。断言：409、零 IDENTITY_MERGE 审计、from 不置 MERGED、keep 不受影响、
     * 授予的 ACTIVE grant 保持。
     */
    @Test
    void grantVsMergeGrantFirstMergeRejectsInLock() throws Exception {
        AdminReady admin = adminReady("13900016301");
        long G = insertIdentity("13900016302");   // from = 被授予身份（后建 → G.id > admin.id）
        long K = insertIdentity("13900016303");   // keep（后建 → G.id < K.id → 合并首锁 G）

        assertEquals(200, status(post("/api/admin/grants",
                Map.of("phone", "13900016302"), admin.token())), "授予先提交（G 持 ACTIVE grant）");

        // 持锁事务锁 G（合并首锁位置）→ 合并阻塞在 G 上，未及触碰其他行
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdLockThenRelease(
                "SELECT status FROM identity WHERE id = " + G + " FOR UPDATE",
                "UPDATE identity SET status = status WHERE id = " + G,
                "identity", 1, locked, release);
        assertTrue(locked.await(10, TimeUnit.SECONDS), "持锁事务已取得行锁");

        CopyOnWriteArrayList<Integer> mergeStatuses = new CopyOnWriteArrayList<>();
        Thread merger = new Thread(() -> mergeStatuses.add(status(post("/api/admin/identities/merge",
                mergeBody("13900016302", "13900016303"), admin.token()))));
        merger.start();
        try (Connection probe = openConnection()) {
            awaitTupleWaiters(probe, "identity", 1);   // 合并真实阻塞在 G 行锁上
        }
        release.countDown();                           // 释放 G → 合并苏醒
        joinQuietly(holder.thread);
        joinQuietly(merger);
        assertTrue(holder.failures.isEmpty(), "持锁事务无异常: " + holder.failures);

        assertEquals(List.of(409), mergeStatuses, "合并锁内见 from 持 active 管理授权 → 拒绝");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"), "零合并审计");
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + G),
                "from 不置 MERGED（零合并）");
        assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + K),
                "keep 不受影响");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM platform_admin_grant WHERE grantee_identity_id = " + G
                        + " AND status = 'ACTIVE'"),
                "授予的 ACTIVE grant 保持");
    }

    /**
     * 交错 C（P1 第二轮死锁回归——复审实证 40P01 边）：同一管理员 A 并发授予 F 与合并
     * (from=F, keep=K≠A)，A.id &lt; F.id &lt; K.id。持锁事务锁 K（合并第二把行锁：合并获 F 后
     * 阻塞于 K）→ 合并真实 API 持 F 阻塞 K；授予真实 API 随后发起：修复前（双行升序锁
     * 形态）持操作人 A 后阻塞于 F × 合并苏醒后尾部审计对操作人 A 取 KEY SHARE 互等成环
     * → PG 40P01 杀其一（500）。修复后（审计先行 + 仅 grantee 行锁）：授予对 A 至多持
     * 审计 KEY SHARE——与合并审计的 operator KEY SHARE 兼容共享，环不复存在：释放 K 后
     * 合并推进完整（F→MERGED），授予锁内重验 409（零 grant / 零 ADMIN_GRANT 审计）。
     * 断言 = 恰一侧语义成功 + 终态与其一侧语义一致 + 授予锁内重验拒绝（鉴别断言：修复
     * 前此断言必败——授予是死锁受害者 500 或赢家 200，绝非 409）。
     */
    @Test
    void grantVsMergeSameOperatorDeadlockRegression() throws Exception {
        AdminReady admin = adminReady("13900016401");   // A.id 最小
        long F = insertIdentity("13900016402");         // A.id < F.id：授予升序首锁 = 操作人行
        long K = insertIdentity("13900016403");         // F.id < K.id：合并首锁 = F

        // 持锁事务锁 K（合并第二把行锁位置）→ 合并获 F 后真实阻塞于 K
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdLockThenRelease(
                "SELECT status FROM identity WHERE id = " + K + " FOR UPDATE",
                "UPDATE identity SET status = status WHERE id = " + K,
                "identity", 1, locked, release);
        assertTrue(locked.await(10, TimeUnit.SECONDS), "持锁事务已取得行锁");

        CopyOnWriteArrayList<Integer> mergeStatuses = new CopyOnWriteArrayList<>();
        Thread merger = new Thread(() -> mergeStatuses.add(status(post("/api/admin/identities/merge",
                mergeBody("13900016402", "13900016403"), admin.token()))));
        merger.start();
        try (Connection probe = openConnection()) {
            awaitTupleWaiters(probe, "identity", 1);   // 合并已持 F、阻塞于 K
        }
        // 授予在途：持操作人 A 后阻塞于 F（merge 持有）——死锁成形前提（修复前持 A FOR
        // UPDATE；修复后持 A 审计 KEY SHARE，均阻塞于 F）
        CopyOnWriteArrayList<Integer> grantStatuses = new CopyOnWriteArrayList<>();
        Thread granter = new Thread(() -> grantStatuses.add(status(post("/api/admin/grants",
                Map.of("phone", "13900016402"), admin.token()))));
        granter.start();
        try (Connection probe = openConnection()) {
            awaitTupleWaiters(probe, "identity", 2);   // 授予亦真实阻塞于 F（合并持 F 等待 K）
        }
        release.countDown();                           // 释放 K → 合并苏醒
        joinQuietly(holder.thread);
        joinQuietly(merger);
        joinQuietly(granter);
        assertTrue(holder.failures.isEmpty(), "持锁事务无异常: " + holder.failures);

        // 恰一侧语义成功（死锁形态：PG 杀其一 → 另一侧 500；修复后：合并 200、授予 409）
        assertEquals(1, mergeStatuses.stream().filter(s -> s == 200).count()
                        + grantStatuses.stream().filter(s -> s == 200).count(),
                "恰一侧语义成功，另一侧收口（{500 死锁杀其一} 或 {409 锁内拒绝}）: "
                        + "merge=" + mergeStatuses + " grant=" + grantStatuses);
        // 终态与其一侧语义一致（死锁两分支均满足；修复后仅合并胜分支可达）
        if (mergeStatuses.get(0) == 200) {
            assertEquals(List.of("MERGED"), queryStrings("SELECT status FROM identity WHERE id = " + F),
                    "合并胜：from 置 MERGED");
            assertEquals(List.of("0"), queryStrings(
                    "SELECT count(*) FROM platform_admin_grant WHERE grantee_identity_id = " + F),
                    "合并胜：授予侧零 grant（不产生指向 MERGED 身份的僵尸授权）");
            assertEquals(List.of("0"), queryStrings(
                    "SELECT count(*) FROM admin_audit WHERE op_code = 'ADMIN_GRANT'"),
                    "合并胜：零授予审计（被拒/被杀的授予同事务回滚）");
            assertEquals(List.of("1"), queryStrings(
                    "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"),
                    "合并胜：一条合并审计");
        } else {
            assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + F),
                    "授予胜：from 保持 ACTIVE（合并被死锁杀退，零合并）");
            assertEquals(List.of("1"), queryStrings(
                    "SELECT count(*) FROM platform_admin_grant WHERE grantee_identity_id = " + F
                            + " AND status = 'ACTIVE'"),
                    "授予胜：F 持 ACTIVE grant");
            assertEquals(List.of("0"), queryStrings(
                    "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"),
                    "授予胜：零合并审计");
        }
        // 鉴别断言（RED/GREEN 判别点）：修复后授予必然 409——审计先行 + 仅 grantee 行锁
        // 使 40P01 死锁边不可达；修复前此断言必败（授予是死锁受害者 500 或赢家 200）
        assertEquals(List.of(409), grantStatuses,
                "授予锁内重验拒绝（40P01 死锁边在修复后不可达）: grant=" + grantStatuses);
    }

    /**
     * 交错 D（P1 第三轮死锁回归——复审实证 (α) 边）：操作人 = 合并 keep、grantee = 合并
     * from，且 from.id &lt; keep.id（case-2 反序向）。持锁事务锁 G（合并首锁位置——from
     * 行）→ 合并真实 API 阻塞于 G；授予真实 API（operator=A, grantee=G）随后发起：修复前
     * （第二轮审计先行形态）审计 operator FK KEY SHARE 先落 keep-A（A 空闲——合并仅等待
     * G、未触 A）→ target KEY SHARE 阻塞于 G——授予持 A-KS 等 G × 合并苏醒后持 G 等
     * A-FU 互等成环 → PG 40P01 杀其一（500）。修复后（第三轮：双行 id 升序——操作人
     * NOKU + grantee FU，审计尾置）：双方首锁同取较小 id 行 G，中间态互持不可能，合并
     * 推进完整（G→MERGED）、授予锁内重验 409。断言 = 恰一侧语义成功 + 终态与其一侧语义
     * 一致 + 授予锁内重验拒绝（鉴别断言：修复前此断言必败——授予是死锁受害者 500 或赢家
     * 200，绝非 409）。
     *
     * <p>钉点说明：持锁事务锁 from-G 而非 keep-A。钉 keep-A 时环不可达——释放后 A 按
     * FIFO 先授予先排队的合并 FU，合并推进完整，授予随后 409（修复前亦非 RED，实测
     * merge=[200] grant=[409]）；(α) 成环要求授予在合并的 keep-FU 请求前已持 operator-KS
     * ——钉 from-G 使授予的审计在持 A-KS 后确定性阻塞于 G（合并持 G 等待释放），释放后
     * 合并先得 G 再请求 A 即触环。
     */
    @Test
    void grantVsMergeOperatorKeepFromSmallerIdDeadlockRegression() throws Exception {
        long G = insertIdentity("13900016501");   // from = 被授予身份（先建 → G.id 最小）
        AdminReady admin = adminReady("13900016502");   // keep = 操作人（后建 → A.id > G.id）

        // 持锁事务锁 G（合并首锁位置——from 行）→ 合并真实阻塞于 G
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdLockThenRelease(
                "SELECT status FROM identity WHERE id = " + G + " FOR UPDATE",
                "UPDATE identity SET status = status WHERE id = " + G,
                "identity", 1, locked, release);
        assertTrue(locked.await(10, TimeUnit.SECONDS), "持锁事务已取得行锁");

        CopyOnWriteArrayList<Integer> mergeStatuses = new CopyOnWriteArrayList<>();
        Thread merger = new Thread(() -> mergeStatuses.add(status(post("/api/admin/identities/merge",
                mergeBody("13900016501", "13900016502"), admin.token()))));
        merger.start();
        try (Connection probe = openConnection()) {
            awaitTupleWaiters(probe, "identity", 1);   // 合并真实阻塞在 G 行锁上
        }
        // 授予在途（operator=A=keep, grantee=G=from）：修复前审计 operator-KS 落 A 后
        // target-KS 阻塞于 G——持 A 等 G 成形前提；修复后首锁 G-FU 直接阻塞（不持任何行）
        CopyOnWriteArrayList<Integer> grantStatuses = new CopyOnWriteArrayList<>();
        Thread granter = new Thread(() -> grantStatuses.add(status(post("/api/admin/grants",
                Map.of("phone", "13900016501"), admin.token()))));
        granter.start();
        try (Connection probe = openConnection()) {
            awaitTupleWaiters(probe, "identity", 2);   // 合并 + 授予均阻塞于 G
        }
        release.countDown();                           // 释放 G → 合并苏醒
        joinQuietly(holder.thread);
        joinQuietly(merger);
        joinQuietly(granter);
        assertTrue(holder.failures.isEmpty(), "持锁事务无异常: " + holder.failures);

        // 恰一侧语义成功（死锁形态：PG 杀其一 → 另一侧 500；修复后：合并 200、授予 409）
        assertEquals(1, mergeStatuses.stream().filter(s -> s == 200).count()
                        + grantStatuses.stream().filter(s -> s == 200).count(),
                "恰一侧语义成功，另一侧收口（{500 死锁杀其一} 或 {409 锁内拒绝}）: "
                        + "merge=" + mergeStatuses + " grant=" + grantStatuses);
        // 终态与其一侧语义一致（死锁两分支均满足；修复后仅合并胜分支可达）
        if (mergeStatuses.get(0) == 200) {
            assertEquals(List.of("MERGED"), queryStrings("SELECT status FROM identity WHERE id = " + G),
                    "合并胜：from 置 MERGED");
            assertEquals(List.of("0"), queryStrings(
                    "SELECT count(*) FROM platform_admin_grant WHERE grantee_identity_id = " + G),
                    "合并胜：授予侧零 grant（不产生指向 MERGED 身份的僵尸授权）");
            assertEquals(List.of("0"), queryStrings(
                    "SELECT count(*) FROM admin_audit WHERE op_code = 'ADMIN_GRANT'"),
                    "合并胜：零授予审计（被拒/被杀的授予同事务回滚）");
            assertEquals(List.of("1"), queryStrings(
                    "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"),
                    "合并胜：一条合并审计");
        } else {
            assertEquals(List.of("ACTIVE"), queryStrings("SELECT status FROM identity WHERE id = " + G),
                    "授予胜：from 保持 ACTIVE（合并被死锁杀退，零合并）");
            assertEquals(List.of("1"), queryStrings(
                    "SELECT count(*) FROM platform_admin_grant WHERE grantee_identity_id = " + G
                            + " AND status = 'ACTIVE'"),
                    "授予胜：G 持 ACTIVE grant");
            assertEquals(List.of("0"), queryStrings(
                    "SELECT count(*) FROM admin_audit WHERE op_code = 'IDENTITY_MERGE'"),
                    "授予胜：零合并审计");
        }
        // 鉴别断言（RED/GREEN 判别点）：修复后授予必然 409——双行 id 升序（操作人 NOKU +
        // grantee FU）使 (α) 死锁边不可达；修复前此断言必败（授予是死锁受害者 500 或赢家 200）
        assertEquals(List.of(409), grantStatuses,
                "授予锁内重验拒绝（(α) 死锁边在修复后不可达）: grant=" + grantStatuses);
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

    /** holdLockThen 的提交放行变体：检测到 ≥minWaiters 阻塞后仍持锁，直到测试侧打开
     * release 闩才提交——先跑完并发竞态（如绑定先行提交）再释放目标行锁。 */
    private LockTxn holdLockThenRelease(String lockSql, String updateSql, String relation,
                                        long minWaiters, CountDownLatch locked, CountDownLatch release) {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> {
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.executeQuery(lockSql);
                    st.executeUpdate(updateSql);
                    locked.countDown();
                    awaitNBlockedOnOurLock(st, relation, minWaiters);
                    if (!release.await(10, TimeUnit.SECONDS)) {
                        throw new AssertionError("释放闩未打开——测试编排失误");
                    }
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

    /** 测试侧探测：等待 ≥minWaiters 个会话阻塞在 identity 行锁上（本交错中仅被测合并是
     * 并发者；50ms 轮询 / 10s 超时显式失败）。tuple ∨ transactionid 双谓词：持锁事务已
     * UPDATE 目标行时，等待方 SELECT ... FOR UPDATE 先等持有者 xid 决策（事务提交/中止前
     * tuple 锁尚未取得）——与持锁侧 awaitNBlockedOnOurLock 同口径。 */
    private static void awaitTupleWaiters(Connection conn, String relation, long minWaiters)
            throws Exception {
        String sql = "SELECT count(DISTINCT l.pid) FROM pg_locks l"
                + " WHERE NOT l.granted AND l.pid <> pg_backend_pid()"
                + " AND ( (l.locktype = 'tuple' AND l.relation = '" + relation + "'::regclass)"
                + "    OR l.locktype = 'transactionid' )";
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                rs.next();
                if (rs.getLong(1) >= minWaiters) {
                    return;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError(minWaiters + " 个阻塞事务 10s 内未出现——交错未固定，"
                + "本测试不得以未确认的时序出结果");
    }

    private static void joinQuietly(Thread thread) throws InterruptedException {
        thread.join(TimeUnit.SECONDS.toMillis(30));
        assertFalse(thread.isAlive(), "被测请求线程 30s 未结束——疑似死锁");
    }
}
