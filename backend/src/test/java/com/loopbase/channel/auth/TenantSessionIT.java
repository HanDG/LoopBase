package com.loopbase.channel.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.SessionRotationException;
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
 * 商户列表与商户切换回路 IT（计划 T9 验收，D2/D18 + §10 平台级会话边界/多租户隔离/商户切换断言组）：
 * 我的商户仅 active 商户角色 OWNER/FRONTDESK × active 租户（停用角色/停用租户/
 * MEMBER 不可见——Sol P1）、平台会话边界
 * （TENANT 会话/受限范围外端点 403、业务端点仅我的商户列表）、select-tenant 换发
 * （撤旧签新同事务、旧 token 401、TENANT 唯一入口、无角色/仅 MEMBER/停用租户/未知租户拒绝且零副作用）、
 * back-to-platform 按 grant 动态判定换发目标（v3.1）、管理员兼商户角色全程 grant 不失效、
 * A→返回平台→B 切换回路（旧会话逐一撤销、轮换全落撤销记录、凭证零触碰）、
 * 邀请与员工读取端点 OWNER 租户会话（前台 403 / 平台会话 403 / 重复唯一索引 400 / 跨租户参数 403）。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true 时执行（见 AbstractPostgresIT javadoc）。
 * 平台级会话/租户会话经 SessionService.issue 直签（测试模拟，§2 D2 三类真实签发点
 * 为 T5/T6/T9 端点——本类只测端点换发面）；grant 行直插（单一权威源断言已由 T4
 * AdminGrantIT 覆盖，这里构造素材即可）。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase",
                "spring.datasource.password=loopbase"})
class TenantSessionIT extends AbstractPostgresIT {

    private static final String OWNER_PHONE = "13700001001";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private SessionService sessionService;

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

    private static int status(ResponseEntity<?> response) {
        return response.getStatusCode().value();
    }

    private long insertIdentity(String phone) throws SQLException {
        exec("INSERT INTO identity(phone, status) VALUES ('" + phone + "', 'ACTIVE')");
        return identityIdByPhone(phone);
    }

    private long identityIdByPhone(String phone) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private long insertTenant(String name) throws SQLException {
        exec("INSERT INTO tenant(name, business_type, status) "
                + "VALUES ('" + name + "', 'CLINIC', 'ACTIVE')");
        return Long.parseLong(queryStrings(
                "SELECT id FROM tenant WHERE name = '" + name + "'").get(0));
    }

    /** 商户角色直插（管理员直接物化语义预演，D17——老板角色永不经邀请）。 */
    private void insertRole(long identityId, long tenantId, RoleType roleType) throws SQLException {
        exec("INSERT INTO role(identity_id, tenant_id, role_type, status) VALUES ("
                + identityId + ", " + tenantId + ", '" + roleType.name() + "', 'ACTIVE')");
    }

    private void disableRole(long identityId, long tenantId) throws SQLException {
        exec("UPDATE role SET status = 'DISABLED', disabled_at = now(), version = version + 1 "
                + "WHERE identity_id = " + identityId + " AND tenant_id = " + tenantId);
    }

    private void disableTenant(long tenantId) throws SQLException {
        exec("UPDATE tenant SET status = 'DISABLED', disabled_at = now(), version = version + 1 "
                + "WHERE id = " + tenantId);
    }

