package com.loopbase.channel.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.InvitationService;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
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
 * 高风险治理操作 IT（计划 T11 / §8 v19 撤权·转让·停启用 + §4 邀请生命周期·失效① +
 * §10 即时性断言组）：撤前台权双操作面（老板面无管理审计 / 管理员面 ROLE_REVOKE 审计）、
 * 同事务失效未消费邀请、旧 TENANT 会话下一次请求即 401、撤权后重登不复活（重新授权 =
 * 新 active 行）；老板转让全效（新老板物化 + 旧老板停用撤会话 + 旧老板手机号邀请失效 +
 * 前台升老板前置路径）与前置失败零副作用；租户停用撤全部会话、启用不复活不递增版本、
 * 幂等停启用；并发面——撤权与消费双顺序均钉死在前台 identity 行锁上串行（LoginConfirmationIT/
 * MiniappAuthIT 交错模板）、并发双转让排队进 grant 域锁后终态恰一条 active OWNER（无双老板）、
 * disable 的授权 TOCTOU 由 grant 域锁内重验闭合（Guard 放行后 grant 撤销已提交 → 409）。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true（scripts/backend-pg-tests.sh 传入）时执行；
 * 条件注解必须标在本具体类（JUnit 不沿超类查找条件注解，见 AbstractPostgresIT javadoc）。
 * bootstrap 手机号经 properties 注入（与 BOOTSTRAP_PHONE 常量一致）。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase",
                "spring.datasource.password=loopbase",
                "loopbase.admin.bootstrap-phone=13900009000"})
class TenantGovernanceIT extends AbstractPostgresIT {

    private static final String BOOTSTRAP_PHONE = "13900009000";
    private static final String OWNER_PHONE = "13700001001";
    private static final String FRONTDESK_PHONE = "13700001002";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private PlatformAdminGrantService grantService;

    // ---------------------------------------------------------------- helpers

