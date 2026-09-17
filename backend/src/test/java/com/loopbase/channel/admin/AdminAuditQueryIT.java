package com.loopbase.channel.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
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
 * 管理员审计查询 IT（计划 T13 / §4a 管理查询与租户查询分离）：权限拒绝矩阵、
 * 缺/非法 target 拒绝、租户-平台两查询路径分离（租户查询逐行归属不变式）、
 * 稳定分页（created_at DESC, id DESC——时间锚点证明 created_at 优先于 id）、
 * 查询自身 AUDIT_QUERY 留痕（先落审计后读数据）、管理员会话访问租户业务数据
 * （非清单）拒绝、已落地能力（授权/停用、租户操作、登录确认五态）全量可查。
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
class AdminAuditQueryIT extends AbstractPostgresIT {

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

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rowsOf(ResponseEntity<Map<String, Object>> response) {
        return (List<Map<String, Object>>) response.getBody().get("rows");
    }

    private static long longOf(Map<String, Object> row, String field) {
        return ((Number) row.get(field)).longValue();
    }

    private static Set<Long> affectedOf(Map<String, Object> row) {
        Object value = row.get("affectedTenantIds");
        Set<Long> ids = new HashSet<>();
        if (value instanceof List<?> list) {
            for (Object id : list) {
                ids.add(((Number) id).longValue());
            }
        }
        return ids;
    }

    private static Set<String> opCodesOf(List<Map<String, Object>> rows) {
        Set<String> codes = new HashSet<>();
        for (Map<String, Object> row : rows) {
            codes.add((String) row.get("opCode"));
        }
        return codes;
    }

    /** 租户查询逐行归属不变式（§4a）：行须 target = 目标租户，或受影响租户清单含目标租户。 */
    private static boolean rowBelongsTo(Map<String, Object> row, long tenantId) {
        Object target = row.get("targetTenantId");
        return (target != null && ((Number) target).longValue() == tenantId)
                || affectedOf(row).contains(tenantId);
    }

    private long insertIdentity(String phone) throws SQLException {
        exec("INSERT INTO identity(phone, status) VALUES ('" + phone + "', 'ACTIVE')", "插入身份 " + phone);
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private void insertActiveGrant(long identityId) throws SQLException {
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) VALUES ("
                + identityId + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')", "插入 active 管理员授权");
    }

    /** 直插租户并返回 id（测试素材，不经 API——本 IT 只验查询面）。 */
    private long insertTenant(String name) throws SQLException {
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('" + name + "', 'DENTAL', 'ACTIVE')",
                "插入租户 " + name);
        return Long.parseLong(queryStrings(
                "SELECT id FROM tenant WHERE name = '" + name + "'").get(0));
    }

    private String adminToken(long identityId) {
        return sessionService.issue(new SessionService.IssueSpec(identityId,
                SessionKind.PLATFORM_ADMIN, false, null, null, null, null, SessionChannel.PC, null)).token();
    }

    /** 管理员就绪：身份 + active grant + 小程序绑定（受限会话素材）。 */
    private record AdminReady(long identityId, String miniappToken, String phone) {
    }

    private AdminReady adminReady(String phone, String openidSuffix) throws SQLException {
        long identityId = insertIdentity(phone);
        insertActiveGrant(identityId);
        ResponseEntity<Map<String, Object>> bound = post("/api/auth/miniapp/bind",
                Map.of("code", "dev:openid:" + openidSuffix, "phone", phone), null);
        assertEquals(200, status(bound), "绑定成功（预置身份认领）: " + bound);
        return new AdminReady(identityId, (String) bound.getBody().get("token"), phone);
    }

    private Map<String, Object> initiateOk(String phone) {
        ResponseEntity<Map<String, Object>> response = post("/api/auth/login/pc",
                Map.of("phone", phone), null);
        assertEquals(200, status(response), "发起成功: " + response);
        return response.getBody();
    }

    // ------------------------------------------------------------ 验收：权限拒绝

