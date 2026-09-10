package com.loopbase.channel.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.channel.shared.AdminGuard;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.AdminGrantException;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 管理员授权域 IT（计划 T4 验收，§8 ② v5–v8 + §10 断言组 + v9 单一权威源）：
 * 首 bootstrap（不造 role + 审计）、表非空永久拒绝（含全 REVOKED 后）、
 * 并发 bootstrap 至多一个成功、最后一名拒绝撤销 + 同事务撤会话、
 * 两名并发互停至多一个提交、伪造管理员 role 无权限（守卫只认 grant）、
 * grant 审计平台范围 + 受影响租户清单；复审修复回归：撤权操作人在途授予 /
 * 停用被锁内重校验拒绝（P1）、无效请求体 / 非法 {id} 统一 400（P2）。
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
class AdminGrantIT extends AbstractPostgresIT {

    private static final String BOOTSTRAP_PHONE = "13900009000";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private PlatformAdminGrantService grantService;

    // ---------------------------------------------------------------- helpers

    private ResponseEntity<Map<String, Object>> exchange(HttpMethod method, String path,
                                                         String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        HttpEntity<Object> entity = body == null ? new HttpEntity<>(headers) : new HttpEntity<>(body, headers);
        return rest.exchange(path, method, entity,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private static int status(ResponseEntity<?> response) {
        return response.getStatusCode().value();
    }

    private long identityIdByPhone(String phone) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private long grantIdOf(long identityId) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM platform_admin_grant WHERE grantee_identity_id = " + identityId
                        + " ORDER BY id LIMIT 1").get(0));
    }

    /** 空库 bootstrap（断言 200）并返回管理员身份 id。 */
    private long bootstrapFirstAdmin() throws SQLException {
        assertEquals(200, status(exchange(HttpMethod.POST, "/api/admin/bootstrap", null, null)),
                "空库 bootstrap 应成功");
        return identityIdByPhone(BOOTSTRAP_PHONE);
    }

    private String adminToken(long identityId) {
        return sessionService.issue(new SessionService.IssueSpec(identityId,
                SessionKind.PLATFORM_ADMIN, false, null, null, null, null, SessionChannel.PC, null)).token();
    }

    // ------------------------------------------------------------ 验收：bootstrap

    /** 验收①⑥：首 bootstrap 成功——SYSTEM_BOOTSTRAP 授予人、无任何 role 行（不造 role）、审计落账。 */
    @Test
    void bootstrapFirstAdminCreatesGrantOnlyAndAudits() throws SQLException {
        long grantee = bootstrapFirstAdmin();

        assertEquals(List.of("SYSTEM_BOOTSTRAP"), queryStrings(
                "SELECT grantor_kind FROM platform_admin_grant"));
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM platform_admin_grant WHERE grantee_identity_id = " + grantee
                        + " AND status = 'ACTIVE' AND grantor_identity_id IS NULL"),
                "唯一 grant：被授予人 = 配置手机号身份、ACTIVE、授予人无自然 id（表示空间分离）");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM role"),
                "bootstrap 只产生 grant 行，不产生任何 role 行（v9 单一权威源）");
        assertEquals(List.of("ADMIN_BOOTSTRAP|SYSTEM_BOOTSTRAP|PLATFORM|" + grantee), queryStrings(
                "SELECT op_code || '|' || operator_kind || '|' || scope || '|' || target_identity_id "
                        + "FROM admin_audit WHERE op_code = 'ADMIN_BOOTSTRAP'"),
                "bootstrap 审计：操作人 = system-bootstrap（无自然 id）、平台范围、目标身份 = 被授予人");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code = 'ADMIN_BOOTSTRAP' "
                        + "AND operator_identity_id IS NOT NULL"));
    }

    /** 验收②：表内任何记录（含全 REVOKED）后 bootstrap 永久拒绝。 */
    @Test
    void bootstrapRejectedPermanentlyOnceAnyGrantRowExists() throws SQLException {
        bootstrapFirstAdmin();
        assertEquals(409, status(exchange(HttpMethod.POST, "/api/admin/bootstrap", null, null)),
                "表非空再 bootstrap → 永久拒绝");
        // 消费条件是「表空」而非「无 active」：唯一 grant 置 REVOKED（零在位）后仍拒绝
        exec("UPDATE platform_admin_grant SET status = 'REVOKED', revoked_at = now()",
                "停用唯一 grant 模拟全 REVOKED 状态");
        assertEquals(409, status(exchange(HttpMethod.POST, "/api/admin/bootstrap", null, null)),
                "全 REVOKED（零在位）仍非空表 → 永久拒绝");
        assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM platform_admin_grant"));
    }

    /** 验收③：并发 bootstrap 至多一个成功（advisory lock 内表空检查 + 写入）。 */
    @Test
    void concurrentBootstrapAtMostOneSucceeds() throws Exception {
        int threads = 2;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Integer> statuses = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                try {
                    barrier.await(5, TimeUnit.SECONDS);
                    statuses.add(status(exchange(HttpMethod.POST, "/api/admin/bootstrap", null, null)));
                } catch (Throwable e) {
                    failures.add(e);
                }
            });
            t.start();
            workers.add(t);
        }
        for (Thread t : workers) {
            t.join(15_000);
        }
        assertTrue(failures.isEmpty(), "并发 bootstrap 不得抛出未处理异常: " + failures);
        assertEquals(2, statuses.size());
        assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "恰一笔成功");
        assertEquals(1, statuses.stream().filter(s -> s == 409).count(), "另一笔表非空拒绝");
        assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM platform_admin_grant"));
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '" + BOOTSTRAP_PHONE + "'"),
                "并发同号建档归一（T3 语义在 bootstrap 路径复用）");
    }

    // ------------------------------------------------------------ 验收：授予 / 停用

    /** 验收④：停用最后一名在位管理员拒绝；停用成立时同事务撤销该身份平台会话并落审计。 */
    @Test
    void revokeLastActiveAdminRejectedAndSessionsRevokedInSameTx() throws SQLException {
        long adminA = bootstrapFirstAdmin();
        String tokenA = adminToken(adminA);
        assertEquals(200, status(exchange(HttpMethod.POST, "/api/admin/grants",
                tokenA, Map.of("phone", "13900009111"))), "A 授予 B");
        long granteeB = identityIdByPhone("13900009111");
        long grantB = grantIdOf(granteeB);
        String tokenB = adminToken(granteeB);
        assertEquals(200, status(exchange(HttpMethod.GET, "/api/me", tokenB, null)),
                "B 的管理员会话此刻有效");

        assertEquals(200, status(exchange(HttpMethod.POST,
                "/api/admin/grants/" + grantB + "/revoke", tokenA, null)), "A 停用 B");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", tokenB, null)),
                "同事务撤销后 B 的平台会话立即失效");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + granteeB + " AND revoked = true"),
                "B 的会话行落撤销留痕");
        assertEquals(List.of("ADMIN_REVOKE|" + adminA + "|" + granteeB), queryStrings(
                "SELECT op_code || '|' || operator_identity_id || '|' || target_identity_id "
                        + "FROM admin_audit WHERE op_code = 'ADMIN_REVOKE'"),
                "停用审计：操作人 = A、目标身份 = B");

        // 只剩 A 一名在位 → 拒绝停用
        long grantA = grantIdOf(adminA);
        assertEquals(409, status(exchange(HttpMethod.POST,
                "/api/admin/grants/" + grantA + "/revoke", tokenA, null)),
                "停用最后一名在位管理员 → 拒绝");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM platform_admin_grant WHERE status = 'ACTIVE'"),
                "A 的 grant 保持 ACTIVE");
    }

    /** 验收⑤：仅两名 active 时并发互停 → 至多一个提交（advisory lock 内计数校验）。 */
    @Test
    void concurrentMutualRevokeAtMostOneCommits() throws Exception {
        long adminA = bootstrapFirstAdmin();
        String tokenA = adminToken(adminA);
        assertEquals(200, status(exchange(HttpMethod.POST, "/api/admin/grants",
                tokenA, Map.of("phone", "13900009111"))));
        long granteeB = identityIdByPhone("13900009111");
        long grantA = grantIdOf(adminA);
        long grantB = grantIdOf(granteeB);
        String tokenB = adminToken(granteeB);

        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Integer> statuses = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            final boolean aSide = i == 0;
            Thread t = new Thread(() -> {
                try {
                    barrier.await(5, TimeUnit.SECONDS);
                    // A 撤 B 的 grant；B 撤 A 的 grant——互停
                    String token = aSide ? tokenA : tokenB;
                    long targetGrant = aSide ? grantB : grantA;
                    statuses.add(status(exchange(HttpMethod.POST,
                            "/api/admin/grants/" + targetGrant + "/revoke", token, null)));
                } catch (Throwable e) {
                    failures.add(e);
                }
            });
            t.start();
            workers.add(t);
        }
        for (Thread t : workers) {
            t.join(15_000);
        }
        assertTrue(failures.isEmpty(), "并发互停不得抛出未处理异常: " + failures);
        assertEquals(2, statuses.size());
        assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "恰一笔提交");
        int loser = statuses.stream().filter(s -> s != 200).findFirst().orElseThrow();
        assertTrue(loser == 401 || loser == 409,
                "败笔收口形态 ∈ {401 会话已被同事务撤销, 409 在位计数不足}，实际 " + loser);
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM platform_admin_grant WHERE status = 'ACTIVE'"),
                "互停后恰剩一名在位");
        assertEquals(List.of("2"), queryStrings("SELECT count(*) FROM platform_admin_grant"),
                "无删除：一 ACTIVE 一 REVOKED 留痕");
    }

    // ------------------------------------------------------------ 验收：守卫

    /** 验收⑦：role 行不构成管理权限——守卫只认 PLATFORM_ADMIN 会话 + active grant（v9）。 */
    @Test
    void forgedAdminRoleGrantsNoAdminAccess() throws Exception {
        exec("INSERT INTO identity (phone, status) VALUES ('13900009222', 'ACTIVE')",
                "插入无 grant 的身份 X");
        long x = identityIdByPhone("13900009222");
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('T1', 'DENTAL', 'ACTIVE')",
                "插入租户");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + x + ", 1, 'OWNER', 'ACTIVE')", "X 伪造商户角色行");

        String platformToken = sessionService.issue(new SessionService.IssueSpec(x,
                SessionKind.PLATFORM, false, null, null, null, null, SessionChannel.PC, null)).token();
        assertEquals(403, status(exchange(HttpMethod.POST, "/api/admin/grants",
                platformToken, Map.of("phone", "13900009999"))),
                "OWNER role 行 + 全权平台会话 ≠ 管理员（守卫只认 grant）");
        String tenantToken = sessionService.issue(new SessionService.IssueSpec(x,
                SessionKind.TENANT, false, 1L, RoleType.OWNER, 0L, 0L, SessionChannel.MINIAPP, null)).token();
        assertEquals(403, status(exchange(HttpMethod.POST, "/api/admin/grants",
                tenantToken, Map.of("phone", "13900009999"))), "租户会话同样 403");
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/admin/grants",
                null, Map.of("phone", "13900009999"))), "无会话 → 过滤器 401");

        // 守卫 grant 动态校验（直调，绕过会话过滤器）：PLATFORM_ADMIN 形态但无 active grant → 403
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/admin/grants");
        request.setAttribute(AuthTokenFilter.ATTR_KIND, "PLATFORM_ADMIN");
        request.setAttribute(AuthTokenFilter.ATTR_IDENTITY_ID, x);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        new AdminGuard(grantService).doFilter(request, response, chain);
        assertEquals(403, response.getStatus(), "守卫动态校验：无 active grant 的 PLATFORM_ADMIN 形态拒绝");
        assertTrue(chain.getRequest() == null, "拒绝请求不得到达下游");

        // 反例：真管理员形态经守卫直调放行
        long admin = bootstrapFirstAdmin();
        MockHttpServletRequest adminRequest = new MockHttpServletRequest("POST", "/api/admin/grants");
        adminRequest.setAttribute(AuthTokenFilter.ATTR_KIND, "PLATFORM_ADMIN");
        adminRequest.setAttribute(AuthTokenFilter.ATTR_IDENTITY_ID, admin);
        MockHttpServletResponse adminResponse = new MockHttpServletResponse();
        MockFilterChain adminChain = new MockFilterChain();
        new AdminGuard(grantService).doFilter(adminRequest, adminResponse, adminChain);
        assertTrue(adminChain.getRequest() != null, "在位管理员的 PLATFORM_ADMIN 会话放行");
    }

    // ------------------------------------------------------------ 验收：审计

    /** 验收⑧：授予审计记平台范围 + 目标身份全部商户角色所在租户清单；重复授予拒绝。 */
    @Test
    void grantAuditRecordsAffectedTenants() throws SQLException {
        long adminA = bootstrapFirstAdmin();
        String tokenA = adminToken(adminA);
        // 预置身份 C：两个租户各一条角色关系（受影响租户清单素材）
        exec("INSERT INTO identity (phone, status) VALUES ('13900009333', 'ACTIVE')", "插入身份 C");
        long c = identityIdByPhone("13900009333");
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('租户一', 'DENTAL', 'ACTIVE')",
                "插入租户 1");
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('租户二', 'DENTAL', 'ACTIVE')",
                "插入租户 2");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + c + ", 1, 'OWNER', 'ACTIVE')", "C 是租户 1 老板");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + c + ", 2, 'MEMBER', 'ACTIVE')", "C 是租户 2 会员");

        assertEquals(200, status(exchange(HttpMethod.POST, "/api/admin/grants",
                tokenA, Map.of("phone", "13900009333"))), "A 授予 C");
        assertEquals(List.of("PLATFORM|ADMIN_GRANT|" + adminA + "|" + c + "|{1,2}"), queryStrings(
                "SELECT scope || '|' || op_code || '|' || operator_identity_id || '|' "
                        + "|| target_identity_id || '|' || affected_tenant_ids::text "
                        + "FROM admin_audit WHERE op_code = 'ADMIN_GRANT'"),
                "授予审计：平台范围 + 受影响租户清单 = C 的全部角色所在租户");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13900009333'"),
                "授予复用既有身份（locateOrCreate 定位路径）");
        assertEquals(List.of(String.valueOf(c)), queryStrings(
                "SELECT grantee_identity_id FROM platform_admin_grant WHERE grantor_kind = 'NATURAL_IDENTITY'"));

        // 重复授予同一身份 → 409（uk_grant_grantee_active 冲突翻译，不泄露异常）
        assertEquals(409, status(exchange(HttpMethod.POST, "/api/admin/grants",
                tokenA, Map.of("phone", "13900009333"))), "重复授予在位管理员 → 拒绝");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM platform_admin_grant WHERE grantee_identity_id = " + c));
    }

    // ---------------------------------------------------- 复审修复：P1 / P2 回归

    /**
     * 复审 P1：操作人在位重校验在授权域锁内闭合——AdminGuard 事务外校验的 TOCTOU
     * 窗口不残留。模拟交错：B 的请求已过 Guard 后暂停，A 停用 B 并提交（A/C 仍在位，
     * 计数检查本可通过），B 的在途授予 / 停用必须被拒。服务层直调即确定性覆盖。
     */
    @Test
    void revokedOperatorRejectedInsideGrantDomainLock() throws SQLException {
        long adminA = bootstrapFirstAdmin();
        String tokenA = adminToken(adminA);
        assertEquals(200, status(exchange(HttpMethod.POST, "/api/admin/grants",
                tokenA, Map.of("phone", "13900009111"))), "A 授予 B");
        assertEquals(200, status(exchange(HttpMethod.POST, "/api/admin/grants",
                tokenA, Map.of("phone", "13900009122"))), "A 授予 C");
        long b = identityIdByPhone("13900009111");

        // B 的 grant 已失效（等价于 A 停用 B 并提交后 B 的在途请求恢复）
        exec("UPDATE platform_admin_grant SET status = 'REVOKED', revoked_at = now() "
                + "WHERE grantee_identity_id = " + b, "模拟 B 在 Guard 放行后已被停用并提交");

        AdminGrantException onGrant = assertThrows(AdminGrantException.class,
                () -> grantService.grant("13900009999", b), "B 在途授予 D → 锁内操作人重校验拒绝");
        assertEquals("操作人管理授权已失效", onGrant.getMessage());
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13900009999'"),
                "操作人校验先于被授予身份建档——无半途副作用");

        AdminGrantException onRevoke = assertThrows(AdminGrantException.class,
                () -> grantService.revoke(grantIdOf(adminA), b), "B 在途停用 A → 同一重校验拒绝");
        assertEquals("操作人管理授权已失效", onRevoke.getMessage());
        assertEquals(List.of("2"), queryStrings(
                "SELECT count(*) FROM platform_admin_grant WHERE status = 'ACTIVE'"),
                "A/C 保持在位，无停用副作用");
    }

    /** 复审 P2：空 / 畸形请求体与非数字 {id} 是客户端输入错误——统一 400，不落 500。 */
    @Test
    void invalidClientInputTranslatedTo400Not500() throws SQLException {
        long admin = bootstrapFirstAdmin();
        String token = adminToken(admin);

        assertEquals(400, status(exchange(HttpMethod.POST, "/api/admin/grants", token, null)),
                "空请求体 → 400（HttpMessageNotReadableException 在进方法前抛出）");
        assertEquals(400, status(exchange(HttpMethod.POST, "/api/admin/grants/abc/revoke",
                token, null)), "非数字 {id} → 400（MethodArgumentTypeMismatchException）");

        // 畸形 JSON：显式 Content-Type application/json + 非法负载
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setBearerAuth(token);
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
        assertEquals(400, status(rest.exchange("/api/admin/grants", HttpMethod.POST,
                new HttpEntity<>("not-json", jsonHeaders),
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "畸形 JSON 请求体 → 400，不被兜底翻成 500");
    }
}