    private <T> ResponseEntity<T> exchange(HttpMethod method, String path, String token,
                                           Object body, ParameterizedTypeReference<T> type) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        HttpEntity<Object> entity = new HttpEntity<>(body, headers);
        return rest.exchange(path, method, entity, type);
    }

    private ResponseEntity<Map<String, Object>> postJson(String path, String token, Object body) {
        return exchange(HttpMethod.POST, path, token, body,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private ResponseEntity<Map<String, Object>> getJson(String path, String token) {
        return exchange(HttpMethod.GET, path, token, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private static int status(ResponseEntity<?> response) {
        return response.getStatusCode().value();
    }

    private static String message(ResponseEntity<Map<String, Object>> response) {
        Map<String, Object> body = response.getBody();
        return body == null ? "" : String.valueOf(body.get("message"));
    }

    private long identityIdByPhone(String phone) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private long insertIdentity(String phone) throws SQLException {
        exec("INSERT INTO identity(phone, status) VALUES ('" + phone + "', 'ACTIVE')");
        return identityIdByPhone(phone);
    }

    /** 已持 active MINIAPP 凭证的身份（转让目标 / 重登消费的素材构造）。 */
    private long insertCredentialedIdentity(String phone, String openid) throws SQLException {
        long identityId = insertIdentity(phone);
        exec("INSERT INTO wechat_credential(identity_id, application, openid, status) "
                + "VALUES (" + identityId + ", 'MINIAPP', '" + openid + "', 'ACTIVE')");
        return identityId;
    }

    /** 商户角色直插（管理员直接物化语义预演，D17——TenantSessionIT 同款素材构造）。 */
    private void insertRole(long identityId, long tenantId, RoleType roleType) throws SQLException {
        exec("INSERT INTO role(identity_id, tenant_id, role_type, status) VALUES ("
                + identityId + ", " + tenantId + ", '" + roleType.name() + "', 'ACTIVE')");
    }

    private int countRows(String sql) throws SQLException {
        return Integer.parseInt(queryStrings(sql).get(0));
    }

    private String issueToken(long identityId, SessionKind kind) {
        return sessionService.issue(new SessionService.IssueSpec(identityId,
                kind, false, null, null, null, null, SessionChannel.PC, null)).token();
    }

    private String issuePlatformToken(long identityId) {
        return sessionService.issue(new SessionService.IssueSpec(identityId, SessionKind.PLATFORM,
                false, null, null, null, null, SessionChannel.MINIAPP,
                "dev:openid:o-" + identityId)).token();
    }

    /** TENANT 会话直签（角色/租户版本冻结为直插行默认 0——与换发端点产物同口径）。 */
    private String issueTenantToken(long identityId, long tenantId, RoleType roleType) {
        return sessionService.issue(new SessionService.IssueSpec(identityId, SessionKind.TENANT,
                false, tenantId, roleType, 0L, 0L, SessionChannel.MINIAPP,
                "dev:openid:o-" + identityId)).token();
    }

    /** 空库 bootstrap（断言 200）并返回管理员身份 id。 */
    private long bootstrapFirstAdmin() throws SQLException {
        assertEquals(200, status(postJson("/api/admin/bootstrap", null, null)),
                "空库 bootstrap 应成功");
        return identityIdByPhone(BOOTSTRAP_PHONE);
    }

    /** 端点开租户（断言 201）并返回 tenantId。 */
    private long openTenantViaApi(String token, String name, String ownerPhone) {
        ResponseEntity<Map<String, Object>> response = postJson("/api/admin/tenants", token,
                Map.of("name", name, "businessType", "dental", "ownerPhone", ownerPhone));
        assertEquals(201, status(response), "开租户应 201");
        return ((Number) response.getBody().get("tenantId")).longValue();
    }

    /** 老板 TENANT 会话生成前台邀请（既有 T9/T10 端点——构造素材）。 */
    private ResponseEntity<Map<String, Object>> invite(String ownerTenantToken, String phone) {
        return postJson("/api/tenant/staff/invite", ownerTenantToken, Map.of("phone", phone));
    }

    /** 真实绑定入职（FIRST_BIND：消费邀请物化角色 + 写凭证 + 签发平台会话）。 */
    private String bindFrontdesk(String openid, String phone) {
        ResponseEntity<Map<String, Object>> response = postJson("/api/auth/miniapp/bind", null,
                Map.of("code", "dev:openid:" + openid, "phone", phone));
        assertEquals(200, status(response), "前台首次绑定入职应成功");
        String token = (String) response.getBody().get("token");
        assertNotNull(token);
        return token;
    }

    /** 已绑定微信重登（NO_CHANGE：消费身份手机号 PENDING 邀请——重新入职路径）。 */
    private String relogin(String openid) {
        ResponseEntity<Map<String, Object>> response = postJson("/api/auth/miniapp/session", null,
                Map.of("code", "dev:openid:" + openid));
        assertEquals(200, status(response), "已绑定重登应成功（邀请是旁路钩子，永不阻塞绑定）");
        String token = (String) response.getBody().get("token");
        assertNotNull(token);
        return token;
    }

    private List<Map<String, Object>> myTenants(String token) {
        return exchange(HttpMethod.GET, "/api/me/tenants", token, null,
                new ParameterizedTypeReference<List<Map<String, Object>>>() {
                }).getBody();
    }

    private ResponseEntity<Map<String, Object>> postSelectTenant(String token, long tenantId) {
        return postJson("/api/session/select-tenant", token, Map.of("tenantId", tenantId));
    }

    /** 角色行状态（status|version|disabled_at 是否在位）。 */
    private List<String> roleState(long identityId, long tenantId, String roleType)
            throws SQLException {
        return queryStrings("SELECT status || '|' || version || '|' || (disabled_at IS NOT NULL) "
                + "FROM role WHERE identity_id = " + identityId + " AND tenant_id = " + tenantId
                + " AND role_type = '" + roleType + "' ORDER BY id");
    }

    /** 指定 op_code 的审计行全列（op|scope|operator_kind|operator|target_tenant|target_identity|affected|params）。 */
    private List<String> auditRows(String opCode) throws SQLException {
        return queryStrings("SELECT op_code || '|' || scope || '|' || operator_kind || '|' "
                + "|| operator_identity_id || '|' || COALESCE(target_tenant_id, 0) || '|' "
                + "|| COALESCE(target_identity_id, 0) || '|' "
                + "|| COALESCE(array_to_string(affected_tenant_ids, ','), '') || '|' "
                + "|| params_summary FROM admin_audit WHERE op_code = '" + opCode + "' ORDER BY id");
    }

    /**
     * 该 (租户, 手机号) 未消费邀请的 status|失效原因。撤权/转让断言只关心未消费面：
     * 首次绑定消费掉的 CONSUMED 行是正常历史，不参与「撤权失效了在途邀请」的判定。
     */
    private List<String> unconsumedInvitationState(long tenantId, String phone) throws SQLException {
        return queryStrings("SELECT status || '|' || COALESCE(invalidate_reason, '') FROM invitation "
                + "WHERE tenant_id = " + tenantId + " AND phone = '" + phone
                + "' AND status != 'CONSUMED' ORDER BY id");
    }

    // ---------------------------------- 交错钉死模板（MiniappAuthIT / LoginConfirmationIT 同款）

    /** 持锁交错事务（线程 + 异常收集）。 */
    private record LockTxn(Thread thread, List<Throwable> failures) {
    }

    /**
     * 持 identity 行锁交错事务（MiniappAuthIT 模板）：独立 JDBC 事务锁 identity 行 →
     * updateSql（真实 UPDATE 分配 xid）→ latch（已持锁）→ 等待被测事务阻塞在本事务行锁上
     * （pg_locks：对本事务 transactionid 的未授予请求）→ commit。两个同步点把交错钉死。
     */
    private LockTxn holdIdentityLockThen(long identityId, String updateSql, CountDownLatch locked) {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> {
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.executeQuery("SELECT status FROM identity WHERE id = " + identityId
                            + " FOR UPDATE");
                    st.executeUpdate(updateSql);
                    locked.countDown();
                    awaitTestTxnBlockedOnOurLock(st);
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

    /** 等待被测事务阻塞在本事务行锁上（对本事务 transactionid 的未授予请求；10s 超时显式失败）。 */
    private static void awaitTestTxnBlockedOnOurLock(Statement st) throws Exception {
        String sql = "SELECT count(*) FROM pg_locks waiter JOIN pg_locks holder"
                + " ON holder.locktype = 'transactionid' AND holder.granted"
                + " AND holder.transactionid = waiter.transactionid"
                + " WHERE waiter.locktype = 'transactionid' AND NOT waiter.granted"
                + " AND holder.pid = pg_backend_pid()";
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try (ResultSet rs = st.executeQuery(sql)) {
                rs.next();
                if (rs.getLong(1) > 0) {
                    return;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError("10s 内未见阻塞在本事务行锁上的被测事务——交错未固定，"
                + "本测试不得以未确认的时序出结果");
    }

    /**
     * 持 grant 域 advisory 锁交错事务（LoginConfirmationIT 模板，T4 GRANT_DOMAIN_LOCK_KEY
     * = 920501 包外不可见、字面同步）：advisory → latch → 等待 minAdvisoryWaiters 个被测
     * 事务排队进域 → 可选 afterWaiterSql（等待者已排队后才执行——TOCTOU 钉死：被测请求
     * 已过过滤器与守卫、阻塞在域锁入口，此刻改写 grant 再提交）→ commit。
     */
    private LockTxn holdGrantDomain(long minAdvisoryWaiters, String afterWaiterSql,
                                    CountDownLatch locked) {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> {
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.executeQuery("SELECT pg_advisory_xact_lock(920501)");
                    locked.countDown();
                    awaitAdvisoryDomainWaiters(st, minAdvisoryWaiters);
                    if (afterWaiterSql != null) {
                        st.executeUpdate(afterWaiterSql);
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

    /** 等待 ≥minWaiters 个被测事务排队在 grant 域 advisory 锁（单键 bigint：classid=0, objid=920501）。 */
    private static void awaitAdvisoryDomainWaiters(Statement st, long minWaiters) throws Exception {
        String sql = "SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted"
                + " AND classid = 0 AND objid = 920501";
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
        throw new AssertionError(minWaiters + " 个被测事务 10s 内未排队进 grant 域锁——交错未固定，"
                + "本测试不得以未确认的时序出结果");
    }

    // ------------------------------------------------ 撤权（§8 v19 / §10 即时性）

    /**
     * 老板面撤权全效（§10）：前台角色停用 + version+1、旧 TENANT 会话下一次请求即 401、
     * 未消费邀请同事务失效（INVALIDATED/REVOKED）、老板面零管理审计（双操作面语义）、
     * 前台平台会话仍有效但我的商户为空（提示联系平台的素材面）；拒绝面——非 TENANT 会话 /
     * 前台会话 403、缺 roleId 400、跨租户 roleId 403（拿 A 租户会话撤 B 租户角色）。
     */
    @Test
    void ownerSideRevokeTakesEffectWithoutAdminAudit() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);

        // 前台经真实绑定入职（邀请消费物化角色 + 凭证 + 平台会话）
        invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, ownerId);
        String frontdeskPlatformToken = bindFrontdesk("o-frontdesk", FRONTDESK_PHONE);
        long frontdeskId = identityIdByPhone(FRONTDESK_PHONE);
        String frontdeskTenantToken = issueTenantToken(frontdeskId, tenantId, RoleType.FRONTDESK);
        // 撤权前再发一条 PENDING（撤权同事务失效的对象）
        assertEquals(200, status(invite(ownerTenantToken, FRONTDESK_PHONE)));
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId
                        + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'").get(0));

        // 拒绝面（不涉第二租户的三面；跨租户拒绝在撤权断言后单独构造）
        assertEquals(403, status(postJson("/api/tenant/staff/revoke", frontdeskPlatformToken,
                Map.of("roleId", roleId))), "平台会话访问租户业务端点 → 403");
        assertEquals(403, status(postJson("/api/tenant/staff/revoke", frontdeskTenantToken,
                Map.of("roleId", roleId))), "前台会话不可撤权 → 403");
        assertEquals(400, status(postJson("/api/tenant/staff/revoke", ownerTenantToken,
                Map.of())), "缺 roleId → 400");

        // 老板面撤权
        ResponseEntity<Map<String, Object>> revoke = postJson("/api/tenant/staff/revoke",
                ownerTenantToken, Map.of("roleId", roleId));
        assertEquals(200, status(revoke));
        assertTrue((Boolean) revoke.getBody().get("ok"));

        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"),
                "前台角色停用 + version+1 + disabled_at 在位");
        assertEquals(401, status(getJson("/api/me", frontdeskTenantToken)),
                "旧 TENANT 会话下一次请求即 401（即时性）");
        assertEquals(List.of("INVALIDATED|REVOKED"),
                unconsumedInvitationState(tenantId, FRONTDESK_PHONE),
                "未消费邀请同事务失效（reason=REVOKED）");
        // 老板面零管理审计：全部审计仍只有 bootstrap + 开租户两条
        assertEquals(0, countRows(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'ROLE_REVOKE'"),
                "老板面不产生管理审计（双操作面语义）");
        assertEquals(2, countRows("SELECT count(*) FROM admin_audit"),
                "审计面保持可追溯且不误增：bootstrap + TENANT_CREATE");
        // 前台平台会话（租户无关）仍有效，但我的商户已空
        assertEquals(200, status(getJson("/api/me", frontdeskPlatformToken)),
                "平台会话不受该租户撤权影响（撤销范围 = 该身份该租户会话）");
        assertEquals(0, myTenants(frontdeskPlatformToken).size(), "前台被撤后重登我的商户空");
        // 老板本人会话不受影响
        assertEquals(200, status(getJson("/api/me", ownerTenantToken)));

        // 跨租户拒绝（§10 多租户隔离）：同一前台身份经重登在 B 租户入职
        // （consumePendingFor 按手机号跨租户消费——绑定拒绝面已在上文覆盖，此处不再二次绑定）
        long tenant2 = openTenantViaApi(adminToken, "华景口腔", "13700001901");
        long owner2Id = identityIdByPhone("13700001901");
        String owner2TenantToken = issueTenantToken(owner2Id, tenant2, RoleType.OWNER);
        assertEquals(200, status(invite(owner2TenantToken, FRONTDESK_PHONE)));
        relogin("o-frontdesk");
        long crossTenantRoleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenant2 + " AND role_type = 'FRONTDESK'").get(0));
        assertEquals(403, status(postJson("/api/tenant/staff/revoke", ownerTenantToken,
                        Map.of("roleId", crossTenantRoleId))),
                "拿 A 租户会话撤 B 租户角色 → 403（跨租户参数拒绝）");
        assertEquals(List.of("ACTIVE|0|false"), roleState(frontdeskId, tenant2, "FRONTDESK"),
                "撤权只作用于目标租户的角色行（B 租户角色不受 A 租户撤权影响）");
    }

    /**
     * 管理员面撤权：效果与老板面一致 + ROLE_REVOKE 审计行完整（target tenant/identity、
     * 受影响租户清单、参数摘要）；幂等（重复撤权 200 且审计照落）；非管理员 403；
     * grant 停用后管理员会话立即失效（T4 已建，此处回归断言）。
     */
    @Test
    void adminSideRevokeSameEffectWithRoleRevokeAudit() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, ownerId);
        bindFrontdesk("o-frontdesk", FRONTDESK_PHONE);
        long frontdeskId = identityIdByPhone(FRONTDESK_PHONE);
        String frontdeskTenantToken = issueTenantToken(frontdeskId, tenantId, RoleType.FRONTDESK);
        invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, ownerId);
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId
                        + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'").get(0));
        String path = "/api/admin/tenants/" + tenantId + "/roles/" + roleId + "/revoke";

        // 非管理员会话（普通平台会话）→ 403（AdminGuard）
        long strangerId = insertIdentity("13700001902");
        assertEquals(403, status(postJson(path, issueToken(strangerId, SessionKind.PLATFORM), null)),
                "普通平台会话不可访问管理端点");

        assertEquals(200, status(postJson(path, adminToken, null)), "管理员面撤权应成功");
        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"));
        assertEquals(401, status(getJson("/api/me", frontdeskTenantToken)));
        assertEquals(List.of("INVALIDATED|REVOKED"),
                unconsumedInvitationState(tenantId, FRONTDESK_PHONE));
        assertEquals(List.of("ROLE_REVOKE|TENANT|IDENTITY|" + adminId + "|" + tenantId + "|"
                        + frontdeskId + "|" + tenantId + "|roleId=" + roleId
                        + ",phone=" + FRONTDESK_PHONE),
                auditRows("ROLE_REVOKE"), "ROLE_REVOKE 审计行完整可追溯");

        // 幂等：重复撤权 → 200 且审计照落，效果不重复破坏（version 不再递增）
        assertEquals(200, status(postJson(path, adminToken, null)), "已停用再撤 = 幂等成功");
        assertEquals(2, auditRows("ROLE_REVOKE").size(), "幂等撤权审计照落");
        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"),
                "幂等撤权不重复递增 version");

        // grant 停用后管理员会话立即失效（T4 已建——本任务回归断言）
        PlatformAdminGrantService.GrantView granted = grantService.grant("13700001999", adminId);
        String grantedToken = issueToken(granted.identityId(), SessionKind.PLATFORM_ADMIN);
        assertEquals(200, status(exchange(HttpMethod.GET, "/api/admin/tenants", grantedToken, null,
                new ParameterizedTypeReference<List<Map<String, Object>>>() {
                })), "撤销前管理员会话可用");
        grantService.revoke(granted.grantId(), adminId);
        assertEquals(401, status(getJson("/api/me", grantedToken)),
                "grant 停用后管理员会话立即失效（T4 回归）");
    }

    /**
     * 「已有前台角色 → 再次邀请 → 撤权 → 重新登录：角色不得恢复」（撤权同事务失效了
     * PENDING 邀请——撤权后送达的旧邀请消费无效果、消费永不复活停用行）；随后
     * 「撤权后重新邀请 → 前台重登重新入职 = 新 active 行」（重新授权正例，§4）。
     */
    @Test
    void revokedFrontdeskNotRevivedByReinviteRebindThenFreshRowOnNewInvite() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);

        invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, ownerId);
        bindFrontdesk("o-frontdesk", FRONTDESK_PHONE);
        long frontdeskId = identityIdByPhone(FRONTDESK_PHONE);
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId
                        + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'").get(0));
        assertEquals(200, status(invite(ownerTenantToken, FRONTDESK_PHONE)),
                "已有前台角色 → 再次邀请（PENDING 与 active 并存）");
        assertEquals(200, status(postJson("/api/tenant/staff/revoke", ownerTenantToken,
                Map.of("roleId", roleId))), "撤权");

        // 撤权后重登：角色不得恢复
        String reloginToken = relogin("o-frontdesk");
        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"),
                "重登不复活停用行（仍只有那一行，且保持停用）");
        assertEquals(List.of("INVALIDATED|REVOKED"),
                unconsumedInvitationState(tenantId, FRONTDESK_PHONE),
                "旧邀请已失效（未被消费）");
        assertEquals(0, myTenants(reloginToken).size(), "撤权后重登我的商户空");

        // 重新邀请 → 重登重新入职 = 新 active 行（重新授权正例）
        assertEquals(200, status(invite(ownerTenantToken, FRONTDESK_PHONE)));
        String rehiredToken = relogin("o-frontdesk");
        assertEquals(List.of("DISABLED|1|true", "ACTIVE|0|false"),
                roleState(frontdeskId, tenantId, "FRONTDESK"),
                "重新入职 = 新 active 行（旧行保持停用，不复活）");
        List<Map<String, Object>> merchants = myTenants(rehiredToken);
        assertEquals(1, merchants.size(), "重新入职后我的商户重新可见");
        assertEquals(tenantId, ((Number) merchants.get(0).get("tenantId")).longValue());
        assertEquals("FRONTDESK", merchants.get(0).get("roleType"));

        // 旧 roleId 撤新行（identity 级撤权语义）：管理员视角停留在旧行 id 上再撤一次，
        // 停的必须是当前 active 新行（三元组 CAS，非按行 id）——否则形成「旧行已停、新行存活」复活洞
        assertEquals(200, status(postJson("/api/tenant/staff/revoke", ownerTenantToken,
                Map.of("roleId", roleId))), "旧 roleId 再撤 = 幂等成功");
        assertEquals(List.of("DISABLED|1|true", "DISABLED|1|true"),
                roleState(frontdeskId, tenantId, "FRONTDESK"),
                "旧 roleId 撤权停用当前 active 行（identity 级语义，新行 version 1）");
        assertEquals(0, myTenants(rehiredToken).size(), "重新入职视角立即失效（无 active 行）");
    }

    // ------------------------------------------------ 转让（§8 v19）

    /**
     * 转让正例（新老板持 active MINIAPP 凭证）：新老板 OWNER active 直接物化、旧老板
     * OWNER 停用 + version+1、旧老板该租户会话立即 401、旧老板手机号未消费邀请同事务失效、
     * OWNER_TRANSFER 审计完整、旧老板重登我的商户不再含该租户、新老板可进入、终态恰一条
     * active OWNER（无双老板）。
     */
    @Test
    void transferOwnerSwapsRoleSessionsInvitationWithAudit() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);
        long newOwnerId = insertCredentialedIdentity("13700001003", "o-newowner");

        // 旧老板手机号 PENDING 邀请（转让须同事务失效）
        assertEquals(200, status(invite(ownerTenantToken, OWNER_PHONE)));
        assertEquals(200, status(getJson("/api/me", ownerTenantToken)), "转让前老板会话有效");

        assertEquals(200, status(postJson("/api/admin/tenants/" + tenantId + "/transfer-owner",
                adminToken, Map.of("newOwnerPhone", "13700001003"))), "转让应成功");

        assertEquals(List.of("ACTIVE|0|false"), roleState(newOwnerId, tenantId, "OWNER"),
                "新老板 OWNER active 直接物化（D17——不经邀请）");
        assertEquals(List.of("DISABLED|1|true"), roleState(ownerId, tenantId, "OWNER"),
                "旧老板 OWNER 停用 + version+1");
        assertEquals(401, status(getJson("/api/me", ownerTenantToken)),
                "旧老板该租户会话下一次请求即 401");
        assertEquals(List.of("INVALIDATED|REVOKED"),
                unconsumedInvitationState(tenantId, OWNER_PHONE),
                "旧老板手机号未消费邀请同事务失效");
        assertEquals(1, countRows("SELECT count(*) FROM role WHERE tenant_id = " + tenantId
                        + " AND role_type = 'OWNER' AND status = 'ACTIVE'"),
                "终态恰一条 active OWNER（无双老板）");
        assertEquals(List.of("OWNER_TRANSFER|TENANT|IDENTITY|" + adminId + "|" + tenantId + "|"
                        + newOwnerId + "|" + tenantId + "|newOwnerPhone=13700001003,oldOwnerIdentityId="
                        + ownerId + ",newOwnerIdentityId=" + newOwnerId),
                auditRows("OWNER_TRANSFER"), "OWNER_TRANSFER 审计行完整可追溯");
        // 旧老板重登 → 我的商户不再含该租户
        assertEquals(0, myTenants(issuePlatformToken(ownerId)).size(),
                "旧老板重登我的商户不再含该租户");
        // 新老板可进入（select-tenant 换发 TENANT/OWNER）
        ResponseEntity<Map<String, Object>> into = postSelectTenant(
                issuePlatformToken(newOwnerId), tenantId);
        assertEquals(200, status(into), "新老板可进入本租户");
        String newOwnerTenantToken = (String) into.getBody().get("token");
        Map<String, Object> me = getJson("/api/me", newOwnerTenantToken).getBody();
        assertEquals("TENANT", me.get("kind"));
        assertEquals("OWNER", me.get("roleType"));
    }

    /**
     * 转让前置失败（明确提示 + 零副作用）：新老板身份不存在 / 身份在但未登录过小程序
     * （D15 无 MINIAPP 凭证）/ 新老板即当前老板 / 目标租户已停用；正例——目标已是本租户
     * active 前台 → 停前台行 + 物化老板行（前台 TENANT 会话立即 401）。
     */
    @Test
    void transferOwnerPreconditionFailuresAndFrontdeskPromotion() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String transferPath = "/api/admin/tenants/" + tenantId + "/transfer-owner";
        long noCredId = insertIdentity("13700001004");

        // 新老板身份不存在
        ResponseEntity<Map<String, Object>> missing = postJson(transferPath, adminToken,
                Map.of("newOwnerPhone", "13700001904"));
        assertEquals(400, status(missing));
        assertTrue(message(missing).contains("不存在"), "明确提示身份不存在，实际: " + message(missing));
        // 身份在但无 MINIAPP 凭证（未登录过）
        ResponseEntity<Map<String, Object>> noCredential = postJson(transferPath, adminToken,
                Map.of("newOwnerPhone", "13700001004"));
        assertEquals(400, status(noCredential));
        assertTrue(message(noCredential).contains("未登录过"),
                "明确提示未登录过小程序（D15），实际: " + message(noCredential));
        // 新老板即当前老板
        ResponseEntity<Map<String, Object>> self = postJson(transferPath, adminToken,
                Map.of("newOwnerPhone", OWNER_PHONE));
        assertEquals(400, status(self));
        assertTrue(message(self).contains("当前老板"), "明确提示新老板即当前老板，实际: " + message(self));
        // 目标租户已停用
        long tenant2 = openTenantViaApi(adminToken, "华景口腔", "13700001905");
        exec("UPDATE tenant SET status = 'DISABLED', disabled_at = now() WHERE id = " + tenant2);
        ResponseEntity<Map<String, Object>> disabled = postJson(
                "/api/admin/tenants/" + tenant2 + "/transfer-owner", adminToken,
                Map.of("newOwnerPhone", "13700001003"));
        assertEquals(400, status(disabled));
        assertTrue(message(disabled).contains("停用"), "明确提示租户已停用，实际: " + message(disabled));
        // 缺 newOwnerPhone
        assertEquals(400, status(postJson(transferPath, adminToken, Map.of())));

        // 零副作用：失败面全部不落角色 / 会话 / 审计
        assertEquals(List.of("ACTIVE|0|false"), roleState(ownerId, tenantId, "OWNER"),
                "失败面不改老板角色行");
        assertEquals(0, countRows("SELECT count(*) FROM role WHERE tenant_id = " + tenantId
                + " AND role_type != 'OWNER'"), "失败面不物化新角色行");
        assertEquals(0, countRows("SELECT count(*) FROM session WHERE revoked"),
                "失败面不撤销任何会话");
        assertEquals(0, auditRows("OWNER_TRANSFER").size(), "失败面不落转让审计");
        assertTrue(noCredId > 0);

        // 正例：目标已是本租户 active 前台 → 停前台行 + 物化老板行
        long frontdeskId = insertCredentialedIdentity("13700001005", "o-fd-promo");
        insertRole(frontdeskId, tenantId, RoleType.FRONTDESK);
        String frontdeskTenantToken = issueTenantToken(frontdeskId, tenantId, RoleType.FRONTDESK);
        assertEquals(200, status(getJson("/api/me", frontdeskTenantToken)), "前台会话转让前有效");
        assertEquals(200, status(postJson(transferPath, adminToken,
                Map.of("newOwnerPhone", "13700001005"))), "前台升老板转让应成功");
        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"),
                "前台行停用");
        assertEquals(List.of("ACTIVE|0|false"), roleState(frontdeskId, tenantId, "OWNER"),
                "老板行物化");
        assertEquals(401, status(getJson("/api/me", frontdeskTenantToken)),
                "前台 TENANT 会话在升老板后立即 401（该身份该租户会话撤销）");
        assertEquals(1, countRows("SELECT count(*) FROM role WHERE tenant_id = " + tenantId
                + " AND role_type = 'OWNER' AND status = 'ACTIVE'"), "恰一条 active OWNER");
    }

    // ------------------------------------------------ 停用 / 启用（§8 v4 闭合）

    /**
     * 停用全效（租户 DISABLED + version+1 + 该租户全部会话立即 401 + TENANT_DISABLE 审计）、
     * 幂等停用（再停 200、version 不再递增、审计照落）；启用不复活（version 不递增、
     * 旧会话仍 401——撤销标记）、幂等启用；启用后重新进入成功（新会话携带当前版本）；
     * 未知租户 400。
     */
    @Test
    void disableThenEnableRevokesAllSessionsNoRevivalIdempotent() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        long frontdeskId = insertCredentialedIdentity(FRONTDESK_PHONE, "o-fd-disable");
        insertRole(frontdeskId, tenantId, RoleType.FRONTDESK);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);
        String frontdeskTenantToken = issueTenantToken(frontdeskId, tenantId, RoleType.FRONTDESK);
        String ownerPlatformToken = issuePlatformToken(ownerId);
        String disablePath = "/api/admin/tenants/" + tenantId + "/disable";
        String enablePath = "/api/admin/tenants/" + tenantId + "/enable";

        assertEquals(200, status(getJson("/api/me", ownerTenantToken)));
        assertEquals(200, status(getJson("/api/me", frontdeskTenantToken)));

        // 停用
        assertEquals(200, status(postJson(disablePath, adminToken, null)));
        assertEquals(List.of("DISABLED|1|true"), queryStrings(
                "SELECT status || '|' || version || '|' || (disabled_at IS NOT NULL) "
                        + "FROM tenant WHERE id = " + tenantId), "DISABLED + version+1");
        assertEquals(401, status(getJson("/api/me", ownerTenantToken)),
                "老板该租户会话立即 401");
        assertEquals(401, status(getJson("/api/me", frontdeskTenantToken)),
                "前台该租户会话立即 401");
        assertEquals(1, auditRows("TENANT_DISABLE").size(), "TENANT_DISABLE 审计");
        assertEquals(403, status(postSelectTenant(ownerPlatformToken, tenantId)),
                "停用后平台会话不可进入该租户（select-tenant 拒绝）");

        // 幂等停用
        assertEquals(200, status(postJson(disablePath, adminToken, null)), "已停用再停 = 幂等成功");
        assertEquals(List.of("DISABLED|1|true"), queryStrings(
                "SELECT status || '|' || version || '|' || (disabled_at IS NOT NULL) "
                        + "FROM tenant WHERE id = " + tenantId),
                "幂等停用不重复递增 version");
        assertEquals(2, auditRows("TENANT_DISABLE").size(), "幂等停用审计照落");

        // 启用：不复活
        assertEquals(200, status(postJson(enablePath, adminToken, null)));
        assertEquals(List.of("ACTIVE|1|true"), queryStrings(
                "SELECT status || '|' || version || '|' || (disabled_at IS NOT NULL) "
                        + "FROM tenant WHERE id = " + tenantId), "ACTIVE 且版本不递增");
        assertEquals(401, status(getJson("/api/me", ownerTenantToken)),
                "停用已撤销的旧会话在启用后仍 401（撤销标记，不复活）");
        assertEquals(401, status(getJson("/api/me", frontdeskTenantToken)),
                "前台旧会话同样不复活");
        assertEquals(1, auditRows("TENANT_ENABLE").size(), "TENANT_ENABLE 审计");
        // 幂等启用
        assertEquals(200, status(postJson(enablePath, adminToken, null)), "已启用再启 = 幂等成功");
        assertEquals(List.of("ACTIVE|1|true"), queryStrings(
                "SELECT status || '|' || version || '|' || (disabled_at IS NOT NULL) "
                        + "FROM tenant WHERE id = " + tenantId));
        assertEquals(2, auditRows("TENANT_ENABLE").size(), "幂等启用审计照落");

        // 启用后重新进入成功（重新登录语义：新会话携带当前版本）
        ResponseEntity<Map<String, Object>> into = postSelectTenant(ownerPlatformToken, tenantId);
        assertEquals(200, status(into), "启用后重新进入成功");
        Map<String, Object> me = getJson("/api/me", (String) into.getBody().get("token")).getBody();
        assertEquals("TENANT", me.get("kind"));

        // 未知租户
        assertEquals(400, status(postJson("/api/admin/tenants/999999/disable", adminToken, null)));
        assertEquals(400, status(postJson("/api/admin/tenants/999999/enable", adminToken, null)));
    }

    // ------------------------------------------------ 撤权 × 消费并发（§10「真实并发」）

    /**
     * 顺序一（撤权先提交）：撤权事务必须阻塞在前台 identity 行锁上（钉死撤权锁纪律——
     * 与绑定/消费事务在同一行上串行），持锁事务提交后撤权完成；随后到达的重登（NO_CHANGE
     * 消费路径）读到已失效邀请 → 跳过，无角色复活中间态。先提交者生效。
     */
    @Test
    void revokeBlocksOnFrontdeskIdentityRowLockLateRebindSkipsInvalidatedInvitation()
            throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);

        invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, ownerId);
        bindFrontdesk("o-frontdesk", FRONTDESK_PHONE);
        long frontdeskId = identityIdByPhone(FRONTDESK_PHONE);
        String frontdeskTenantToken = issueTenantToken(frontdeskId, tenantId, RoleType.FRONTDESK);
        assertEquals(200, status(invite(ownerTenantToken, FRONTDESK_PHONE)));
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId
                        + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'").get(0));

        CountDownLatch locked = new CountDownLatch(1);
        LockTxn holder = holdIdentityLockThen(frontdeskId,
                "UPDATE identity SET phone = phone WHERE id = " + frontdeskId, locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> responses = new CopyOnWriteArrayList<>();
        Thread revoke = new Thread(() -> responses.add(postJson("/api/tenant/staff/revoke",
                ownerTenantToken, Map.of("roleId", roleId))));
        revoke.start();
        holder.thread().join();
        assertTrue(holder.failures().isEmpty(),
                "撤权事务必须阻塞在前台 identity 行锁上（与消费同锁序串行）: " + holder.failures());
        revoke.join(15000);
        assertFalse(revoke.isAlive(), "撤权请求应在时限内完成");
        assertEquals(200, status(responses.get(0)), "撤权应成功");

        // 撤权已提交：迟到的重登不复活（顺序一终态）
        String reloginToken = relogin("o-frontdesk");
        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"),
                "迟到重登不物化新行（先提交者生效）");
        assertEquals(List.of("INVALIDATED|REVOKED"),
                unconsumedInvitationState(tenantId, FRONTDESK_PHONE));
        assertEquals(401, status(getJson("/api/me", frontdeskTenantToken)),
                "前台 TENANT 会话立即 401");
        assertEquals(0, myTenants(reloginToken).size());
    }

    /**
     * 顺序二（消费先提交）：重登事务（loginByCode 消费 PENDING）阻塞在前台 identity
     * 行锁上（钉死绑定锁纪律既有行为），持锁事务提交后重登完成物化新 active 行；随后
     * 撤权按 (身份, 租户, FRONTDESK) 三元组停用——停的是新物化的 active 行（CAS 非按
     * 行 id），无角色复活中间态。平台会话（租户无关）存活但我的商户为空。
     */
    @Test
    void rebindBlocksOnIdentityRowLockThenRevokeStopsFreshActiveRow() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);

        // 前台身份 + 凭证预置、PENDING 邀请在位、尚无角色行（重登将走物化路径）
        long frontdeskId = insertCredentialedIdentity(FRONTDESK_PHONE, "o-fd-order2");
        assertEquals(200, status(invite(ownerTenantToken, FRONTDESK_PHONE)));

        CountDownLatch locked = new CountDownLatch(1);
        LockTxn holder = holdIdentityLockThen(frontdeskId,
                "UPDATE identity SET phone = phone WHERE id = " + frontdeskId, locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> responses = new CopyOnWriteArrayList<>();
        Thread rebind = new Thread(() -> responses.add(postJson("/api/auth/miniapp/session", null,
                Map.of("code", "dev:openid:o-fd-order2"))));
        rebind.start();
        holder.thread().join();
        assertTrue(holder.failures().isEmpty(),
                "重登消费事务应阻塞在前台 identity 行锁上（既有绑定锁纪律）: " + holder.failures());
        rebind.join(15000);
        assertFalse(rebind.isAlive(), "重登请求应在时限内完成");
        assertEquals(200, status(responses.get(0)));
        assertEquals(List.of("ACTIVE|0|false"), roleState(frontdeskId, tenantId, "FRONTDESK"),
                "重登消费物化新 active 行");
        assertEquals(List.of("CONSUMED"), queryStrings(
                "SELECT status FROM invitation WHERE tenant_id = " + tenantId
                        + " AND phone = '" + FRONTDESK_PHONE + "'"), "邀请已消费");

        // 撤权（迟到方）：停的是新物化的 active 行（三元组 CAS，非按行 id）
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId + " AND role_type = 'FRONTDESK'").get(0));
        assertEquals(200, status(postJson("/api/tenant/staff/revoke", ownerTenantToken,
                Map.of("roleId", roleId))));
        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"),
                "撤权停用新物化的 active 行（先提交者生效，无复活中间态）");
        String reloginToken = (String) responses.get(0).getBody().get("token");
        assertEquals(200, status(getJson("/api/me", reloginToken)),
                "平台会话（租户无关）不受该租户撤权影响");
        assertEquals(0, myTenants(reloginToken).size(), "我的商户为空");
    }

    // ------------------------------------------------ 并发转让 / 授权 TOCTOU

    /**
     * 并发双转让（同租户两个不同目标）：两笔都排队进 grant 域锁（钉死转让的域锁纪律），
     * 域锁内串行——后到者读到先到者已提交的新老板并再次转让；终态恰一条 active OWNER
     * （无双老板）、两笔均 200、OWNER_TRANSFER 审计两行、旧老板会话 401。
     */
    @Test
    void concurrentTransfersSerializeOnGrantDomainSingleActiveOwner() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);
        long n1 = insertCredentialedIdentity("13700001071", "o-n1");
        long n2 = insertCredentialedIdentity("13700001072", "o-n2");
        String transferPath = "/api/admin/tenants/" + tenantId + "/transfer-owner";

        CountDownLatch locked = new CountDownLatch(1);
        LockTxn holder = holdGrantDomain(2, null, locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> responses = new CopyOnWriteArrayList<>();
        Thread t1 = new Thread(() -> responses.add(postJson(transferPath, adminToken,
                Map.of("newOwnerPhone", "13700001071"))));
        Thread t2 = new Thread(() -> responses.add(postJson(transferPath, adminToken,
                Map.of("newOwnerPhone", "13700001072"))));
        t1.start();
        t2.start();
        holder.thread().join();
        assertTrue(holder.failures().isEmpty(),
                "双转让必须排队进 grant 域锁（串行化）: " + holder.failures());
        t1.join(15000);
        t2.join(15000);
        assertFalse(t1.isAlive());
        assertFalse(t2.isAlive());
        assertEquals(2, responses.size());
        assertEquals(200, status(responses.get(0)), "第一笔转让应成功");
        assertEquals(200, status(responses.get(1)), "第二笔转让应成功（域锁内串行重读当前老板）");

        List<String> activeOwner = queryStrings("SELECT identity_id FROM role WHERE tenant_id = "
                + tenantId + " AND role_type = 'OWNER' AND status = 'ACTIVE'");
        assertEquals(1, activeOwner.size(), "终态恰一条 active OWNER（无双老板）");
        long activeId = Long.parseLong(activeOwner.get(0));
        assertTrue(activeId == n1 || activeId == n2, "终态老板为两目标之一，实际: " + activeId);
        assertEquals(List.of("DISABLED|1|true"), roleState(ownerId, tenantId, "OWNER"),
                "原老板 OWNER 行停用");
        assertEquals(2, auditRows("OWNER_TRANSFER").size(), "两笔转让审计齐全");
        assertEquals(401, status(getJson("/api/me", ownerTenantToken)), "原老板会话 401");
    }

    /**
     * disable 的授权 TOCTOU 闭合（T8 openTenant 同型）：被测 disable 请求已过过滤器与
     * AdminGuard（grant 仍 ACTIVE）、阻塞在 grant 域锁入口时，撤销操作人 grant 并提交；
     * 域锁内 requireActiveOperator 重验 → 409 拒绝、租户零副作用、无 TENANT_DISABLE 审计；
     * 随后同一令牌下一请求 401（grant 撤销致会话失效——纯 SQL 撤销不撤会话，409 证明的是
     * 服务层锁内重验而非过滤器拦截）。
     */
    @Test
    void disableRejectedWhenOperatorGrantRevokedAfterGuardPass() throws Exception {
        long adminId = bootstrapFirstAdmin();
        openTenantViaApi(issueToken(adminId, SessionKind.PLATFORM_ADMIN), "康桥口腔", OWNER_PHONE);
        long tenantId = Long.parseLong(queryStrings(
                "SELECT id FROM tenant WHERE name = '康桥口腔'").get(0));

        PlatformAdminGrantService.GrantView granted = grantService.grant("13700001973", adminId);
        String grantedToken = issueToken(granted.identityId(), SessionKind.PLATFORM_ADMIN);

        CountDownLatch locked = new CountDownLatch(1);
        String revokeGrantSql = "UPDATE platform_admin_grant SET status = 'REVOKED', "
                + "revoked_at = now() WHERE id = " + granted.grantId();
        LockTxn holder = holdGrantDomain(1, revokeGrantSql, locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> responses = new CopyOnWriteArrayList<>();
        Thread disable = new Thread(() -> responses.add(postJson(
                "/api/admin/tenants/" + tenantId + "/disable", grantedToken, null)));
        disable.start();
        holder.thread().join();
        assertTrue(holder.failures().isEmpty(),
                "disable 应阻塞在 grant 域锁（Guard 已放行、服务未执行）: " + holder.failures());
        disable.join(15000);
        assertFalse(disable.isAlive());

        assertEquals(409, status(responses.get(0)),
                "Guard 放行后 grant 撤销已提交 → 服务层锁内重验拒绝 409");
        assertEquals(List.of("ACTIVE|0|false"), queryStrings(
                        "SELECT status || '|' || version || '|' || (disabled_at IS NOT NULL) "
                                + "FROM tenant WHERE id = " + tenantId),
                "拒绝须零副作用（租户不动）");
        assertEquals(0, auditRows("TENANT_DISABLE").size(), "拒绝须零副作用（无审计）");
        assertEquals(0, countRows(
                "SELECT count(*) FROM session WHERE tenant_id = " + tenantId + " AND revoked"),
                "拒绝须零副作用（不撤会话）");
        assertEquals(401, status(getJson("/api/admin/tenants", grantedToken)),
                "grant 撤销后同一令牌下一请求 401（会话层失效）");
    }
}