    /** grant 行直插（授权域写路径已由 T4 覆盖——这里只构造管理员素材）。 */
    private void insertActiveGrant(long identityId) throws SQLException {
        exec("INSERT INTO platform_admin_grant(grantee_identity_id, grantor_kind, status) "
                + "VALUES (" + identityId + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')");
    }

    /** 平台级会话直签（MINIAPP 通道同真实绑定产物——openid 冻结、切换继承）。 */
    private String issuePlatformToken(long identityId) {
        return sessionService.issue(new SessionService.IssueSpec(identityId, SessionKind.PLATFORM,
                false, null, null, null, null, SessionChannel.MINIAPP, "dev:openid:o-" + identityId))
                .token();
    }

    private String issueAdminToken(long identityId) {
        return sessionService.issue(new SessionService.IssueSpec(identityId,
                SessionKind.PLATFORM_ADMIN, false, null, null, null, null,
                SessionChannel.MINIAPP, "dev:openid:o-" + identityId)).token();
    }

    /** TENANT 会话直签（角色/租户版本冻结为直插行默认 0——与换发端点产物同口径）。 */
    private String issueTenantToken(long identityId, long tenantId, RoleType roleType) {
        return sessionService.issue(new SessionService.IssueSpec(identityId, SessionKind.TENANT,
                false, tenantId, roleType, 0L, 0L, SessionChannel.MINIAPP,
                "dev:openid:o-" + identityId)).token();
    }

    /** 平台会话直签携带会话 id（过期轮换直调用——HTTP 助手只见 token，直调需 sessionId）。 */
    private SessionService.IssuedSession issuePlatformSession(long identityId) {
        return sessionService.issue(new SessionService.IssueSpec(identityId, SessionKind.PLATFORM,
                false, null, null, null, null, SessionChannel.MINIAPP, "dev:openid:o-" + identityId));
    }

    /** 租户会话直签携带会话 id（同 issueTenantToken 口径，不丢 sessionId）。 */
    private SessionService.IssuedSession issueTenantSession(long identityId, long tenantId,
            RoleType roleType) {
        return sessionService.issue(new SessionService.IssueSpec(identityId, SessionKind.TENANT,
                false, tenantId, roleType, 0L, 0L, SessionChannel.MINIAPP,
                "dev:openid:o-" + identityId));
    }

    /** 会话行过期（构造「过滤器校验时刻有效、轮换执行时刻已过期」的源会话形态）。 */
    private void expireSession(long sessionId) throws SQLException {
        exec("UPDATE session SET expires_at = clock_timestamp() - interval '1 hour' WHERE id = "
                + sessionId);
    }

    private int countRows(String sql) throws SQLException {
        return Integer.parseInt(queryStrings(sql).get(0));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> me(String token) {
        return exchange(HttpMethod.GET, "/api/me", token, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                }).getBody();
    }

    private List<Map<String, Object>> myTenants(String token) {
        return exchange(HttpMethod.GET, "/api/me/tenants", token, null,
                new ParameterizedTypeReference<List<Map<String, Object>>>() {
                }).getBody();
    }

    private ResponseEntity<Map<String, Object>> staff(String token) {
        return exchange(HttpMethod.GET, "/api/tenant/staff", token, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private static Map<String, Object> mapOfBody(ResponseEntity<Map<String, Object>> response) {
        Map<String, Object> body = response.getBody();
        assertNotNull(body, "响应体存在");
        return body;
    }

    // ---------------------------------------------------------------- 我的商户

    /** 我的商户 = 仅 active 角色 × active 租户：停用角色、停用租户全部不可见（数据面仍在）。 */
    @Test
    void myTenantsListsOnlyActiveRolesOnActiveTenants() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantA = insertTenant("A院");
        long tenantB = insertTenant("B院");
        long tenantC = insertTenant("C院");
        insertRole(identityId, tenantA, RoleType.OWNER);
        insertRole(identityId, tenantB, RoleType.FRONTDESK);
        disableRole(identityId, tenantB);
        insertRole(identityId, tenantC, RoleType.OWNER);
        disableTenant(tenantC);
        assertEquals(3, countRows("SELECT count(*) FROM role WHERE identity_id = " + identityId),
                "数据面确含停用角色与停用租户角色——可见过滤不是数据缺失");

        String token = issuePlatformToken(identityId);
        List<Map<String, Object>> merchants = myTenants(token);
        assertEquals(1, merchants.size(), "仅 A院（active 角色 × active 租户）可见");
        assertEquals(tenantA, ((Number) merchants.get(0).get("tenantId")).longValue());
        assertEquals("A院", merchants.get(0).get("name"));
        assertEquals("OWNER", merchants.get(0).get("roleType"));
    }

    /**
     * MEMBER 不入我的商户（Sol P1 修复回归；§2 规则 3：授权按入口对应的关系校验——
     * 商户小程序端只认商户角色 OWNER/FRONTDESK，会员关系仅 H5 会员端有效，c 阶段）。
     * 数据面确含 MEMBER 行，列表只出商户角色行。
     */
    @Test
    void myTenantsExcludesMemberRoles() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantA = insertTenant("A院");
        long tenantB = insertTenant("B院");
        insertRole(identityId, tenantA, RoleType.OWNER);
        insertRole(identityId, tenantB, RoleType.MEMBER);
        assertEquals(2, countRows("SELECT count(*) FROM role WHERE identity_id = " + identityId),
                "数据面确含 MEMBER 行——可见过滤不是数据缺失");

        List<Map<String, Object>> merchants = myTenants(issuePlatformToken(identityId));
        assertEquals(1, merchants.size(), "MEMBER 租户不出现在我的商户");
        assertEquals(tenantA, ((Number) merchants.get(0).get("tenantId")).longValue());
        assertEquals("OWNER", merchants.get(0).get("roleType"));
    }

    /** 平台级会话边界：只有我的商户列表开放给 PLATFORM 会话（§10 平台级会话边界）。 */
    @Test
    void platformSessionBoundaryOnlyMyTenants() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        String token = issuePlatformToken(identityId);

        assertEquals(200, status(exchange(HttpMethod.GET, "/api/me/tenants", token, null,
                new ParameterizedTypeReference<List<Map<String, Object>>>() {
                })));
        ResponseEntity<Map<String, Object>> invite = exchange(HttpMethod.POST,
                "/api/tenant/staff/invite", token, Map.of("phone", "13800009901"),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(403, status(invite), "平台会话访问租户业务端点 → 403");
        assertEquals("forbidden", invite.getBody().get("error"));
        assertEquals(403, status(staff(token)), "平台会话不可读取租户员工");
        ResponseEntity<Map<String, Object>> back = exchange(HttpMethod.POST,
                "/api/session/back-to-platform", token, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(403, status(back), "平台会话不可 back-to-platform（仅 TENANT）");
        assertEquals(0, countRows("SELECT count(*) FROM invitation"), "拒绝路径零副作用");
    }

    /** TENANT 会话访问 my-tenants → 403（端点专属平台会话）；无会话 → 401。 */
    @Test
    void myTenantsRequiresPlatformSession() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantId = insertTenant("A院");
        insertRole(identityId, tenantId, RoleType.OWNER);
        String tenantToken = issueTenantToken(identityId, tenantId, RoleType.OWNER);

        ResponseEntity<Map<String, Object>> response = exchange(HttpMethod.GET,
                "/api/me/tenants", tenantToken, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(403, status(response));
        assertEquals("forbidden", response.getBody().get("error"));
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me/tenants", null, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "白名单外无会话 401");
    }

    // ---------------------------------------------------------------- select-tenant

    /** select-tenant 正例：撤旧平台会话 + 签 TENANT 同事务；旧 token 即时 401；撤销记录落账。 */
    @Test
    void selectTenantSwapsPlatformSessionForTenantSessionSingleRotation() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantId = insertTenant("A院");
        insertRole(identityId, tenantId, RoleType.OWNER);
        String platformToken = issuePlatformToken(identityId);

        ResponseEntity<Map<String, Object>> response = exchange(HttpMethod.POST,
                "/api/session/select-tenant", platformToken, Map.of("tenantId", tenantId),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(200, status(response));
        Map<String, Object> body = mapOfBody(response);
        assertEquals("TENANT", body.get("kind"));
        assertEquals(tenantId, ((Number) body.get("tenantId")).longValue());
        String tenantToken = (String) body.get("token");
        assertNotNull(tenantToken, "换发返回新 token");

        Map<String, Object> me = me(tenantToken);
        assertEquals("TENANT", me.get("kind"));
        assertEquals(tenantId, ((Number) me.get("tenantId")).longValue());
        assertEquals("A院", me.get("tenantName"));
        assertEquals("OWNER", me.get("roleType"));
        assertEquals(Boolean.FALSE, me.get("canConfirmLogin"));
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", platformToken, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "旧平台会话已被撤销 → 旧 token 401");

        assertEquals(2, countRows("SELECT count(*) FROM session"));
        assertEquals(1, countRows("SELECT count(*) FROM session WHERE revoked AND revoked_at IS NOT NULL"),
                "轮换落撤销记录：旧会话 revoked = true + revokedAt");
        assertEquals(0, countRows("SELECT count(*) FROM wechat_credential"),
                "切换全程不触碰凭证（不重新绑定）");
    }

    /** select-tenant 拒绝面：无角色 / 停用租户 / 未知租户 / TENANT 来源会话 / 缺 tenantId——全部零副作用。 */
    @Test
    void selectTenantRejectionsHaveZeroSideEffects() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantA = insertTenant("A院");
        insertRole(identityId, tenantA, RoleType.OWNER);
        long tenantB = insertTenant("B院"); // 有租户无角色
        String platformToken = issuePlatformToken(identityId);
        String tenantToken = issueTenantToken(identityId, tenantA, RoleType.OWNER);

        // 无活跃角色
        assertEquals(403, status(postSelectTenant(platformToken, tenantB)));
        // TENANT 会话不得再 select-tenant（TENANT 唯一入口，也只能出不能横向换发）——
        // 必须先于停用目标租户：停用后该 TENANT 会话在过滤器即 401，测不到端点语义
        assertEquals(403, status(postSelectTenant(tenantToken, tenantA)));
        // 目标租户已停用（角色仍在 active——判据落在租户状态）
        disableTenant(tenantA);
        assertEquals(403, status(postSelectTenant(platformToken, tenantA)));
        // 未知租户
        assertEquals(403, status(postSelectTenant(platformToken, 999999L)));
        // 缺 tenantId
        ResponseEntity<Map<String, Object>> missing = exchange(HttpMethod.POST,
                "/api/session/select-tenant", platformToken, Map.of(),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(400, status(missing));

        assertEquals(2, countRows("SELECT count(*) FROM session"),
                "全部拒绝：无新会话、无撤销（零副作用）");
        assertEquals(0, countRows("SELECT count(*) FROM session WHERE revoked"));
        assertEquals(0, countRows("SELECT count(*) FROM invitation"));
    }

    /**
     * MEMBER-only 身份不可 select-tenant 进商户端（Sol P1 修复回归；§2 规则 3 商户端入口
     * 边界）：403 且零新会话、零撤销——修复前 activeMerchantRoleFor 取任意 active 行，
     * 会签出 roleType=MEMBER 的 TENANT 会话。
     */
    @Test
    void memberOnlyIdentityCannotSelectTenant() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantId = insertTenant("A院");
        insertRole(identityId, tenantId, RoleType.MEMBER);
        String platformToken = issuePlatformToken(identityId);

        assertEquals(403, status(postSelectTenant(platformToken, tenantId)),
                "仅持 MEMBER 角色不得换发租户会话");
        assertEquals(1, countRows("SELECT count(*) FROM session"), "零新会话");
        assertEquals(0, countRows("SELECT count(*) FROM session WHERE revoked"), "零撤销");
    }

    private ResponseEntity<Map<String, Object>> postSelectTenant(String token, long tenantId) {
        return exchange(HttpMethod.POST, "/api/session/select-tenant", token,
                Map.of("tenantId", tenantId),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    // ---------------------------------------------------------------- back-to-platform

    /** back-to-platform（无 grant）：撤 TENANT + 签 PLATFORM 同事务；旧 token 401。 */
    @Test
    void backToPlatformRestoresPlatformKindWithoutGrant() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantId = insertTenant("A院");
        insertRole(identityId, tenantId, RoleType.OWNER);
        String tenantToken = issueTenantToken(identityId, tenantId, RoleType.OWNER);

        ResponseEntity<Map<String, Object>> response = exchange(HttpMethod.POST,
                "/api/session/back-to-platform", tenantToken, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(200, status(response));
        String platformToken = (String) mapOfBody(response).get("token");
        assertNotNull(platformToken);

        assertEquals("PLATFORM", me(platformToken).get("kind"), "无 grant → PLATFORM（v3.1）");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", tenantToken, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "旧租户会话已撤销 → 401");
        assertEquals(1, countRows(
                "SELECT count(*) FROM session WHERE revoked AND revoked_at IS NOT NULL"));
    }

    /** 管理员兼商户角色全程回路（v3.1 ②）：PLATFORM_ADMIN → TENANT → PLATFORM_ADMIN，grant 行不变。 */
    @Test
    void adminWithMerchantRoleFullLoopGrantNeverExpires() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantId = insertTenant("A院");
        insertRole(identityId, tenantId, RoleType.OWNER);
        insertActiveGrant(identityId);
        String adminToken = issueAdminToken(identityId);

        // 管理员会话见本人商户（v3.1：管理员兼商户角色者同页见本人商户）
        List<Map<String, Object>> merchants = myTenants(adminToken);
        assertEquals(1, merchants.size());
        assertEquals(tenantId, ((Number) merchants.get(0).get("tenantId")).longValue());

        // 进入本人商户：select-tenant → TENANT
        ResponseEntity<Map<String, Object>> intoTenant = postSelectTenant(adminToken, tenantId);
        assertEquals(200, status(intoTenant));
        String tenantToken = (String) intoTenant.getBody().get("token");
        Map<String, Object> tenantMe = me(tenantToken);
        assertEquals("TENANT", tenantMe.get("kind"));
        assertEquals(Boolean.TRUE, tenantMe.get("canConfirmLogin"),
                "管理员兼商户角色在租户会话仍由 grant 服务端事实开放登录确认入口");
        assertEquals(1, countRows("SELECT count(*) FROM platform_admin_grant "
                + "WHERE grantee_identity_id = " + identityId + " AND status = 'ACTIVE'"),
                "进入商户 grant 行不变（grant 不因进入商户失效）");

        // 返回平台：按 grant 动态判定 → PLATFORM_ADMIN
        ResponseEntity<Map<String, Object>> back = exchange(HttpMethod.POST,
                "/api/session/back-to-platform", tenantToken, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(200, status(back));
        String backToken = (String) back.getBody().get("token");
        assertEquals("PLATFORM_ADMIN", me(backToken).get("kind"), "重获管理员会话");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", tenantToken, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                })));
        assertEquals(2, countRows(
                "SELECT count(*) FROM session WHERE revoked AND revoked_at IS NOT NULL"),
                "两段轮换全部落撤销记录");
    }

    // ---------------------------------------------------------------- 切换回路

    /**
     * A→返回平台→B 切换回路（§10 商户切换断言组）：多商户身份全程无重新绑定；
     * A 会话在进入 B 前已撤销（旧 token 401）；平台级→租户级→平台级轮换全部落撤销记录。
     */
    @Test
    void switchLoopBetweenTwoTenantsRevokesEachPreviousSession() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantA = insertTenant("A院");
        long tenantB = insertTenant("B院");
        insertRole(identityId, tenantA, RoleType.OWNER);
        insertRole(identityId, tenantB, RoleType.FRONTDESK);

        String platformToken = issuePlatformToken(identityId);
        String tokenA = (String) postSelectTenant(platformToken, tenantA).getBody().get("token");
        Map<String, Object> meA = me(tokenA);
        assertEquals("TENANT", meA.get("kind"));
        assertEquals("OWNER", meA.get("roleType"));

        ResponseEntity<Map<String, Object>> back = exchange(HttpMethod.POST,
                "/api/session/back-to-platform", tokenA, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(200, status(back));
        String tokenP2 = (String) back.getBody().get("token");
        assertEquals("PLATFORM", me(tokenP2).get("kind"));
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", tokenA, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "A 租户会话已撤销 → 旧 token 401");

        String tokenB = (String) postSelectTenant(tokenP2, tenantB).getBody().get("token");
        Map<String, Object> meB = me(tokenB);
        assertEquals("TENANT", meB.get("kind"));
        assertEquals("FRONTDESK", meB.get("roleType"));
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", tokenP2, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "返回平台的中间会话在进入 B 时已撤销");
        assertEquals(401, status(exchange(HttpMethod.GET, "/api/me", tokenA, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "A 旧 token 在进入 B 后仍 401");

        assertEquals(4, countRows("SELECT count(*) FROM session"));
        assertEquals(3, countRows(
                "SELECT count(*) FROM session WHERE revoked AND revoked_at IS NOT NULL"),
                "平台级→租户级→平台级→租户级：3 段轮换全部落撤销记录，仅当前 B 会话在位");
        assertEquals(0, countRows("SELECT count(*) FROM wechat_credential"),
                "全程无重新绑定（凭证零触碰）");
    }

    // ---------------------------------------------------------------- 邀请端点

    /** OWNER 的 TENANT 会话生成 FRONTDESK PENDING 邀请（§4 生成仅老板——会话携带角色为权威）。 */
    @Test
    void ownerTenantSessionInvitesFrontdesk() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantId = insertTenant("A院");
        insertRole(identityId, tenantId, RoleType.OWNER);
        String tenantToken = issueTenantToken(identityId, tenantId, RoleType.OWNER);

        ResponseEntity<Map<String, Object>> response = exchange(HttpMethod.POST,
                "/api/tenant/staff/invite", tenantToken, Map.of("phone", "13800008201"),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(200, status(response));
        assertTrue((Boolean) response.getBody().get("ok"));
        assertEquals(List.of(tenantId + "|FRONTDESK|PENDING|" + identityId), queryStrings(
                "SELECT tenant_id || '|' || role_type || '|' || status || '|' || created_by_identity_id "
                        + "FROM invitation WHERE phone = '13800008201'"),
                "恰一条 PENDING|FRONTDESK 邀请，创建人 = 会话身份");
    }

    /** 员工页只读服务端事实：仅 active OWNER/FRONTDESK 与本租户 PENDING 前台邀请。 */
    @Test
    @SuppressWarnings("unchecked")
    void ownerTenantSessionReadsStaffAndPendingInvitations() throws Exception {
        long ownerId = insertIdentity(OWNER_PHONE);
        long frontdeskId = insertIdentity("13800008203");
        long memberId = insertIdentity("13800008204");
        long tenantId = insertTenant("A院");
        insertRole(ownerId, tenantId, RoleType.OWNER);
        insertRole(frontdeskId, tenantId, RoleType.FRONTDESK);
        insertRole(memberId, tenantId, RoleType.MEMBER);
        String ownerToken = issueTenantToken(ownerId, tenantId, RoleType.OWNER);

        assertEquals(200, status(invite(ownerToken, Map.of("phone", "13800008205"))));
        ResponseEntity<Map<String, Object>> response = staff(ownerToken);
        assertEquals(200, status(response));
        Map<String, Object> body = mapOfBody(response);
        List<Map<String, Object>> staff = (List<Map<String, Object>>) body.get("staff");
        assertEquals(2, staff.size(), "员工列表不含 MEMBER");
        assertEquals(OWNER_PHONE, staff.get(0).get("phone"));
        assertEquals("OWNER", staff.get(0).get("roleType"));
        assertEquals("13800008203", staff.get(1).get("phone"));
        assertEquals("FRONTDESK", staff.get(1).get("roleType"));
        assertEquals(queryStrings("SELECT id FROM role WHERE tenant_id = " + tenantId
                        + " AND role_type IN ('OWNER', 'FRONTDESK') ORDER BY id"),
                staff.stream().map(item -> String.valueOf(item.get("roleId"))).toList(),
                "老板撤权必须使用服务端返回的角色编号");
        List<Map<String, Object>> pending = (List<Map<String, Object>>) body.get("pendingInvitations");
        assertEquals(List.of("13800008205"), pending.stream().map(item -> item.get("phone")).toList());
        assertEquals(List.of("FRONTDESK"), pending.stream().map(item -> item.get("roleType")).toList());
    }

    /** 邀请端点拒绝面：前台 403 / 平台会话与管理员会话 403 / 重复 400 / 跨租户参数 403（零残留）。 */
    @Test
    void staffInviteRejections() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantA = insertTenant("A院");
        long tenantB = insertTenant("B院");
        insertRole(identityId, tenantA, RoleType.OWNER);
        insertRole(identityId, tenantB, RoleType.OWNER);
        // 前台会话需对应 active 角色行（否则过滤器先 401，测不到端点 403 语义）
        insertRole(identityId, tenantA, RoleType.FRONTDESK);
        String ownerToken = issueTenantToken(identityId, tenantA, RoleType.OWNER);
        String frontdeskToken = issueTenantToken(identityId, tenantA, RoleType.FRONTDESK);
        String platformToken = issuePlatformToken(identityId);
        insertActiveGrant(identityId);
        String adminToken = issueAdminToken(identityId);

        // 前台会话（FRONTDESK）→ 403；平台/管理员会话 → 403
        assertEquals(403, status(invite(frontdeskToken, Map.of("phone", "13800008202"))));
        assertEquals(403, status(invite(platformToken, Map.of("phone", "13800008202"))));
        assertEquals(403, status(invite(adminToken, Map.of("phone", "13800008202"))));
        assertEquals(403, status(staff(frontdeskToken)));
        assertEquals(403, status(staff(platformToken)));
        assertEquals(403, status(staff(adminToken)));
        // 缺 phone → 400
        assertEquals(400, status(invite(ownerToken, Map.of())));
        // 跨租户参数：A 租户会话 + B 租户 tenantId → 403
        assertEquals(403, status(invite(ownerToken, Map.of("tenantId", tenantB, "phone", "13800008202"))));
        assertEquals(0, countRows("SELECT count(*) FROM invitation"), "以上拒绝全部零残留");
        // 与本租户上下文一致的 tenantId → 放行（参数不构成跨租户）
        assertEquals(200, status(invite(ownerToken, Map.of("tenantId", tenantA, "phone", "13800008202"))));
        assertEquals(List.of(tenantA + "|PENDING"), queryStrings(
                "SELECT tenant_id || '|' || status FROM invitation"));
        // 重复 (租户, 手机号) → 唯一索引翻译 400
        ResponseEntity<Map<String, Object>> duplicate = invite(ownerToken,
                Map.of("phone", "13800008202"));
        assertEquals(400, status(duplicate));
        assertTrue(String.valueOf(duplicate.getBody().get("message")).contains("已有待消费邀请"));
        assertEquals(1, countRows(
                "SELECT count(*) FROM invitation WHERE tenant_id = " + tenantA
                        + " AND phone = '13800008202' AND status = 'PENDING'"));
    }

    private ResponseEntity<Map<String, Object>> invite(String token, Map<String, Object> body) {
        return exchange(HttpMethod.POST, "/api/tenant/staff/invite", token, body,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    // ------------------------------------------------------- 过期轮换（Sol P1）

    /**
     * Sol P1 修复回归：过期平台会话不可 select-tenant——过滤器校验与轮换 CAS 之间的
     * 过期窗口由撤销 CAS 谓词（expires_at > clock_timestamp()，执行时刻锚，F6 同款）
     * 原子收口，0 行即拒绝且零副作用（不签新会话、不撤销旧会话）。服务层直调 =
     * 「已通过过滤器、执行晚于过期」的时序等价（HTTP 层无确定性注入点）。
     */
    @Test
    void expiredPlatformSessionCannotSelectTenant() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantId = insertTenant("A院");
        insertRole(identityId, tenantId, RoleType.OWNER);
        SessionService.IssuedSession platform = issuePlatformSession(identityId);
        expireSession(platform.sessionId());
        int sessionsBefore = countRows("SELECT count(*) FROM session");

        assertThrows(SessionRotationException.class,
                () -> sessionService.selectTenant(platform.sessionId(), tenantId),
                "过期平台会话不得换发 TENANT 会话");

        assertEquals(sessionsBefore, countRows("SELECT count(*) FROM session"), "零新会话");
        assertEquals(List.of("false"), queryStrings(
                "SELECT revoked::text FROM session WHERE id = " + platform.sessionId()),
                "旧会话行不得被撤销（撤销 CAS 命中 0 行）");
    }

    /** Sol P1 修复回归（对称）：过期租户会话不可 back-to-platform——同一撤销 CAS 门。 */
    @Test
    void expiredTenantSessionCannotBackToPlatform() throws Exception {
        long identityId = insertIdentity(OWNER_PHONE);
        long tenantId = insertTenant("A院");
        insertRole(identityId, tenantId, RoleType.OWNER);
        SessionService.IssuedSession tenant = issueTenantSession(identityId, tenantId, RoleType.OWNER);
        expireSession(tenant.sessionId());
        int sessionsBefore = countRows("SELECT count(*) FROM session");

        assertThrows(SessionRotationException.class,
                () -> sessionService.backToPlatform(tenant.sessionId()),
                "过期租户会话不得返回平台会话");

        assertEquals(sessionsBefore, countRows("SELECT count(*) FROM session"), "零新会话");
        assertEquals(List.of("false"), queryStrings(
                "SELECT revoked::text FROM session WHERE id = " + tenant.sessionId()),
                "旧会话行不得被撤销");
    }
}
