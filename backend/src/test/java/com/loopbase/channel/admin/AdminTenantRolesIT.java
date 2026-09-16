package com.loopbase.channel.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.loopbase.kernel.identity.AbstractPostgresIT;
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
 * 管理端单租户角色列表 IT（计划 T12 / §4a 管理查询显式 target）：GET
 * /api/admin/tenants/{tenantId}/roles 返回该租户 active OWNER/FRONTDESK 行
 * （roleId 供撤前台权入口、phone、roleType）；DISABLED 行与 MEMBER 角色排除；
 * 非管理员 403（AdminGuard 承载）；租户不存在 400。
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
class AdminTenantRolesIT extends AbstractPostgresIT {

    private static final String BOOTSTRAP_PHONE = "13900009000";
    private static final String OWNER_PHONE = "13700001001";
    private static final String FRONTDESK_PHONE = "13700001002";
    private static final String DISABLED_PHONE = "13700001005";
    private static final String MEMBER_PHONE = "13700001006";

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

    private long identityIdByPhone(String phone) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private long insertIdentity(String phone) throws SQLException {
        exec("INSERT INTO identity(phone, status) VALUES ('" + phone + "', 'ACTIVE')");
        return identityIdByPhone(phone);
    }

    private String issueToken(long identityId, SessionKind kind) {
        return sessionService.issue(new SessionService.IssueSpec(identityId,
                kind, false, null, null, null, null, SessionChannel.PC, null)).token();
    }

    /** 空库 bootstrap（断言 200）并返回管理员身份 id。 */
    private long bootstrapFirstAdmin() throws SQLException {
        assertEquals(200, status(exchange(HttpMethod.POST, "/api/admin/bootstrap", null, null,
                        new ParameterizedTypeReference<Map<String, Object>>() {
                        })),
                "空库 bootstrap 应成功");
        return identityIdByPhone(BOOTSTRAP_PHONE);
    }

    /** 端点开租户（断言 201）并返回 tenantId。 */
    private long openTenantViaApi(String token, String name, String ownerPhone) throws SQLException {
        ResponseEntity<Map<String, Object>> response = exchange(HttpMethod.POST, "/api/admin/tenants",
                token, Map.of("name", name, "businessType", "dental", "ownerPhone", ownerPhone),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(201, status(response), "开租户应 201");
        return ((Number) response.getBody().get("tenantId")).longValue();
    }

    // ---------------------------------------------------------------- 用例

    /** active OWNER/FRONTDESK 行带 roleId 返回；DISABLED 行与 MEMBER 角色排除。 */
    @Test
    void rolesListReturnsActiveOwnerAndFrontdeskWithRoleIds() throws SQLException {
        long adminId = bootstrapFirstAdmin();
        String token = issueToken(adminId, SessionKind.PLATFORM_ADMIN);
        long tenantId = openTenantViaApi(token, "康桥口腔", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);
        long frontdeskId = insertIdentity(FRONTDESK_PHONE);
        exec("INSERT INTO role(identity_id, tenant_id, role_type, status) VALUES ("
                + frontdeskId + ", " + tenantId + ", 'FRONTDESK', 'ACTIVE')");
        long disabledId = insertIdentity(DISABLED_PHONE);
        exec("INSERT INTO role(identity_id, tenant_id, role_type, status) VALUES ("
                + disabledId + ", " + tenantId + ", 'FRONTDESK', 'DISABLED')");
        long memberId = insertIdentity(MEMBER_PHONE);
        exec("INSERT INTO role(identity_id, tenant_id, role_type, status) VALUES ("
                + memberId + ", " + tenantId + ", 'MEMBER', 'ACTIVE')");

        ResponseEntity<List<Map<String, Object>>> list = exchange(HttpMethod.GET,
                "/api/admin/tenants/" + tenantId + "/roles", token, null,
                new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        assertEquals(200, status(list));
        assertEquals(2, list.getBody().size(), "OWNER + FRONTDESK 各一行（按角色行序）");

        Map<String, Object> owner = list.getBody().get(0);
        assertEquals(OWNER_PHONE, owner.get("phone"));
        assertEquals("OWNER", owner.get("roleType"));
        assertEquals(List.of(String.valueOf(ownerId)), queryStrings(
                "SELECT identity_id FROM role WHERE id = " + owner.get("roleId")),
                "roleId 指向真实角色行（撤权入口可用）");

        Map<String, Object> frontdesk = list.getBody().get(1);
        assertEquals(FRONTDESK_PHONE, frontdesk.get("phone"));
        assertEquals("FRONTDESK", frontdesk.get("roleType"));
        assertEquals(List.of(String.valueOf(frontdesk.get("roleId"))), queryStrings(
                "SELECT id FROM role WHERE identity_id = " + frontdeskId
                        + " AND tenant_id = " + tenantId + " AND status = 'ACTIVE'"),
                "前台 roleId = 该 active 角色行 id");
    }

    /** 非管理员（普通平台会话）→ 403（AdminGuard 承载，新端点同 guarded 面）。 */
    @Test
    void nonAdminSessionIsForbidden() throws SQLException {
        bootstrapFirstAdmin();
        long strangerId = insertIdentity("13700001003");
        String platformToken = issueToken(strangerId, SessionKind.PLATFORM);

        assertEquals(403, status(exchange(HttpMethod.GET, "/api/admin/tenants/1/roles",
                platformToken, null, new ParameterizedTypeReference<Map<String, Object>>() {
                })));
    }

    /** 租户不存在 → 400（管理查询显式 target，不静默空列表）。 */
    @Test
    void nonexistentTenantRejected() throws SQLException {
        long adminId = bootstrapFirstAdmin();
        String token = issueToken(adminId, SessionKind.PLATFORM_ADMIN);

        assertEquals(400, status(exchange(HttpMethod.GET, "/api/admin/tenants/99999/roles",
                token, null, new ParameterizedTypeReference<Map<String, Object>>() {
                })));
    }
}