    /** 权限矩阵：无会话 401；无 grant 的 PLATFORM 会话 / 租户会话 / 受限会话均 403；全权管理员 200。 */
    @Test
    void nonAdminSessionsRejected() throws SQLException {
        AdminReady admin = adminReady("13900012001", "o-t13-perm");
        String token = adminToken(admin.identityId());
        assertEquals(200, status(get("/api/admin/audit?scope=PLATFORM&page=0", token)),
                "全权管理员平台查询应成功");

        assertEquals(401, status(get("/api/admin/audit?scope=PLATFORM&page=0", null)),
                "无会话 401");

        long plain = insertIdentity("13900012002");
        String plainToken = sessionService.issue(new SessionService.IssueSpec(plain,
                SessionKind.PLATFORM, false, null, null, null, null, SessionChannel.PC, null)).token();
        assertEquals(403, status(get("/api/admin/audit?scope=PLATFORM&page=0", plainToken)),
                "无 grant 的普通平台会话 403（守卫只认 active grant）");

        long tenantId = insertTenant("权限矩阵租户");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + plain + ", " + tenantId + ", 'OWNER', 'ACTIVE')", "直插老板角色");
        String tenantToken = sessionService.issue(new SessionService.IssueSpec(plain,
                SessionKind.TENANT, false, tenantId, RoleType.OWNER, 0L, 0L,
                SessionChannel.MINIAPP, null)).token();
        assertEquals(403, status(get("/api/admin/audit?scope=PLATFORM&page=0", tenantToken)),
                "租户会话 403（管理查询仅 PLATFORM_ADMIN）");

