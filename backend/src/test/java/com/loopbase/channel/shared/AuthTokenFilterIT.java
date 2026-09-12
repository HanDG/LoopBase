package com.loopbase.channel.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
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
 * 请求四分类过滤器 + 会话端点 IT（计划 T2）：真实 HTTP 栈（RANDOM_PORT）覆盖
 * 白名单精确性（method+path，无通配）、四类会话校验、restricted 403、
 * TENANT 双版本匹配、renew 失效不可续、MERGED 即时失效。
 *
 * <p>断言语义：miniapp 两端点与 bootstrap、login/pc、登录确认六端点本体已随 T4–T6
 * 落地——放行语义 = 非 401（到达 handler 后按各自请求体校验 400/200）；过滤器
 * 拒绝语义不变（401/403）。登录确认流的业务行为由 LoginConfirmationIT（T6）承载。
 *
 * <p>跨包继承 {@link AbstractPostgresIT}（kernel.identity）复用 loopbase_test 门控与
 * 每用例清库；组合根经 {@code classes} 显式指定——过滤器所在 channel.shared 包
 * 向上搜不到 platform 包的 {@code @SpringBootApplication}。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // 数据源与 AbstractPostgresIT 同库（loopbase_test:55432）——注解值只能用常量字面量，
        // 跨包 protected 常量与类体字段均不在类声明注解的作用域内
        properties = {
                "spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase",
                "spring.datasource.password=loopbase"})
class AuthTokenFilterIT extends AbstractPostgresIT {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private SessionService sessionService;

    // ---------------------------------------------------------------- helpers

