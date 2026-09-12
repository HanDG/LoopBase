package com.loopbase.channel.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.platform.LoopBaseApplication;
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
 * 邀请消费 IT（计划 T9 验收，§4 邀请生命周期·消费 + §10 邀请生命周期断言组）：
 * FIRST_BIND 同事务物化 FRONTDESK 新 active 行；已有凭证的 NO_CHANGE 下一次登录物化；
 * 消费幂等（重复登录不再产生角色行）；DISABLED 永不复活（重新消费 = 新 active 行、
 * 旧停用行原样保留）；消费后单商户身份仍经 select-tenant 进入（v3.1 ①）。
 * 老板被邀为前台 → ROLE_CONFLICT 留痕且绑定继续，已由 T5 MiniappAuthIT 覆盖
 * （邀请三态用例），此处不重复。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true 时执行（见 AbstractPostgresIT javadoc）；
 * code 经 FakeMiniappSessionExchange（loopbase.wechat.mode=fake 默认）：
 * "dev:openid:xxx" 透出 openid=xxx。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase",
                "spring.datasource.password=loopbase"})
class InvitationConsumptionIT extends AbstractPostgresIT {

    @Autowired
    private TestRestTemplate rest;

    // ---------------------------------------------------------------- helpers

    private <T> ResponseEntity<T> exchange(HttpMethod method, String path, Object body,
                                           String token, ParameterizedTypeReference<T> type) {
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

    private long insertIdentity(String phone) throws java.sql.SQLException {
        exec("INSERT INTO identity(phone, status) VALUES ('" + phone + "', 'ACTIVE')");
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private long insertTenant(String name) throws java.sql.SQLException {
        exec("INSERT INTO tenant(name, business_type, status) "
                + "VALUES ('" + name + "', 'CLINIC', 'ACTIVE')");
        return Long.parseLong(queryStrings(
                "SELECT id FROM tenant WHERE name = '" + name + "'").get(0));
    }

    /** PENDING FRONTDESK 邀请直插（生成面已由 T8 AdminTenantIT / T9 TenantSessionIT 覆盖）。 */
    private void insertPendingInvitation(long tenantId, String phone, long createdByIdentityId)
            throws java.sql.SQLException {
        exec("INSERT INTO invitation(tenant_id, phone, role_type, status, created_by_identity_id) "
                + "VALUES (" + tenantId + ", '" + phone + "', 'FRONTDESK', 'PENDING', "
                + createdByIdentityId + ")");
    }

    private int countRows(String sql) throws java.sql.SQLException {
        return Integer.parseInt(queryStrings(sql).get(0));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> bind(String code, String phone) {
        return exchange(HttpMethod.POST, "/api/auth/miniapp/bind",
                Map.of("code", code, "phone", phone), null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                }).getBody();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> login(String code) {
        return exchange(HttpMethod.POST, "/api/auth/miniapp/session", Map.of("code", code), null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                }).getBody();
    }

    // ---------------------------------------------------------------- 消费正反例

    /** FIRST_BIND 消费：同事务物化 FRONTDESK active 行 + 邀请 CONSUMED；初始会话一律平台级（v3.1 ①）。 */
    @Test
    void firstBindConsumesPendingInvitationMaterializingFrontdeskRole() throws Exception {
        long ownerId = insertIdentity("13700001001");
        long tenantId = insertTenant("A院");
        insertPendingInvitation(tenantId, "13800008101", ownerId);

        Map<String, Object> bound = bind("dev:openid:o-new", "13800008101");
        assertNotNull(bound);
        assertEquals("PLATFORM", bound.get("kind"), "无 grant → 初始会话一律平台级，即使角色同事务物化");
        List<?> merchants = (List<?>) bound.get("merchants");
        assertEquals(1, merchants.size(), "物化的角色进入 merchants 概要");
        Map<?, ?> merchant = (Map<?, ?>) merchants.get(0);
        assertEquals(((Number) merchant.get("tenantId")).longValue(), tenantId);
        assertEquals("FRONTDESK", merchant.get("roleType"));

        long identityId = Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '13800008101'").get(0));
        assertEquals(List.of("CONSUMED|" + identityId), queryStrings(
                "SELECT status || '|' || coalesce(consumed_by_identity_id::text, 'null') "
                        + "FROM invitation WHERE phone = '13800008101'"),
                "邀请单次消费：CONSUMED + 消费人 = 认领身份");
        assertEquals(List.of("FRONTDESK|ACTIVE"), queryStrings(
                "SELECT role_type || '|' || status FROM role WHERE identity_id = " + identityId),
                "恰一条 FRONTDESK active 角色行（同事务物化）");

        // 单商户身份进入商户：同一 select-tenant（v3.1 ①——不在登录事务直签 TENANT）
        ResponseEntity<Map<String, Object>> select = exchange(HttpMethod.POST,
                "/api/session/select-tenant", Map.of("tenantId", tenantId),
                (String) bound.get("token"),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(200, status(select));
        assertEquals("TENANT", select.getBody().get("kind"));
    }

    /** NO_CHANGE 消费：已有凭证的前台被邀请后下一次登录物化；重复登录幂等（不再产生角色行）。 */
    @Test
    void noChangeLoginConsumesPendingInvitationOnce() throws Exception {
        long ownerId = insertIdentity("13700001001");
        long tenantId = insertTenant("A院");
        // 先绑定身份（无邀请）
        Map<String, Object> bound = bind("dev:openid:o-staff", "13800008102");
        assertNotNull(bound);
        long identityId = Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '13800008102'").get(0));
        assertEquals(0, countRows("SELECT count(*) FROM role WHERE identity_id = " + identityId));

        // 被邀请后第一次登录（NO_CHANGE）→ 消费物化
        insertPendingInvitation(tenantId, "13800008102", ownerId);
        Map<String, Object> relogin = login("dev:openid:o-staff");
        assertEquals("PLATFORM", relogin.get("kind"));
        assertEquals(List.of("CONSUMED|" + identityId), queryStrings(
                "SELECT status || '|' || consumed_by_identity_id FROM invitation "
                        + "WHERE phone = '13800008102'"));
        assertEquals(1, countRows("SELECT count(*) FROM role WHERE identity_id = " + identityId
                + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'"),
                "NO_CHANGE 登录消费：物化一条 FRONTDESK active 行");

        // 再次被邀请（前一条已 CONSUMED，可再生成 PENDING）→ 再登录：幂等跳过不新行
        insertPendingInvitation(tenantId, "13800008102", ownerId);
        login("dev:openid:o-staff");
        assertEquals(List.of("CONSUMED|" + identityId, "CONSUMED|" + identityId), queryStrings(
                "SELECT status || '|' || consumed_by_identity_id FROM invitation "
                        + "WHERE phone = '13800008102' ORDER BY id"),
                "两条邀请均单次消费");
        assertEquals(1, countRows("SELECT count(*) FROM role WHERE identity_id = " + identityId
                + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'"),
                "已有 active 同角色行 → 幂等：不新增、不重激活");
    }

    /**
     * DISABLED 永不复活：停用角色行原样保留（不复活）；消费邀请 = 重新授权，
     * 以新 active 行落账（§4「重新授权 = 新 active 行非复活」）。
     */
    @Test
    void disabledRoleNeverRevivedConsumptionMaterializesNewRow() throws Exception {
        long ownerId = insertIdentity("13700001001");
        long tenantId = insertTenant("A院");
        bind("dev:openid:o-retired", "13800008103");
        long identityId = Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '13800008103'").get(0));
        exec("INSERT INTO role(identity_id, tenant_id, role_type, status) VALUES ("
                + identityId + ", " + tenantId + ", 'FRONTDESK', 'ACTIVE')");
        exec("UPDATE role SET status = 'DISABLED', disabled_at = now(), version = version + 1 "
                + "WHERE identity_id = " + identityId + " AND tenant_id = " + tenantId);
        long disabledRoleId = Long.parseLong(queryStrings(
                "SELECT id FROM role WHERE identity_id = " + identityId
                        + " AND tenant_id = " + tenantId).get(0));

        insertPendingInvitation(tenantId, "13800008103", ownerId);
        login("dev:openid:o-retired");

        assertEquals(List.of("DISABLED"), queryStrings(
                "SELECT status FROM role WHERE id = " + disabledRoleId),
                "旧停用行原样保留——永不复活");
        assertEquals(2, countRows("SELECT count(*) FROM role WHERE identity_id = " + identityId
                + " AND tenant_id = " + tenantId),
                "重新授权 = 新行：旧 DISABLED + 新 ACTIVE 并存");
        assertEquals(1, countRows("SELECT count(*) FROM role WHERE identity_id = " + identityId
                + " AND tenant_id = " + tenantId + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'"));
        assertEquals(List.of("CONSUMED|" + identityId), queryStrings(
                "SELECT status || '|' || consumed_by_identity_id FROM invitation "
                        + "WHERE phone = '13800008103'"));
    }
}