        Map<String, Object> initiation = initiateOk(admin.phone());
        assertEquals(403, status(get("/api/admin/audit?scope=PLATFORM&page=0",
                        (String) initiation.get("token"))),
                "受限会话 403（仅登录确认端点）");
    }

    // ---------------------------------------------------- 验收：缺/非法 target

    /** 显式 target 纪律：无 target / 双 target / 非法 scope / 非数字 / 租户不存在 / 负页码 → 400，不得静默全量。 */
    @Test
    void missingOrInvalidTargetRejected() throws SQLException {
        long adminId = insertIdentity("13900012101");
        insertActiveGrant(adminId);
        String token = adminToken(adminId);
        long tenantId = insertTenant("target 校验租户");

        List<String> rejected = List.of(
                "/api/admin/audit",
                "/api/admin/audit?page=0",
                "/api/admin/audit?scope=TENANT",
                "/api/admin/audit?scope=PLATFORM&tenantId=" + tenantId,
                "/api/admin/audit?scope=FOO",
                "/api/admin/audit?scope=PLATFORM&page=abc",
                "/api/admin/audit?tenantId=abc",
                "/api/admin/audit?tenantId=999",
                "/api/admin/audit?scope=PLATFORM&page=-1",
                "/api/admin/audit?tenantId=" + tenantId + "&page=-1");
        for (String path : rejected) {
            assertEquals(400, status(get(path, token)), "应拒绝: " + path);
        }

        assertEquals(200, status(get("/api/admin/audit?tenantId=" + tenantId + "&page=0", token)),
                "显式合法 target 的租户查询应成功");
    }

    // ---------------------------------------------------- 验收：两查询路径分离

    /** 租户查询逐行归属不变式（不越租户泄漏）；平台查询返回全量跨租户轨迹。 */
    @Test
    void tenantScopeFiltersExplicitTargetOnly() throws SQLException {
        long adminId = insertIdentity("13900012201");
        insertActiveGrant(adminId);
        String token = adminToken(adminId);

        long tenantA = insertTenant("分离租户A");
        long tenantB = insertTenant("分离租户B");

        // C 仅在租户 B 持角色 → 授予管理员时受影响租户清单 = [B]
        long c = insertIdentity("13900012202");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + c + ", " + tenantB + ", 'OWNER', 'ACTIVE')", "C 是租户 B 老板");
        assertEquals(200, status(post("/api/admin/grants", Map.of("phone", "13900012202"), token)),
                "授予 C 管理员");

        // 租户 A 的管理操作：撤前台权（ROLE_REVOKE，target = A）
        long front = insertIdentity("13900012203");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + front + ", " + tenantA + ", 'FRONTDESK', 'ACTIVE')", "直插前台角色");
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + front).get(0));
        assertEquals(200, status(post("/api/admin/tenants/" + tenantA + "/roles/" + roleId
                + "/revoke", null, token)), "管理员撤前台权");

        // 租户 A 查询：含 ROLE_REVOKE 与自身 AUDIT_QUERY；逐行归属 A（§4a：忘带过滤查全库不可发生）
        ResponseEntity<Map<String, Object>> queryA = get(
                "/api/admin/audit?tenantId=" + tenantA + "&page=0", token);
        assertEquals(200, status(queryA));
        List<Map<String, Object>> rowsA = rowsOf(queryA);
        Set<String> codesA = opCodesOf(rowsA);
        assertTrue(codesA.contains("ROLE_REVOKE"), "租户 A 查询应含本租户 ROLE_REVOKE: " + codesA);
        assertTrue(codesA.contains("AUDIT_QUERY"), "先落审计后读——自身查询行可见");
        assertFalse(codesA.contains("ADMIN_GRANT"), "C 的授予（仅影响 B）不得泄入 A 的查询");
        for (Map<String, Object> row : rowsA) {
            assertTrue(rowBelongsTo(row, tenantA), "租户查询每行须归属目标租户: " + row);
        }

        // 租户 B 查询：含 ADMIN_GRANT（受影响租户 = [B]）；不含 A 的 ROLE_REVOKE
        ResponseEntity<Map<String, Object>> queryB = get(
                "/api/admin/audit?tenantId=" + tenantB + "&page=0", token);
        assertEquals(200, status(queryB));
        Set<String> codesB = opCodesOf(rowsOf(queryB));
        assertTrue(codesB.contains("ADMIN_GRANT"), "租户 B 查询应含影响 B 的平台级授予审计");
        assertFalse(codesB.contains("ROLE_REVOKE"), "A 的撤权不得泄入 B 的查询");
        for (Map<String, Object> row : rowsOf(queryB)) {
            assertTrue(rowBelongsTo(row, tenantB), "租户查询每行须归属目标租户: " + row);
        }

        // 平台查询：两租户行均在（跨租户全景）
        ResponseEntity<Map<String, Object>> queryPlatform = get(
                "/api/admin/audit?scope=PLATFORM&page=0", token);
        assertEquals(200, status(queryPlatform));
        Set<String> codesP = opCodesOf(rowsOf(queryPlatform));
        assertTrue(codesP.contains("ROLE_REVOKE") && codesP.contains("ADMIN_GRANT"),
                "平台查询应含两租户各自的操作行: " + codesP);
    }

    // -------------------------------------------------------- 验收：稳定分页

    /** created_at DESC 优先于 id DESC（时间锚点证序）；页内严格降序、跨页无丢失、越界空页。 */
    @Test
    void stablePaginationOrdersCreatedAtDescThenIdDesc() throws SQLException {
        long adminId = insertIdentity("13900012301");
        insertActiveGrant(adminId);
        String token = adminToken(adminId);
        long tenantId = insertTenant("分页租户");

        // 25 条同刻行（显式 id 1..25，同一 created_at → id DESC 决胜）+ 时间锚点：
        // id=99 晚于同刻块（小 id 却排最前）、id=100 早于同刻块（大 id 却排最后）——证 created_at 优先
        for (long i = 1; i <= 25; i++) {
            exec("INSERT INTO admin_audit (id, operator_kind, operator_identity_id, scope, op_code, "
                    + "target_tenant_id, affected_tenant_ids, params_summary, created_at) VALUES ("
                    + i + ", 'IDENTITY', " + adminId + ", 'TENANT', 'TENANT_DISABLE', " + tenantId
                    + ", '{" + tenantId + "}', '分页素材', '2026-09-01 12:00:00+08')",
                    "插入同刻审计行 " + i);
        }
        exec("INSERT INTO admin_audit (id, operator_kind, operator_identity_id, scope, op_code, "
                + "target_tenant_id, affected_tenant_ids, params_summary, created_at) VALUES ("
                + "99, 'IDENTITY', " + adminId + ", 'TENANT', 'TENANT_ENABLE', " + tenantId
                + ", '{" + tenantId + "}', '晚锚点', '2026-09-02 12:00:00+08')", "插入晚锚点（小 id）");
        exec("INSERT INTO admin_audit (id, operator_kind, operator_identity_id, scope, op_code, "
                + "target_tenant_id, affected_tenant_ids, params_summary, created_at) VALUES ("
                + "100, 'IDENTITY', " + adminId + ", 'TENANT', 'TENANT_ENABLE', " + tenantId
                + ", '{" + tenantId + "}', '早锚点', '2026-08-31 12:00:00+08')", "插入早锚点（大 id）");
        // 显式 id 不推进 identity 序列——回拨到 100，避免应用层插入撞主键
        queryStrings("SELECT setval(pg_get_serial_sequence('admin_audit', 'id'), 100)::text");

        List<Long> collected = new java.util.ArrayList<>();
        boolean sawOwnFirst = false;
        for (int page = 0; page < 10; page++) {
            ResponseEntity<Map<String, Object>> response = get(
                    "/api/admin/audit?tenantId=" + tenantId + "&page=" + page, token);
            assertEquals(200, status(response), "第 " + page + " 页查询");
            assertEquals(page, ((Number) response.getBody().get("page")).intValue(), "回显页码");
            assertEquals(20, ((Number) response.getBody().get("pageSize")).intValue(), "页大小 20");
            List<Map<String, Object>> rows = rowsOf(response);
            for (int i = 1; i < rows.size(); i++) {
                Map<String, Object> prev = rows.get(i - 1);
                Map<String, Object> cur = rows.get(i);
                OffsetDateTime prevAt = OffsetDateTime.parse((String) prev.get("createdAt"));
                OffsetDateTime curAt = OffsetDateTime.parse((String) cur.get("createdAt"));
                assertTrue(prevAt.isAfter(curAt)
                                || (prevAt.isEqual(curAt) && longOf(prev, "id") > longOf(cur, "id")),
                        "页内序 = created_at DESC, id DESC（页 " + page + " 行 " + i + "）");
            }
            if (page == 0) {
                assertEquals(20, rows.size(), "首页满页");
                assertEquals("AUDIT_QUERY", rows.get(0).get("opCode"),
                        "查询自身留痕（now() 最新）排首页首行");
                assertEquals(99, longOf(rows.get(1), "id"), "晚时间小 id 锚点先于同刻块（created_at 优先于 id）");
                sawOwnFirst = true;
            }
            for (Map<String, Object> row : rows) {
                collected.add(longOf(row, "id"));
            }
            if (!(Boolean) response.getBody().get("hasMore")) {
                break;
            }
        }
        assertTrue(sawOwnFirst, "至少完成首页断言");
        Set<Long> collectedIds = new TreeSet<>(collected);
        for (long fixture = 1; fixture <= 25; fixture++) {
            assertTrue(collectedIds.contains(fixture), "同刻块无丢失: " + fixture);
        }
        assertTrue(collectedIds.contains(99L) && collectedIds.contains(100L), "两锚点无丢失");
        assertEquals(100L, collected.get(collected.size() - 1),
                "早时间大 id 锚点排全部同刻块之后（created_at 优先于 id）");

        ResponseEntity<Map<String, Object>> beyond = get(
                "/api/admin/audit?tenantId=" + tenantId + "&page=99", token);
        assertEquals(200, status(beyond));
        assertTrue(rowsOf(beyond).isEmpty(), "越界空页");
        assertFalse((Boolean) beyond.getBody().get("hasMore"), "越界页 hasMore=false");
    }

    // ------------------------------------------------- 验收：AUDIT_QUERY 留痕

    /** 每次查询自身落 AUDIT_QUERY：scope/target/operator/params 与查询面一致。 */
    @Test
    void auditQueryItselfIsAudited() throws SQLException {
        long adminId = insertIdentity("13900012401");
        insertActiveGrant(adminId);
        String token = adminToken(adminId);
        long tenantId = insertTenant("留痕租户");

        assertEquals(200, status(get("/api/admin/audit?tenantId=" + tenantId + "&page=0", token)));
        assertEquals(200, status(get("/api/admin/audit?scope=PLATFORM&page=0", token)));

        assertEquals(List.of("TENANT:" + tenantId, "PLATFORM:-"), queryStrings(
                        "SELECT scope || ':' || COALESCE(target_tenant_id::text, '-') "
                                + "FROM admin_audit WHERE op_code = 'AUDIT_QUERY' ORDER BY id"),
                "两条查询留痕：租户域 target=租户、平台域 target 空");
        assertEquals(List.of(String.valueOf(adminId)), queryStrings(
                        "SELECT DISTINCT operator_identity_id::text FROM admin_audit "
                                + "WHERE op_code = 'AUDIT_QUERY'"),
                "操作人 = 发起查询的管理员身份");
        List<String> params = queryStrings(
                "SELECT params_summary FROM admin_audit WHERE op_code = 'AUDIT_QUERY' ORDER BY id");
        assertTrue(params.get(0).contains("tenantId=" + tenantId), "租户查询留痕含查询参数: " + params);
        assertTrue(params.get(1).contains("scope=PLATFORM"), "平台查询留痕含查询参数: " + params);
    }

    // ------------------------------------------- 验收：管理员业务数据越权拒绝

    /** 管理员会话仅可读封闭管理清单——访问租户业务数据（/api/tenant/staff）403。 */
    @Test
    void adminSessionCannotReachTenantBusinessData() throws SQLException {
        long adminId = insertIdentity("13900012501");
        insertActiveGrant(adminId);
        String token = adminToken(adminId);
        long tenantId = insertTenant("越权探针租户");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + adminId + ", " + tenantId + ", 'OWNER', 'ACTIVE')", "管理员兼老板（最不利情形）");

        assertEquals(403, status(get("/api/tenant/staff", token)),
                "管理员会话读租户业务数据（在职员工）须拒绝");
        assertEquals(200, status(get("/api/admin/audit?tenantId=" + tenantId + "&page=0", token)),
                "对照组：管理清单内的审计查询放行");
    }

    // ------------------------------------------- 验收：已落地能力全量可查

    /** 授权/停用、租户五操作、登录确认七态 + AUDIT_QUERY——单页全量可见，字段含操作人/目标/受影响租户/参数/时间/证据位。 */
    @Test
    void landedOperationsAllQueryable() throws Exception {
        long adminId = insertIdentity("13900012601");
        insertActiveGrant(adminId);
        String token = adminToken(adminId);

        // 授权/停用（T4）
        long grantee = insertIdentity("13900012602");
        ResponseEntity<Map<String, Object>> granted = post("/api/admin/grants",
                Map.of("phone", "13900012602"), token);
        assertEquals(200, status(granted), "授予 C");
        long grantId = ((Number) granted.getBody().get("grantId")).longValue();
        assertEquals(200, status(post("/api/admin/grants/" + grantId + "/revoke", null, token)),
                "停用 C");

        // 租户操作（T8/T11）：开通×2、停用、启用、撤前台权、转让老板
        long t1 = ((Number) post("/api/admin/tenants", Map.of(
                "name", "全量租户一", "businessType", "DENTAL", "ownerPhone", "13900012603"),
                token).getBody().get("tenantId")).longValue();
        long t2 = ((Number) post("/api/admin/tenants", Map.of(
                "name", "全量租户二", "businessType", "DENTAL", "ownerPhone", "13900012604"),
                token).getBody().get("tenantId")).longValue();
        assertEquals(200, status(post("/api/admin/tenants/" + t1 + "/disable", null, token)), "停用");
        assertEquals(200, status(post("/api/admin/tenants/" + t1 + "/enable", null, token)), "启用");

        long front = insertIdentity("13900012605");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + front + ", " + t1 + ", 'FRONTDESK', 'ACTIVE')", "直插前台角色");
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + front).get(0));
        assertEquals(200, status(post("/api/admin/tenants/" + t1 + "/roles/" + roleId
                + "/revoke", null, token)), "管理员撤前台权");

        long newOwner = insertIdentity("13900012606");
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) VALUES ("
                + newOwner + ", 'MINIAPP', 'o-t13-newowner', 'ACTIVE')", "转让目标持小程序凭证");
        assertEquals(200, status(post("/api/admin/tenants/" + t1 + "/transfer-owner",
                Map.of("newOwnerPhone", "13900012606"), token)), "转让老板");

        // 登录确认全态（T6）：正流程三态 + 拒绝 + 惰性过期 + 替代作废 + 取消（恰 5 次发起，限额内）
        AdminReady adminB = adminReady("13900012607", "o-t13-flows");
        Map<String, Object> happy = initiateOk(adminB.phone());
        assertEquals(200, status(post("/api/auth/login-confirmation/confirm",
                Map.of("code", happy.get("confirmCode")), adminB.miniappToken())), "确认");
        assertEquals(200, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", happy.get("attemptId")), (String) happy.get("token"))), "换发");

        Map<String, Object> rejected = initiateOk(adminB.phone());
        assertEquals(200, status(post("/api/auth/login-confirmation/reject", null,
                adminB.miniappToken())), "拒绝");

        Map<String, Object> expired = initiateOk(adminB.phone());
        exec("UPDATE login_confirmation SET expires_at = now() - interval '1 minute' "
                + "WHERE pc_attempt_id = '" + expired.get("attemptId") + "'", "回拨过期");
        assertEquals("EXPIRED", get("/api/auth/login-confirmation/status?attemptId="
                        + expired.get("attemptId"), (String) expired.get("token")).getBody().get("status"),
                "惰性过期收口");

        Map<String, Object> superseded = initiateOk(adminB.phone());
        Map<String, Object> cancelled = initiateOk(adminB.phone());
        assertEquals(List.of("VOIDED"), queryStrings("SELECT status FROM login_confirmation "
                        + "WHERE pc_attempt_id = '" + superseded.get("attemptId") + "'"),
                "新发起替代旧 PENDING");
        assertEquals(200, status(post("/api/auth/login-confirmation/cancel",
                Map.of("attemptId", cancelled.get("attemptId")), (String) cancelled.get("token"))), "取消");

        // 平台查询：19 条业务留痕 + 自身 AUDIT_QUERY = 20 条恰满一页
        ResponseEntity<Map<String, Object>> query = get("/api/admin/audit?scope=PLATFORM&page=0", token);
        assertEquals(200, status(query));
        List<Map<String, Object>> rows = rowsOf(query);
        assertEquals(20, rows.size(), "19 条业务留痕 + 1 条查询留痕恰满一页");
        assertFalse((Boolean) query.getBody().get("hasMore"), "无更多页");
        Set<String> codes = opCodesOf(rows);
        assertEquals(Set.of("ADMIN_GRANT", "ADMIN_REVOKE", "TENANT_CREATE", "TENANT_DISABLE",
                        "TENANT_ENABLE", "ROLE_REVOKE", "OWNER_TRANSFER",
                        "LOGIN_CONFIRM_INITIATED", "LOGIN_CONFIRM_CONFIRMED", "LOGIN_CONFIRM_COMPLETED",
                        "LOGIN_CONFIRM_REJECTED", "LOGIN_CONFIRM_EXPIRED", "LOGIN_CONFIRM_VOIDED",
                        "LOGIN_CONFIRM_CANCELLED", "AUDIT_QUERY"),
                codes, "已落地能力全量可查（含查询自身留痕）");

        // 字段抽查：授予行（操作人/目标身份手机号/受影响租户=空）、开通行（target 租户 + 参数摘要 + 时间）
        for (Map<String, Object> row : rows) {
            assertEquals("IDENTITY", row.get("operatorKind"), "操作人恒为自然身份");
            assertTrue(row.get("createdAt") != null && OffsetDateTime.parse((String) row.get("createdAt")) != null,
                    "时间字段可解析");
            assertTrue(row.get("evidenceType") == null && row.get("evidenceDescription") == null,
                    "证据位随裁决操作落地（T14/T15 未落地前为空）——载荷携带该字段");
        }
        Map<String, Object> grantRow = rows.stream()
                .filter(r -> "ADMIN_GRANT".equals(r.get("opCode"))).findFirst().orElseThrow();
        assertEquals("13900012601", grantRow.get("operatorPhone"), "操作人手机号解析");
        assertEquals("13900012602", grantRow.get("targetIdentityPhone"), "目标身份手机号解析");
        assertTrue(affectedOf(grantRow).isEmpty(), "C 无商户角色 → 受影响租户为空清单");
        Map<String, Object> createRow = rows.stream()
                .filter(r -> "TENANT_CREATE".equals(r.get("opCode"))
                        && Long.valueOf(t1).equals(longOf(r, "targetTenantId")))
                .findFirst().orElseThrow();
        assertTrue(((String) createRow.get("paramsSummary")).contains("全量租户一"), "参数摘要含租户名");
        assertTrue(affectedOf(createRow).contains(t1), "租户级操作受影响租户 = 目标租户");
    }
}