    private ResponseEntity<Map<String, Object>> exchange(HttpMethod method, String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(path, method, new HttpEntity<>(headers),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private static int status(ResponseEntity<?> response) {
        return response.getStatusCode().value();
    }

    private long insertActiveIdentity(String phone) throws SQLException {
        exec("INSERT INTO identity (phone, status) VALUES ('" + phone + "', 'ACTIVE')",
                "插入 ACTIVE 身份 " + phone);
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private String issuePlatform(long identityId, boolean restricted) {
        return sessionService.issue(new SessionService.IssueSpec(
                identityId, SessionKind.PLATFORM, restricted, null, null, null, null,
                SessionChannel.MINIAPP, null)).token();
    }

    /** 独立身份 + 租户 + OWNER 角色（各 fixture 自带隔离的租户上下文，互不污染版本断言）。 */
    private record TenantSession(String token, long identityId, long tenantId) {
    }

    private TenantSession freshTenantSession(String suffix) throws SQLException {
        long identityId = insertActiveIdentity("1380000" + suffix);
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('t-" + suffix + "', 'DENTAL', 'ACTIVE')",
                "插入租户 t-" + suffix);
        long tenantId = Long.parseLong(queryStrings(
                "SELECT id FROM tenant WHERE name = 't-" + suffix + "'").get(0));
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + identityId + ", " + tenantId + ", 'OWNER', 'ACTIVE')", "插入 OWNER 角色");
        String token = sessionService.issue(new SessionService.IssueSpec(
                identityId, SessionKind.TENANT, false, tenantId, RoleType.OWNER, 0L, 0L,
                SessionChannel.MINIAPP, null)).token();
        return new TenantSession(token, identityId, tenantId);
    }

    /** 独立身份 + SYSTEM_BOOTSTRAP active 授权 + PLATFORM_ADMIN 会话。 */
    private String freshAdminSession(String suffix) throws SQLException {
        long identityId = insertActiveIdentity("1390000" + suffix);
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) VALUES ("
                + identityId + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')", "插入 active 管理员授权");
        return sessionService.issue(new SessionService.IssueSpec(
                identityId, SessionKind.PLATFORM_ADMIN, false, null, null, null, null,
                SessionChannel.PC, null)).token();
    }

    private long sessionIdOf(long identityId, String kind) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM session WHERE identity_id = " + identityId
                        + " AND kind = '" + kind + "'").get(0));
    }

    private String expiresAtOf(long sessionId) throws SQLException {
        return queryStrings("SELECT to_char(expires_at, 'YYYYMMDDHH24MISSUS') FROM session WHERE id = "
                + sessionId).get(0);
    }

    // ------------------------------------------------------------------ tests

    /** 白名单五端点放行（放行后到达 handler / 无 handler 的仍 404）；method 变体与其余路径无 token 一律 401。 */
    @Test
    void whitelistExactMatchAndMethodVariants() {
        // miniapp 两端点本体已随 T5 落地：放行后到达 handler（空请求体 → 400，GlobalExceptionHandler）；
        // 白名单语义证明 = 非 401（过滤器放行）——与 bootstrap 行同款断言
        assertNotEquals(401, status(exchange(HttpMethod.POST, "/api/auth/miniapp/session", null)));
        assertNotEquals(401, status(exchange(HttpMethod.POST, "/api/auth/miniapp/bind", null)));
        // login/pc 本体已随 T6 落地：放行后到达 handler（空请求体 → 400）；白名单语义证明 = 非 401
        assertNotEquals(401, status(exchange(HttpMethod.POST, "/api/auth/login/pc", null)));
        // bootstrap 端点本体已随 T4 落地：放行后到达 handler（本上下文未配置 bootstrap 手机号 → 409，
        // 亦证明 AdminGuard 对 bootstrap 的例外放行）；白名单语义证明 = 非 401（过滤器放行）
        assertNotEquals(401, status(exchange(HttpMethod.POST, "/api/admin/bootstrap", null)));
        assertEquals(404, status(exchange(HttpMethod.GET, "/", null)));

        // 静态资源匿名可载（M1 修复 Astra P1）：login.html 引用的共享封装（api.js）、
        // 换发成功后跳转的落地页（tenants.html/tenants.js）与既有资源——真实 HTTP 栈
        // 过过滤器后由静态资源处理器解析（响应体 = HTML/JS 文本，String 读取）
        for (String asset : List.of("/login.html", "/api.js", "/tenants.html", "/tenants.js",
                "/app.js", "/style.css")) {
            ResponseEntity<String> assetRes = rest.getForEntity(asset, String.class);
            assertEquals(200, assetRes.getStatusCode().value(), "静态资源匿名可载: " + asset);
            assertTrue(assetRes.getBody() != null && !assetRes.getBody().isBlank(),
                    "真实文件内容（非空壳）: " + asset);
        }

        // 未列资源仍受保护（过滤器先拒，非 404）；method 变体非白名单形态（精确到 method+path）
        assertEquals(401, status(exchange(HttpMethod.GET, "/unlisted.js", null)),
                "未列静态资源 → 401");
        assertEquals(401, status(exchange(HttpMethod.POST, "/api.js", null)),
                "POST 静态资源非白名单形态 → 401");

        // method 变体不在白名单（白名单精确到 method+path，无通配）
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/auth/login/pc", null)),
                "GET login/pc 必须 401（白名单仅 POST）");
        assertEquals(401, status(exchange(HttpMethod.DELETE, "/api/auth/miniapp/session", null)));
        assertEquals(401, status(exchange(HttpMethod.PUT, "/", null)));

        // 白名单外无 token 401，且错误体为 ApiError 契约
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", null)));
        assertEquals("unauthorized", exchange(HttpMethod.GET, "/api/me", null).getBody().get("error"));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/renew", null)));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/logout", null)));
    }

    /** 四类会话：PLATFORM / PLATFORM_ADMIN / TENANT 全权 me 200；PLATFORM+restricted me 403、确认端点放行。 */
    @Test
    void fourSessionKindsValidateAndMe() throws SQLException {
        long memberId = insertActiveIdentity("13800000001");
        TenantSession tenant = freshTenantSession("002");
        String admin = freshAdminSession("003");

        ResponseEntity<Map<String, Object>> me = exchange(HttpMethod.GET, "/api/me", issuePlatform(memberId, false));
        assertEquals(200, status(me));
        assertEquals("PLATFORM", me.getBody().get("kind"));
        assertEquals(Boolean.FALSE, me.getBody().get("restricted"));
        assertEquals("0001", me.getBody().get("phoneTail"));

        me = exchange(HttpMethod.GET, "/api/me", admin);
        assertEquals(200, status(me));
        assertEquals("PLATFORM_ADMIN", me.getBody().get("kind"));

        me = exchange(HttpMethod.GET, "/api/me", tenant.token());
        assertEquals(200, status(me));
        assertEquals("TENANT", me.getBody().get("kind"));
        assertEquals(tenant.tenantId(), ((Number) me.getBody().get("tenantId")).longValue());
        assertEquals("OWNER", me.getBody().get("roleType"));

        // 第四类 = PLATFORM + restricted（管理员 PC 登录发起）：me 403，登录确认 status 放行
        // （T6 handler 落地：缺 attemptId 参数 → 400，仍证明过滤器放行）
        assertEquals(403, status(exchange(HttpMethod.GET, "/api/me", issuePlatform(memberId, true))));
        assertEquals(400, status(exchange(
                HttpMethod.GET, "/api/auth/login-confirmation/status", issuePlatform(memberId, true))));
    }

    /** restricted 会话仅放行 status/cancel/complete；pending/confirm/reject 仅限小程序全权会话（D19：受限与其他形态均 403）。 */
    @Test
    void restrictedSessionOnlyConfirmationEndpoints() throws SQLException {
        long identityId = insertActiveIdentity("13800000001");
        String restricted = issuePlatform(identityId, true);
        String full = issuePlatform(identityId, false);

        // 受限会话：三端点放行（T6 handler 落地：缺参数/空体 → 400）；其余一切 403
        assertEquals(400, status(exchange(HttpMethod.GET, "/api/auth/login-confirmation/status", restricted)));
        assertEquals(400, status(exchange(HttpMethod.POST, "/api/auth/login-confirmation/cancel", restricted)));
        assertEquals(400, status(exchange(HttpMethod.POST, "/api/auth/login-confirmation/complete", restricted)));
        assertEquals(403, status(exchange(HttpMethod.GET, "/api/me", restricted)));
        assertEquals(403, status(exchange(HttpMethod.POST, "/api/session/renew", restricted)));
        assertEquals(403, status(exchange(HttpMethod.GET, "/api/auth/login-confirmation/pending", restricted)),
                "pending/confirm/reject 属小程序全权会话（D19），受限会话 403");

        // 全权会话：受限专属三端点 403；pending 放行（T6 handler：无待确认 → 200 attemptId 空）
        assertEquals(403, status(exchange(HttpMethod.GET, "/api/auth/login-confirmation/status", full)));
        assertEquals(403, status(exchange(HttpMethod.POST, "/api/auth/login-confirmation/cancel", full)));
        assertEquals(403, status(exchange(HttpMethod.POST, "/api/auth/login-confirmation/complete", full)));
        assertEquals(200, status(exchange(HttpMethod.GET, "/api/auth/login-confirmation/pending", full)));

        // PC 端全权会话（PLATFORM_ADMIN + PC）：非小程序形态，pending/confirm/reject 一律 403（D19「其他形态拒绝」）
        String pcAdmin = freshAdminSession("009");
        assertEquals(200, status(exchange(HttpMethod.GET, "/api/me", pcAdmin)), "PC 管理员会话本身有效");
        assertEquals(403, status(exchange(HttpMethod.GET, "/api/auth/login-confirmation/pending", pcAdmin)));
        assertEquals(403, status(exchange(HttpMethod.POST, "/api/auth/login-confirmation/confirm", pcAdmin)));
        assertEquals(403, status(exchange(HttpMethod.POST, "/api/auth/login-confirmation/reject", pcAdmin)));

        // 小程序全权 TENANT 会话（select-tenant 换发形态）同为小程序全权：pending 放行（200）
        assertEquals(200, status(exchange(HttpMethod.GET, "/api/auth/login-confirmation/pending",
                freshTenantSession("010").token())));
    }

    /** 同三元组 DISABLED 历史行 + 新 ACTIVE 行并存（部分唯一索引允许）：按 ACTIVE 行判定，不 500。 */
    @Test
    void roleHistoryRowsDoNotBreakTenantValidation() throws SQLException {
        TenantSession session = freshTenantSession("001");
        // 撤权（DISABLED 留痕，version=1）后重新授权（新 ACTIVE 行 version=2）：历史行与新行并存
        exec("UPDATE role SET status = 'DISABLED', version = 1, disabled_at = now() "
                + "WHERE identity_id = " + session.identityId(), "角色撤权留痕");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status, version) VALUES ("
                + session.identityId() + ", " + session.tenantId() + ", 'OWNER', 'ACTIVE', 2)",
                "重新授权新 ACTIVE 行");

        // 旧会话（携带 version=0）401：与新 ACTIVE 行版本不符——而非 TooManyResultsException 500
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", session.token())));

        // 新签发会话（携带新 ACTIVE 行 version=2）200：只按 ACTIVE 行判定
        String reissued = sessionService.issue(new SessionService.IssueSpec(
                session.identityId(), SessionKind.TENANT, false, session.tenantId(),
                RoleType.OWNER, 2L, 0L, SessionChannel.MINIAPP, null)).token();
        ResponseEntity<Map<String, Object>> me = exchange(HttpMethod.GET, "/api/me", reissued);
        assertEquals(200, status(me));
        assertEquals("TENANT", me.getBody().get("kind"));
    }

    /**
     * renew：有效会话延展（DB 侧实证）；撤销/角色版本/租户停用/过期/授权撤销/身份合并后
     * HTTP 401（过滤器拦截）且直调 CAS 亦不可续（null + DB expires_at 不变）。
     *
     * <p>失效后直接调 {@code sessionService.renew(sessionId)} 绕过过滤器——HTTP 401 路径
     * 到不了 CAS（过滤器先拒），CAS 谓词的每个分支（撤销/过期/身份/角色版本/租户/grant）
     * 由直调断言独立钉死：删除 casExtend 对应谓词则 null 断言失败。
     */
    @Test
    void renewExtendsValidAndRejectsInvalid() throws SQLException {
        // (a) 有效 TENANT 会话：renew 200 且 DB expires_at 实际被滑动延展
        TenantSession valid = freshTenantSession("001");
        long sessionId = sessionIdOf(valid.identityId(), "TENANT");
        String before = expiresAtOf(sessionId);
        ResponseEntity<Map<String, Object>> renewed = exchange(HttpMethod.POST, "/api/session/renew", valid.token());
        assertEquals(200, status(renewed));
        assertTrue(renewed.getBody().containsKey("expiresAt"));
        String after = expiresAtOf(sessionId);
        assertTrue(after.compareTo(before) > 0, "renew 后 DB expires_at 应延展: " + before + " -> " + after);

        // (b) 已撤销：HTTP 401；直调 CAS null 且不延展
        TenantSession revoked = freshTenantSession("002");
        long revokedId = sessionIdOf(revoked.identityId(), "TENANT");
        String revokedExpiresAt = expiresAtOf(revokedId);
        exec("UPDATE session SET revoked = true, revoked_at = now() WHERE id = " + revokedId, "撤销会话");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", revoked.token())));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/renew", revoked.token())));
        assertNull(sessionService.renew(revokedId), "已撤销会话直调 CAS 须拒");
        assertEquals(revokedExpiresAt, expiresAtOf(revokedId), "已撤销会话不得被 CAS 延展");

        // (c) 角色版本不符（撤权递增 version）：HTTP 401；直调 CAS null 且不延展
        TenantSession roleBumped = freshTenantSession("003");
        long bumpedId = sessionIdOf(roleBumped.identityId(), "TENANT");
        String bumpedExpiresAt = expiresAtOf(bumpedId);
        exec("UPDATE role SET version = version + 1 WHERE identity_id = " + roleBumped.identityId(),
                "角色版本递增");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", roleBumped.token())));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/renew", roleBumped.token())));
        assertNull(sessionService.renew(bumpedId), "版本不符会话直调 CAS 须拒");
        assertEquals(bumpedExpiresAt, expiresAtOf(bumpedId), "版本不符会话不得被 CAS 延展");

        // (d) 租户停用（status + version 同变）：HTTP 401；直调 CAS null 且不延展
        TenantSession tenantDisabled = freshTenantSession("004");
        long disabledId = sessionIdOf(tenantDisabled.identityId(), "TENANT");
        String disabledExpiresAt = expiresAtOf(disabledId);
        exec("UPDATE tenant SET status = 'DISABLED', version = version + 1, disabled_at = now() "
                + "WHERE id = " + tenantDisabled.tenantId(), "停用租户");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", tenantDisabled.token())));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/renew", tenantDisabled.token())));
        assertNull(sessionService.renew(disabledId), "租户停用会话直调 CAS 须拒");
        assertEquals(disabledExpiresAt, expiresAtOf(disabledId), "租户停用会话不得被 CAS 延展");

        // (e) 已过期：HTTP 401；直调 CAS null
        TenantSession expired = freshTenantSession("005");
        long expiredId = sessionIdOf(expired.identityId(), "TENANT");
        exec("UPDATE session SET expires_at = now() - interval '1 hour' WHERE identity_id = "
                + expired.identityId(), "会话过期");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", expired.token())));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/renew", expired.token())));
        assertNull(sessionService.renew(expiredId), "已过期会话直调 CAS 须拒");

        // (f) PLATFORM_ADMIN 授权撤销（无 active grant）：HTTP 401；直调 CAS null 且不延展
        String admin = freshAdminSession("006");
        assertEquals(200, status(exchange(HttpMethod.GET, "/api/me", admin)), "撤销前应有效");
        long adminSessionId = Long.parseLong(queryStrings(
                "SELECT id FROM session WHERE kind = 'PLATFORM_ADMIN'").get(0));
        String adminExpiresAt = expiresAtOf(adminSessionId);
        exec("UPDATE platform_admin_grant SET status = 'REVOKED', revoked_at = now()", "撤销管理员授权");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", admin)));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/renew", admin)));
        assertNull(sessionService.renew(adminSessionId), "授权撤销后直调 CAS 须拒");
        assertEquals(adminExpiresAt, expiresAtOf(adminSessionId), "授权撤销后不得被 CAS 延展");
    }

    /** 身份合并为 MERGED：其全部存量会话立即 401（me / renew / 非确认端点），且 renew 不可延展。 */
    @Test
    void mergedIdentityInvalidatesAllSessionsImmediately() throws SQLException {
        long identityId = insertActiveIdentity("13800000001");
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('t-merged', 'DENTAL', 'ACTIVE')",
                "插入租户");
        long tenantId = Long.parseLong(queryStrings("SELECT id FROM tenant WHERE name = 't-merged'").get(0));
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + identityId + ", " + tenantId + ", 'OWNER', 'ACTIVE')", "插入 OWNER 角色");
        String platform = issuePlatform(identityId, false);
        String tenant = sessionService.issue(new SessionService.IssueSpec(
                identityId, SessionKind.TENANT, false, tenantId, RoleType.OWNER, 0L, 0L,
                SessionChannel.MINIAPP, null)).token();
        long tenantSessionId = sessionIdOf(identityId, "TENANT");
        String tenantExpiresAt = expiresAtOf(tenantSessionId);
        assertEquals(200, status(exchange(HttpMethod.GET, "/api/me", platform)), "合并前应有效");

        exec("UPDATE identity SET status = 'MERGED' WHERE id = " + identityId, "身份合并");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", platform)));
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", tenant)));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/renew", tenant)));
        assertNull(sessionService.renew(tenantSessionId), "MERGED 身份会话直调 CAS 须拒");
        assertEquals(tenantExpiresAt, expiresAtOf(tenantSessionId),
                "MERGED 身份的会话不得被 CAS 延展（外部有效性并入谓词）");
    }

    /** logout：撤销本会话并留痕（revoked + revoked_at）；随后 me / renew 401。 */
    @Test
    void logoutRevokesCurrentSession() throws SQLException {
        long identityId = insertActiveIdentity("13800000001");
        String token = issuePlatform(identityId, false);
        assertEquals(200, status(exchange(HttpMethod.GET, "/api/me", token)), "登出前应有效");

        ResponseEntity<Map<String, Object>> out = exchange(HttpMethod.POST, "/api/session/logout", token);
        assertEquals(200, status(out));
        assertEquals(Boolean.TRUE, out.getBody().get("ok"));
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + identityId
                        + " AND revoked AND revoked_at IS NOT NULL"), "DB 侧撤销留痕");

        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", token)));
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/session/renew", token)));
    }
}
