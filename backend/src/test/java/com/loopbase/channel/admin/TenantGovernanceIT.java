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

    /**
     * 持 session 行锁交错事务（holdIdentityLockThen 变体，T11 修复轮）：独立 JDBC 事务
     * 锁 session 行 FOR UPDATE → updateSql（真实 UPDATE 分配 xid）→ locked → 等待被测
     * 事务阻塞在本事务行锁上 → confirmed → 等待 release 才提交。confirmed→release 的
     * 窗口由测试体填充（触发第二个被测请求并确认其阻塞或提交），把交错钉死在持锁事务
     * 提交前——修复前后被测请求阻塞点不同（行锁 vs 身份行锁），窗口本身两种语义下均成立。
     */
    private LockTxn holdSessionLockUntilReleased(long sessionId, String updateSql,
                                                 CountDownLatch locked, CountDownLatch confirmed,
                                                 CountDownLatch release) {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> {
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.executeQuery("SELECT id FROM session WHERE id = " + sessionId
                            + " FOR UPDATE");
                    st.executeUpdate(updateSql);
                    locked.countDown();
                    awaitTestTxnBlockedOnOurLock(st);
                    confirmed.countDown();
                    release.await();
                }
                conn.commit();
            } catch (Throwable e) {
                failures.add(e);
                locked.countDown();
                confirmed.countDown();
            }
        });
        t.start();
        return new LockTxn(t, failures);
    }

    /**
     * 持 identity 行锁直到释放（holdIdentityLockThen 的 confirmed/release 变体，T11 修复轮
     * P1-3 钉死件）：锁行 → updateSql → locked → 等待被测事务阻塞 → confirmed → release
     * 才提交——转让须在撤权持有域锁且阻塞在身份行锁期间排队（修复后）而非径直完成（修复前）。
     */
    private LockTxn holdIdentityLockUntilReleased(long identityId, String updateSql,
                                                  CountDownLatch locked, CountDownLatch confirmed,
                                                  CountDownLatch release) {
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
                    confirmed.countDown();
                    release.await();
                }
                conn.commit();
            } catch (Throwable e) {
                failures.add(e);
                locked.countDown();
                confirmed.countDown();
            }
        });
        t.start();
        return new LockTxn(t, failures);
    }

    /**
     * 等待 ≥expected 个非本测试进程后端正在等锁（pg_stat_activity；T11 修复轮统一观测：
     * 修复前后第二个被测请求的阻塞点不同——session 行锁 vs identity 行锁——但「已在等锁」
     * 两种语义下均成立，10s 超时显式失败）。
     */
    private void awaitBackendsWaitingOnLocks(int expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (countRows("SELECT count(*) FROM pg_stat_activity"
                    + " WHERE wait_event_type = 'Lock' AND pid <> pg_backend_pid()") >= expected) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(expected + " 个被测事务 10s 内未进入等锁状态——交错未固定，"
                + "本测试不得以未确认的时序出结果");
    }

    /**
     * 等待撤权已抵达临界区：已提交（前台角色停用——修复前：撤权在迟到轮换被钉住期间
     * 径直完成）或已阻塞（≥2 个等锁后端——修复后：撤权阻塞在轮换持有的身份行锁上）。
     * 两分支互斥于修复语义，任一成立即交错已固定。
     */
    private void awaitRevokeCommittedOrBlockedOnRotation(long identityId, long tenantId)
            throws Exception {
        String sql = "SELECT (SELECT count(*) FROM role WHERE identity_id = " + identityId
                + " AND tenant_id = " + tenantId + " AND role_type = 'FRONTDESK'"
                + " AND status = 'DISABLED') > 0"
                + " OR (SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                + " AND pid <> pg_backend_pid()) >= 2";
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (queryStrings(sql).get(0).equals("t")) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("撤权 10s 内既未提交也未阻塞在身份行锁上——交错未固定，"
                + "本测试不得以未确认的时序出结果");
    }

    /** 等待 ≥min 个被测事务排队进 grant 域 advisory 锁（测试体侧观测，T11 修复轮 P1-3）。 */
    private void awaitGrantDomainWaitersFromBody(int min) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (countRows("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory'"
                    + " AND NOT granted AND classid = 0 AND objid = 920501") >= min) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(min + " 个被测事务 10s 内未排队进 grant 域锁——撤权与转让未串行，"
                + "本测试不得以未确认的时序出结果");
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

    // ------------------------------------------------ T11 修复轮（Astra 复审三 P1 回归）

    /**
     * P1-1 撤权后旧 token 在重新入职后复活（Astra 已复现）：迟到 selectTenant 在撤权前
     * 读角色快照（v0 ACTIVE）、被钉在旧平台会话行锁上、撤权在其 INSERT 前提交（扫不到
     * 未插入的会话行）→ 逃逸会话 revoked=false + roleVersion=0：撤权后先 401（无 active
     * 角色），重新邀请 + 重登物化新 active 行 v0 后版本等值通过 → 复活。修复语义：
     * selectTenant 读快照前持 identity 行锁至签发提交——撤权（同锁序）必排其后，其会话
     * 扫除必然覆盖逃逸会话 → 永久 401。
     */
    @Test
    void lateSelectTenantSessionStaysDeadAcrossRehireAfterRevoke() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);
        assertEquals(200, status(invite(ownerTenantToken, FRONTDESK_PHONE)));
        bindFrontdesk("o-revive", FRONTDESK_PHONE);
        long frontdeskId = identityIdByPhone(FRONTDESK_PHONE);
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId
                        + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'").get(0));
        SessionService.IssuedSession platform = sessionService.issue(new SessionService.IssueSpec(
                frontdeskId, SessionKind.PLATFORM, false, null, null, null, null,
                SessionChannel.MINIAPP, "dev:openid:o-revive"));

        // 钉住轮换：迟到 selectTenant 阻塞在旧平台会话行 UPDATE 上（快照已读，INSERT 未发）
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdSessionLockUntilReleased(platform.sessionId(),
                "UPDATE session SET expires_at = expires_at WHERE id = " + platform.sessionId(),
                locked, confirmed, release);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> rotateResponses = new CopyOnWriteArrayList<>();
        List<ResponseEntity<Map<String, Object>>> revokeResponses = new CopyOnWriteArrayList<>();
        Thread rotate = new Thread(() -> rotateResponses
                .add(postSelectTenant(platform.token(), tenantId)));
        Thread revoke = new Thread(() -> revokeResponses.add(postJson(
                "/api/admin/tenants/" + tenantId + "/roles/" + roleId + "/revoke",
                adminToken, null)));
        try {
            rotate.start();
            assertTrue(confirmed.await(10, TimeUnit.SECONDS),
                    "迟到 selectTenant 未阻塞在旧平台会话行锁上");
            // 撤权：修复前在轮换被钉期间径直提交（逃逸会话不在其扫除集）；修复后阻塞在
            // 轮换持有的 identity 行锁上（awaitRevokeCommittedOrBlockedOnRotation 兼容观测两分支）
            revoke.start();
            awaitRevokeCommittedOrBlockedOnRotation(frontdeskId, tenantId);
        } finally {
            release.countDown();
        }

        holder.thread().join();
        assertTrue(holder.failures().isEmpty(), "持锁交错事务自身应无异常: " + holder.failures());
        rotate.join(15000);
        revoke.join(15000);
        assertFalse(rotate.isAlive(), "迟到 selectTenant 应在时限内完成");
        assertFalse(revoke.isAlive(), "撤权应在时限内完成");
        assertEquals(200, status(rotateResponses.get(0)), "迟到 selectTenant 完成换发（逃逸会话成形）");
        assertEquals(200, status(revokeResponses.get(0)), "撤权成功");
        String escapedToken = (String) rotateResponses.get(0).getBody().get("token");

        // 撤权后先失效（修复前后一致——此时无 active 角色行 / 逃逸会话已被扫除）
        assertEquals(401, status(getJson("/api/me", escapedToken)), "撤权后逃逸 token 先 401");

        // 重新入职：新邀请 + 原 openid 重登（NO_CHANGE 消费物化新 active 行 v0）
        assertEquals(200, status(invite(ownerTenantToken, FRONTDESK_PHONE)));
        String reloginToken = relogin("o-revive");
        assertEquals(List.of("DISABLED|1|true", "ACTIVE|0|false"),
                roleState(frontdeskId, tenantId, "FRONTDESK"), "重新入职物化新 active 行");
        assertEquals(1, myTenants(reloginToken).size(), "重登后我的商户恢复可见");

        // 判别点：逃逸 token 不得随重新入职复活（修复前版本等值通过 → 200）
        assertEquals(401, status(getJson("/api/me", escapedToken)),
                "撤权后签发的旧 token 经重新入职不得复活（会话撤销/版本失效为终态）");
        assertEquals(1, auditRows("ROLE_REVOKE").size(), "管理员面撤权审计在位");
    }

    /**
     * P1-2 撤权与返回商户选择死锁（Astra 已复现）：轮换路径 session UPDATE → 新 session
     * INSERT（identity FK FOR KEY SHARE）与撤权 identity FOR UPDATE → session UPDATE
     * 反向成环。钉死交错：backToPlatform 阻塞在旧租户会话行 UPDATE 上，撤权随后到达并
     * 阻塞（修复前：session 行扫除，与轮换成环；修复后：轮换持有的 identity 行锁），
     * 释放后双方必须都成功——修复前 PG 死锁检测杀其一（500）或轮换 CAS 落空（非 2xx），
     * 修复后 identity → session 单向锁序保证串行完成。
     */
    @Test
    void backToPlatformAndRevokeInterleaveWithoutDeadlockBothSucceed() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        assertEquals(200, status(invite(issueTenantToken(identityIdByPhone(OWNER_PHONE),
                tenantId, RoleType.OWNER), FRONTDESK_PHONE)));
        bindFrontdesk("o-deadlock", FRONTDESK_PHONE);
        long frontdeskId = identityIdByPhone(FRONTDESK_PHONE);
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId
                        + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'").get(0));
        SessionService.IssuedSession tenantSession = sessionService.issue(
                new SessionService.IssueSpec(frontdeskId, SessionKind.TENANT, false, tenantId,
                        RoleType.FRONTDESK, 0L, 0L, SessionChannel.MINIAPP,
                        "dev:openid:o-deadlock"));

        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdSessionLockUntilReleased(tenantSession.sessionId(),
                "UPDATE session SET expires_at = expires_at WHERE id = "
                        + tenantSession.sessionId(),
                locked, confirmed, release);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> rotateResponses = new CopyOnWriteArrayList<>();
        List<ResponseEntity<Map<String, Object>>> revokeResponses = new CopyOnWriteArrayList<>();
        Thread rotate = new Thread(() -> rotateResponses.add(postJson(
                "/api/session/back-to-platform", tenantSession.token(), null)));
        Thread revoke = new Thread(() -> revokeResponses.add(postJson(
                "/api/admin/tenants/" + tenantId + "/roles/" + roleId + "/revoke",
                adminToken, null)));
        try {
            rotate.start();
            assertTrue(confirmed.await(10, TimeUnit.SECONDS),
                    "backToPlatform 未阻塞在旧租户会话行锁上");
            revoke.start();
            awaitBackendsWaitingOnLocks(2);
        } finally {
            release.countDown();
        }

        holder.thread().join();
        assertTrue(holder.failures().isEmpty(), "持锁交错事务自身应无异常: " + holder.failures());
        rotate.join(15000);
        revoke.join(15000);
        assertFalse(rotate.isAlive(), "backToPlatform 应在时限内完成（不得死锁挂起）");
        assertFalse(revoke.isAlive(), "撤权应在时限内完成（不得死锁挂起）");
        assertEquals(200, status(rotateResponses.get(0)),
                "backToPlatform 应成功（identity → session 单向锁序，无死锁无落空）");
        assertEquals(200, status(revokeResponses.get(0)), "撤权应成功");

        // 终态：前台角色停用、旧租户会话撤销、轮换新平台会话存活可用
        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"));
        assertEquals(List.of("t"), queryStrings("SELECT revoked FROM session WHERE id = "
                + tenantSession.sessionId()), "旧租户会话已撤销");
        ResponseEntity<Map<String, Object>> me = getJson("/api/me",
                (String) rotateResponses.get(0).getBody().get("token"));
        assertEquals(200, status(me), "轮换新平台会话可用");
        assertEquals("PLATFORM", me.getBody().get("kind"), "返回商户选择后为平台会话");
        assertEquals(1, auditRows("ROLE_REVOKE").size(), "撤权审计在位");
    }

    /**
     * P1-3 旧 OWNER 在转让提交后仍完成撤权（Astra 静态确认）：老板面撤权的 OWNER 纯读
     * 校验不进转让共用锁域——请求过检后阻塞在前台 identity 行锁上，期间转让提交（旧老板
     * 停用、新老板物化），撤权恢复后仍完成。钉死交错：撤权阻塞在身份行锁上（修复前已在
     * 域锁外过检；修复后持域锁再校验），转让随后发起必须排队进 grant 域锁（修复后语义）
     * 而非径直完成（修复前）——释放后双方串行完成，撤权的老板校验因转让必然排其后而成立。
     */
    @Test
    void ownerRevokeSerializesWithTransferOnGrantDomain() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);
        assertEquals(200, status(invite(ownerTenantToken, FRONTDESK_PHONE)));
        bindFrontdesk("o-p13", FRONTDESK_PHONE);
        long frontdeskId = identityIdByPhone(FRONTDESK_PHONE);
        long roleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId
                        + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'").get(0));
        long newBossId = insertCredentialedIdentity("13700001073", "o-newboss-p13");
        String transferPath = "/api/admin/tenants/" + tenantId + "/transfer-owner";

        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdIdentityLockUntilReleased(frontdeskId,
                "UPDATE identity SET phone = phone WHERE id = " + frontdeskId,
                locked, confirmed, release);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> revokeResponses = new CopyOnWriteArrayList<>();
        List<ResponseEntity<Map<String, Object>>> transferResponses = new CopyOnWriteArrayList<>();
        Thread revoke = new Thread(() -> revokeResponses.add(postJson("/api/tenant/staff/revoke",
                ownerTenantToken, Map.of("roleId", roleId))));
        Thread transfer = new Thread(() -> transferResponses.add(postJson(transferPath,
                adminToken, Map.of("newOwnerPhone", "13700001073"))));
        try {
            // 老板面撤权：阻塞在撤权核心的前台 identity 行锁上（OWNER 校验已过——修复前窗口本体）
            revoke.start();
            assertTrue(confirmed.await(10, TimeUnit.SECONDS),
                    "老板面撤权未阻塞在前台 identity 行锁上");
            // 转让：修复后必须排队进 grant 域锁（撤权持域锁阻塞在身份行锁）——修复前径直完成
            transfer.start();
            awaitGrantDomainWaitersFromBody(1);
        } finally {
            release.countDown();
        }

        holder.thread().join();
        assertTrue(holder.failures().isEmpty(), "持锁交错事务自身应无异常: " + holder.failures());
        revoke.join(15000);
        transfer.join(15000);
        assertFalse(revoke.isAlive(), "老板面撤权应在时限内完成");
        assertFalse(transfer.isAlive(), "转让应在时限内完成");
        assertEquals(200, status(revokeResponses.get(0)), "老板面撤权应成功（串行先行）");
        assertEquals(200, status(transferResponses.get(0)), "转让应成功（域锁内串行重读当前老板）");

        // 终态：前台停用、旧老板 OWNER 停用且会话失效、新老板物化、恰一条 active OWNER
        assertEquals(List.of("DISABLED|1|true"), roleState(frontdeskId, tenantId, "FRONTDESK"));
        assertEquals(List.of("DISABLED|1|true"), roleState(ownerId, tenantId, "OWNER"));
        assertEquals(List.of("ACTIVE|0|false"), roleState(newBossId, tenantId, "OWNER"));
        assertEquals(List.of(String.valueOf(newBossId)), queryStrings(
                "SELECT identity_id FROM role WHERE tenant_id = " + tenantId
                        + " AND role_type = 'OWNER' AND status = 'ACTIVE'"));
        assertEquals(401, status(getJson("/api/me", ownerTenantToken)), "旧老板会话 401");
        assertEquals(1, auditRows("OWNER_TRANSFER").size(), "转让审计在位");
    }

    /**
     * F1 停用租户与返回商户选择死锁（对称扫描发现）：disableTenant 尾部 TENANT_DISABLE
     * 审计 INSERT 对 operator identity 行取 FOR KEY SHARE（admin_audit FK），排在租户行
     * UPDATE 与会话扫除之后——operator == 轮换身份（管理员兼商户角色双标签页）时与
     * backToPlatform（identity FOR UPDATE → session UPDATE）反向成环：停用持扫除的租户
     * 会话行等审计 KEY SHARE × 轮换持 identity 行等该会话行 CAS，PG 死锁检测杀其一
     * （500）。修复语义：审计前移事务首（KEY SHARE 先于租户行/扫除锁，identity 先行
     * 不变量）——轮换排队在停用的 KEY SHARE 上，停用先提交，轮换撤销 CAS 落空被拒
     * （403 终态拒绝，非 500）。
     */
    @Test
    void disableAndBackToPlatformInterleaveWithoutDeadlock() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        // 管理员兼商户（前台）角色 + 直签 TENANT 会话——operator == 轮换身份的触发面
        insertRole(adminId, tenantId, RoleType.FRONTDESK);
        SessionService.IssuedSession tenantSession = sessionService.issue(
                new SessionService.IssueSpec(adminId, SessionKind.TENANT, false, tenantId,
                        RoleType.FRONTDESK, 0L, 0L, SessionChannel.MINIAPP, "dev:openid:o-f1"));

        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdSessionLockUntilReleased(tenantSession.sessionId(),
                "UPDATE session SET expires_at = expires_at WHERE id = "
                        + tenantSession.sessionId(),
                locked, confirmed, release);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> disableResponses = new CopyOnWriteArrayList<>();
        List<ResponseEntity<Map<String, Object>>> rotateResponses = new CopyOnWriteArrayList<>();
        Thread disable = new Thread(() -> disableResponses.add(postJson(
                "/api/admin/tenants/" + tenantId + "/disable", adminToken, null)));
        Thread rotate = new Thread(() -> rotateResponses.add(postJson(
                "/api/session/back-to-platform", tenantSession.token(), null)));
        try {
            // 停用先至：阻塞在按租户扫除的会话行 UPDATE 上（修复前审计未发；修复后审计已先行）
            disable.start();
            assertTrue(confirmed.await(10, TimeUnit.SECONDS),
                    "停用租户未阻塞在租户会话行扫除上");
            // 轮换后至：修复前持 operator identity FOR UPDATE 阻塞在旧租户会话行 CAS 上，
            // 释放后与尾部审计 KEY SHARE 成环；修复后排队在审计先行的 KEY SHARE 上——
            // 两种语义下均 ≥2 等锁后端（阻塞点不同，观测统一）
            rotate.start();
            awaitBackendsWaitingOnLocks(2);
        } finally {
            release.countDown();
        }

        holder.thread().join();
        assertTrue(holder.failures().isEmpty(), "持锁交错事务自身应无异常: " + holder.failures());
        disable.join(15000);
        rotate.join(15000);
        assertFalse(disable.isAlive(), "停用租户应在时限内完成（不得死锁挂起）");
        assertFalse(rotate.isAlive(), "backToPlatform 应在时限内完成（不得死锁挂起）");
        assertEquals(200, status(disableResponses.get(0)),
                "停用租户应成功（审计先行，无死锁）");
        assertEquals(403, status(rotateResponses.get(0)),
                "backToPlatform 应为明确拒绝（停用先提交，轮换撤销 CAS 落空——终态拒绝非 500）");
        assertEquals("会话已过期或已被并发换发或撤销", message(rotateResponses.get(0)),
                "拒绝点 = 撤销 CAS 落空（源会话已被停用扫除撤销）");

        // 终态：租户停用、旧租户会话撤销、旧 token 401；管理员平台会话不随商户角色停用失效
        assertEquals(List.of("t"), queryStrings("SELECT revoked FROM session WHERE id = "
                + tenantSession.sessionId()), "旧租户会话已被停用扫除撤销");
        assertEquals(List.of("DISABLED"), queryStrings("SELECT status FROM tenant WHERE id = "
                + tenantId), "租户已停用");
        assertEquals(401, status(getJson("/api/me", tenantSession.token())), "旧租户 token 401");
        assertEquals(200, status(getJson("/api/me", adminToken)), "管理员平台会话不受停用影响");
        assertEquals(1, auditRows("TENANT_DISABLE").size(), "停用审计在位");
    }

    /**
     * F2 旧 OWNER 生成邀请与转让的串行窗口（对称扫描发现，P1-3 同型）：generateFrontdesk
     * 的 OWNER 纯读校验不进转让共用锁域——请求过检后阻塞在邀请 INSERT 的 created_by FK
     * FOR KEY SHARE（老板身份行）上，期间转让提交（旧老板停用、新老板物化），邀请仍生成
     * PENDING（转让的失效①只按旧老板手机号收口，不失效其创建的邀请）。修复语义：先生
     * 域锁再校验 OWNER（P1-3 同型）——转让必排队其后，校验时点即串行点。钉死交错：
     * 邀请阻塞在老板身份行锁上（OWNER 校验已过——修复前窗口本体），转让随后发起必须
     * 排队进 grant 域锁（修复后语义）而非径直完成（修复前）。
     */
    @Test
    void ownerInviteSerializesWithTransferOnGrantDomain() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        String ownerTenantToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);
        long newBossId = insertCredentialedIdentity("13700001074", "o-newboss-f2");
        String transferPath = "/api/admin/tenants/" + tenantId + "/transfer-owner";

        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdIdentityLockUntilReleased(ownerId,
                "UPDATE identity SET phone = phone WHERE id = " + ownerId,
                locked, confirmed, release);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> inviteResponses = new CopyOnWriteArrayList<>();
        List<ResponseEntity<Map<String, Object>>> transferResponses = new CopyOnWriteArrayList<>();
        Thread invite = new Thread(() -> inviteResponses.add(
                invite(ownerTenantToken, "13700001075")));
        Thread transfer = new Thread(() -> transferResponses.add(postJson(transferPath,
                adminToken, Map.of("newOwnerPhone", "13700001074"))));
        try {
            // 老板面邀请：OWNER 校验已过，阻塞在邀请 INSERT 的 created_by FK KEY SHARE 上
            invite.start();
            assertTrue(confirmed.await(10, TimeUnit.SECONDS),
                    "生成邀请未阻塞在老板身份行锁上");
            // 转让：修复后必须排队进 grant 域锁（邀请持域锁阻塞在身份行锁）——修复前
            // 域锁空闲径直完成（其身份行锁晚至，只能阻塞在持锁事务上，未与邀请串行）
            transfer.start();
            awaitGrantDomainWaitersFromBody(1);
        } finally {
            release.countDown();
        }

        holder.thread().join();
        assertTrue(holder.failures().isEmpty(), "持锁交错事务自身应无异常: " + holder.failures());
        invite.join(15000);
        transfer.join(15000);
        assertFalse(invite.isAlive(), "生成邀请应在时限内完成");
        assertFalse(transfer.isAlive(), "转让应在时限内完成");
        assertEquals(200, status(inviteResponses.get(0)), "生成邀请应成功（串行先行）");
        assertEquals(200, status(transferResponses.get(0)), "转让应成功（域锁内串行重读当前老板）");

        // 终态：邀请 PENDING 落库（生成时点老板在位——串行先行语义下合法）、旧老板停用、
        // 新老板物化、恰一条 active OWNER、旧老板会话 401
        assertEquals(List.of("PENDING|"), unconsumedInvitationState(tenantId, "13700001075"),
                "邀请在转让串行先行下生成（域锁序 = 校验时点序）");
        assertEquals(List.of("DISABLED|1|true"), roleState(ownerId, tenantId, "OWNER"));
        assertEquals(List.of("ACTIVE|0|false"), roleState(newBossId, tenantId, "OWNER"));
        assertEquals(List.of(String.valueOf(newBossId)), queryStrings(
                "SELECT identity_id FROM role WHERE tenant_id = " + tenantId
                        + " AND role_type = 'OWNER' AND status = 'ACTIVE'"));
        assertEquals(401, status(getJson("/api/me", ownerTenantToken)), "旧老板会话 401");
        assertEquals(1, auditRows("OWNER_TRANSFER").size(), "转让审计在位");
    }

    /**
     * F3 grant 停用与商户选择死锁（Astra P1 / 对称扫描 F3）：revoke 尾部 ADMIN_REVOKE
     * 审计 INSERT 经 grantee FK 对 identity 行取 FOR KEY SHARE（admin_audit.target FK，
     * V1:181），排在平台会话扫除（kind IN (PLATFORM, PLATFORM_ADMIN)，含受限行）之后
     * ——与 selectTenant（identity FOR UPDATE → 撤销旧平台会话 CAS）反序成环。钉死
     * 交错：老板身份持双帽（OWNER 角色 + 直插 active grant + 直签平台会话）→ 持锁
     * 事务锁老板 identity 行 → selectTenant 先排队（identity FOR UPDATE）→ revoke
     * 后至（grant CAS 得手、平台会话扫除得手、尾部审计 KEY SHARE 排队其后）→ 释放 →
     * selectTenant 先得 identity、轮换撤销 CAS 阻塞在 revoke 未提交的扫除 UPDATE 上
     * 成环，PG 死锁检测杀其一（500）。修复语义（审计前移到平台会话扫除之前，F1 同型
     * 位置交换）：revoke 的 KEY SHARE 先行排队——selectTenant 先提交（旧平台会话轮换
     * 撤销 + 新 TENANT 会话签发），revoke 随后扫除落空 0 行（旧会话已撤销）照常提交，
     * 新 TENANT 会话不随 grant 停用（kind 过滤排除商户会话）。
     */
    @Test
    void grantRevokeAndSelectTenantInterleaveWithoutDeadlock() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String adminToken = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(adminToken, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        // 老板的第二顶帽子：直插 active grant（adminId 在位保底，≥2 active 过「至少一名」校验）
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status)"
                + " VALUES (" + ownerId + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')", "老板直插 active grant");
        String platformToken = issuePlatformToken(ownerId);
        long grantId = Long.parseLong(queryStrings(
                "SELECT id FROM platform_admin_grant WHERE grantee_identity_id = " + ownerId
                        + " AND status = 'ACTIVE'").get(0));

        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn holder = holdIdentityLockUntilReleased(ownerId,
                "UPDATE identity SET phone = phone WHERE id = " + ownerId,
                locked, confirmed, release);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> selectResponses = new CopyOnWriteArrayList<>();
        List<ResponseEntity<Map<String, Object>>> revokeResponses = new CopyOnWriteArrayList<>();
        Thread selectTenant = new Thread(() -> selectResponses.add(
                postSelectTenant(platformToken, tenantId)));
        Thread revoke = new Thread(() -> revokeResponses.add(postJson(
                "/api/admin/grants/" + grantId + "/revoke", adminToken, null)));
        try {
            // 商户选择先至：阻塞在老板 identity 行 FOR UPDATE 上（修复前后的公共路径）
            selectTenant.start();
            assertTrue(confirmed.await(10, TimeUnit.SECONDS), "selectTenant 未阻塞在 identity 行锁上");
            // 停用后至：修复前扫除平台会话后阻塞在尾部审计 KEY SHARE；修复后阻塞在前移的
            // 审计 KEY SHARE——两种语义下与 selectTenant 一起 ≥2 等锁后端（观测统一）
            revoke.start();
            awaitBackendsWaitingOnLocks(2);
        } finally {
            release.countDown();
        }

        holder.thread().join();
        assertTrue(holder.failures().isEmpty(), "持锁交错事务自身应无异常: " + holder.failures());
        selectTenant.join(15000);
        revoke.join(15000);
        assertFalse(selectTenant.isAlive(), "selectTenant 应在时限内完成（不得死锁挂起）");
        assertFalse(revoke.isAlive(), "停用授权应在时限内完成（不得死锁挂起）");
        assertEquals(200, status(selectResponses.get(0)), "selectTenant 应成功（identity 先行）");
        assertEquals(200, status(revokeResponses.get(0)), "停用授权应成功（审计先行，无死锁）");
        String tenantToken = (String) selectResponses.get(0).getBody().get("token");

        // 终态：grant REVOKED、旧平台会话撤销（旧 token 401）、新 TENANT 会话存活且
        // 不随 grant 停用、ADMIN_REVOKE 审计在位
        assertEquals(List.of("REVOKED"), queryStrings(
                "SELECT status FROM platform_admin_grant WHERE id = " + grantId), "grant 已停用");
        assertEquals(401, status(getJson("/api/me", platformToken)), "旧平台会话 401");
        ResponseEntity<Map<String, Object>> me = getJson("/api/me", tenantToken);
        assertEquals(200, status(me), "轮换出的 TENANT 会话存活");
        assertEquals("TENANT", me.getBody().get("kind"), "新会话为 TENANT（不随 grant 停用）");
        assertEquals(1, auditRows("ADMIN_REVOKE").size(), "停用审计在位");
    }
}
