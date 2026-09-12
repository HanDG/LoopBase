package com.loopbase.channel.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.AdminGrantException;
import com.loopbase.kernel.identity.service.InvitationOperationException;
import com.loopbase.kernel.identity.service.InvitationService;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.kernel.identity.service.TenantService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

/**
 * 租户开通与邀请生成 IT（计划 T8 验收，§4.1 开通 v1 唯一路径 + §4 邀请生命周期·生成）：
 * 开租户四写一事务（老板身份可认领 + OWNER active 直接物化 + invitation 零行 + 审计完整）、
 * 非管理员 403、请求体缺 target 字段拒绝、同老板双租户两条 OWNER active 不冲突、
 * 邀请生成仅本租户老板、PENDING 重复唯一索引拒绝（含并发钉死）、
 * 无路径参数单租户端点（结构断言）、
 * 授权 TOCTOU 闭合：Guard 已放行但 grant 撤销已提交 → 服务层锁内重验拒绝、四写零副作用
 * （HTTP 层双闭合对照：撤销前令牌 401、撤销后签发管理员会话亦 401——会话校验同为
 * grant 权威源，§6.2）。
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
class AdminTenantIT extends AbstractPostgresIT {

    private static final String BOOTSTRAP_PHONE = "13900009000";
    private static final String OWNER_PHONE = "13700001001";
    private static final String FRONTDESK_PHONE = "13700001002";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private TenantService tenantService;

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

    private int countRows(String sql) throws SQLException {
        return Integer.parseInt(queryStrings(sql).get(0));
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
    private long openTenantViaApi(String token, String name, String businessType, String ownerPhone)
            throws SQLException {
        ResponseEntity<Map<String, Object>> response = exchange(HttpMethod.POST, "/api/admin/tenants",
                token, Map.of("name", name, "businessType", businessType, "ownerPhone", ownerPhone),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(201, status(response), "开租户应 201");
        return ((Number) response.getBody().get("tenantId")).longValue();
    }

    // ------------------------------------------------------ 开通（§4.1 验收组）

    /** 四写一事务：租户 + 老板身份（可认领）+ OWNER active 物化 + 审计；invitation 零行；列表可见。 */
    @Test
    void openTenantCreatesTenantOwnerRoleAuditAndNothingElse() throws SQLException {
        long adminId = bootstrapFirstAdmin();
        String token = issueToken(adminId, SessionKind.PLATFORM_ADMIN);

        long tenantId = openTenantViaApi(token, "康桥口腔", "dental", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);

        // tenant：ACTIVE、version 0（「开租户」不执行启用语义——直接 ACTIVE 建立）
        assertEquals(List.of("康桥口腔|dental|ACTIVE|0"), queryStrings(
                "SELECT name || '|' || business_type || '|' || status || '|' || version "
                        + "FROM tenant WHERE id = " + tenantId));
        // 老板身份可认领（§3a）：身份行在、无任何微信凭证
        assertEquals(List.of("ACTIVE"), queryStrings(
                "SELECT status FROM identity WHERE id = " + ownerId));
        assertEquals(0, countRows(
                "SELECT COUNT(*) FROM wechat_credential WHERE identity_id = " + ownerId),
                "老板身份须无凭证（可认领状态）");
        // OWNER active 已在位（D17 直接物化，不依赖邀请）
        assertEquals(List.of("OWNER|ACTIVE"), queryStrings(
                "SELECT role_type || '|' || status FROM role "
                        + "WHERE identity_id = " + ownerId + " AND tenant_id = " + tenantId));
        // 邀请表无行（老板角色永不经邀请）
        assertEquals(0, countRows(
                "SELECT COUNT(*) FROM invitation WHERE tenant_id = " + tenantId));
        // 审计：TENANT_CREATE 恰一条且完整（target_tenant_id 在位）；审计表另有 bootstrap 一条
        assertEquals(List.of("TENANT_CREATE|TENANT|IDENTITY|" + adminId + "|" + tenantId
                        + "|" + ownerId + "|" + tenantId
                        + "|name=康桥口腔,businessType=dental,ownerPhone=" + OWNER_PHONE),
                queryStrings("SELECT op_code || '|' || scope || '|' || operator_kind || '|' "
                        + "|| operator_identity_id || '|' || COALESCE(target_tenant_id, 0) || '|' "
                        + "|| COALESCE(target_identity_id, 0) || '|' "
                        + "|| COALESCE(array_to_string(affected_tenant_ids, ','), '') || '|' "
                        + "|| params_summary FROM admin_audit WHERE op_code = 'TENANT_CREATE'"));
        assertEquals(1, countRows(
                "SELECT COUNT(*) FROM admin_audit WHERE op_code = 'ADMIN_BOOTSTRAP'"));
        // 列表：名称/业态/状态/版本
        assertEquals(1, countRows("SELECT COUNT(*) FROM tenant"));
        ResponseEntity<List<Map<String, Object>>> list = exchange(HttpMethod.GET,
                "/api/admin/tenants", token, null,
                new ParameterizedTypeReference<List<Map<String, Object>>>() {
                });
        assertEquals(200, status(list));
        assertEquals(1, list.getBody().size());
        assertEquals("康桥口腔", list.getBody().get(0).get("name"));
        assertEquals("dental", list.getBody().get(0).get("businessType"));
        assertEquals("ACTIVE", list.getBody().get(0).get("status"));
        assertEquals(0, ((Number) list.getBody().get(0).get("version")).intValue());
    }

    /** 非管理员（普通平台会话）访问管理端点 → 403，零副作用。 */
    @Test
    void nonAdminSessionIsForbidden() throws SQLException {
        bootstrapFirstAdmin();
        long strangerId = insertIdentity("13700001003");
        String platformToken = issueToken(strangerId, SessionKind.PLATFORM);

        Map<String, Object> body = Map.of("name", "华景口腔", "businessType", "dental",
                "ownerPhone", "13700001004");
        assertEquals(403, status(exchange(HttpMethod.POST, "/api/admin/tenants", platformToken,
                body, new ParameterizedTypeReference<Map<String, Object>>() {
                })));
        assertEquals(403, status(exchange(HttpMethod.GET, "/api/admin/tenants", platformToken,
                null, new ParameterizedTypeReference<String>() {
                })));
        assertEquals(0, countRows("SELECT COUNT(*) FROM tenant"), "拒绝须零副作用");
    }

    /** 请求体缺 target 字段（ownerPhone/name/businessType）或空 body → 400，零副作用。 */
    @Test
    void openTenantRejectsMissingTargetFields() throws SQLException {
        long adminId = bootstrapFirstAdmin();
        String token = issueToken(adminId, SessionKind.PLATFORM_ADMIN);

        ResponseEntity<Map<String, Object>> noPhone = exchange(HttpMethod.POST, "/api/admin/tenants",
                token, Map.of("name", "华景口腔", "businessType", "dental"),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(400, status(noPhone));
        ResponseEntity<Map<String, Object>> noName = exchange(HttpMethod.POST, "/api/admin/tenants",
                token, Map.of("businessType", "dental", "ownerPhone", OWNER_PHONE),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(400, status(noName));
        ResponseEntity<Map<String, Object>> noBusinessType = exchange(HttpMethod.POST,
                "/api/admin/tenants", token, Map.of("name", "华景口腔", "ownerPhone", OWNER_PHONE),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(400, status(noBusinessType));
        // 空 body（进方法前被 GlobalExceptionHandler 翻译 400）
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ResponseEntity<Map<String, Object>> emptyBody = rest.exchange("/api/admin/tenants",
                HttpMethod.POST, new HttpEntity<>(headers),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
        assertEquals(400, status(emptyBody));
        assertEquals(0, countRows("SELECT COUNT(*) FROM tenant"), "拒绝须零副作用");
        assertEquals(0, countRows("SELECT COUNT(*) FROM identity WHERE phone = '" + OWNER_PHONE + "'"));
    }

    /** 同老板手机号开第二租户 → 两个租户各一条 OWNER active（uk 含 tenant_id 不冲突）、身份仍一行。 */
    @Test
    void sameOwnerPhoneSecondTenantKeepsBothOwnerRoles() throws SQLException {
        long adminId = bootstrapFirstAdmin();
        String token = issueToken(adminId, SessionKind.PLATFORM_ADMIN);

        long first = openTenantViaApi(token, "康桥口腔", "dental", OWNER_PHONE);
        long second = openTenantViaApi(token, "康桥口腔滨江店", "dental", OWNER_PHONE);
        long ownerId = identityIdByPhone(OWNER_PHONE);

        assertEquals(1, countRows(
                "SELECT COUNT(*) FROM identity WHERE phone = '" + OWNER_PHONE + "'"),
                "同号复用既有身份（locateOrCreate）");
        assertEquals(List.of("OWNER|ACTIVE", "OWNER|ACTIVE"), queryStrings(
                "SELECT role_type || '|' || status FROM role WHERE identity_id = " + ownerId
                        + " AND tenant_id IN (" + first + ", " + second + ") ORDER BY tenant_id"));
        assertEquals(List.of("ACTIVE", "ACTIVE"), queryStrings(
                "SELECT status FROM tenant WHERE id IN (" + first + ", " + second + ") ORDER BY id"));
    }

    // ---------------------------------------------- 邀请生成（§4 生成验收组）

    /** 唯一缺少的路径参数形态：无单租户路径参数端点（管理查询须显式 target，§4a）。 */
    @Test
    void noPathParameterTenantEndpoint() throws SQLException {
        long adminId = bootstrapFirstAdmin();
        String token = issueToken(adminId, SessionKind.PLATFORM_ADMIN);

        assertEquals(404, status(exchange(HttpMethod.GET, "/api/admin/tenants/1", token, null,
                new ParameterizedTypeReference<Map<String, Object>>() {
                })));
    }

    /** 老板生成前台邀请 → PENDING 行完整（FRONTDESK、creator 落账）。 */
    @Test
    void frontdeskInvitationByOwnerMaterializesPendingRow() throws SQLException {
        long adminId = bootstrapFirstAdmin();
        long tenantId = tenantService.openTenant("仁和口腔", "dental", OWNER_PHONE, adminId);
        long ownerId = identityIdByPhone(OWNER_PHONE);

        invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, ownerId);

        assertEquals(List.of(FRONTDESK_PHONE + "|FRONTDESK|PENDING||" + ownerId), queryStrings(
                "SELECT phone || '|' || role_type || '|' || status || '|' || "
                        + "COALESCE(invalidate_reason, '') || '|' || created_by_identity_id "
                        + "FROM invitation WHERE tenant_id = " + tenantId));
    }

    /** 非 OWNER 上下文（无角色 / FRONTDESK 角色）→ 拒绝且零残留。 */
    @Test
    void nonOwnerCannotGenerateInvitation() throws SQLException {
        long adminId = bootstrapFirstAdmin();
        long tenantId = tenantService.openTenant("仁和口腔", "dental", OWNER_PHONE, adminId);

        long strangerId = insertIdentity("13700001003");
        InvitationOperationException noRole = assertThrows(InvitationOperationException.class,
                () -> invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, strangerId));
        assertEquals("仅本租户老板可生成邀请", noRole.getMessage());

        long frontdeskId = insertIdentity("13700001004");
        exec("INSERT INTO role(identity_id, tenant_id, role_type, status) VALUES ("
                + frontdeskId + ", " + tenantId + ", 'FRONTDESK', 'ACTIVE')");
        InvitationOperationException wrongRole = assertThrows(InvitationOperationException.class,
                () -> invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, frontdeskId));
        assertEquals("仅本租户老板可生成邀请", wrongRole.getMessage());

        assertEquals(0, countRows(
                        "SELECT COUNT(*) FROM invitation WHERE tenant_id = " + tenantId),
                "拒绝须零残留");
    }

    /** (租户, 手机号) PENDING 重复：串行与并发均唯一索引拒绝、并发恰一行落账。 */
    @Test
    void duplicatePendingInvitationRejectedByUniqueIndex() throws Exception {
        String concurrentPhone = "13700001009";
        long adminId = bootstrapFirstAdmin();
        long tenantId = tenantService.openTenant("仁和口腔", "dental", OWNER_PHONE, adminId);
        long ownerId = identityIdByPhone(OWNER_PHONE);

        invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, ownerId);
        InvitationOperationException duplicate = assertThrows(InvitationOperationException.class,
                () -> invitationService.generateFrontdesk(tenantId, FRONTDESK_PHONE, ownerId));
        assertTrue(duplicate.getMessage().contains("已有待消费邀请"),
                "重复邀请提示「已有待消费邀请」，实际: " + duplicate.getMessage());
        assertEquals(1, countRows(
                "SELECT COUNT(*) FROM invitation WHERE tenant_id = " + tenantId));

        // 并发钉死：库内无该手机号 PENDING 行时双并发同 (租户, 手机号) 生成恰一成功
        // （uk_invitation_tenant_phone_pending 承载），另一笔唯一索引收口翻译拒绝
        int threads = 2;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<String> failures = new CopyOnWriteArrayList<>();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                pool.submit(() -> {
                    try {
                        barrier.await(5, TimeUnit.SECONDS);
                        invitationService.generateFrontdesk(tenantId, concurrentPhone, ownerId);
                    } catch (InvitationOperationException e) {
                        failures.add(e.getMessage());
                    } catch (Throwable t) {
                        unexpected.add(t);
                    }
                    return null;
                });
            }
        } finally {
            pool.shutdown();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS), "并发生成应在时限内收口");
        }
        assertTrue(unexpected.isEmpty(), "不得出现未预期异常: " + unexpected);
        assertEquals(1, failures.size(), "双并发恰一拒绝，实际拒绝: " + failures);
        assertTrue(failures.get(0).contains("已有待消费邀请"));
        assertEquals(1, countRows("SELECT COUNT(*) FROM invitation WHERE tenant_id = "
                        + tenantId + " AND phone = '" + concurrentPhone + "'"),
                "并发生成恰一条 PENDING 落账");
        assertEquals(2, countRows(
                "SELECT COUNT(*) FROM invitation WHERE tenant_id = " + tenantId));
    }

    // ---------------------------------------- 授权 TOCTOU 闭合（Sol 复审 P1 修复验收）

    /** 已过 Guard 但 grant 撤销已提交 → 服务层锁内重验拒绝、四写零副作用。 */
    @Test
    void revokedOperatorRejectedInServiceWithZeroSideEffects() throws SQLException {
        String revokedPhone = "13700001010";
        String targetOwnerPhone = "13700001011";
        long adminId = bootstrapFirstAdmin();

        // A 授予 B → B 签发管理员令牌（此刻若经守卫已放行）；随后撤销 B 的 grant 并提交
        PlatformAdminGrantService.GrantView granted = grantService.grant(revokedPhone, adminId);
        long revokedId = granted.identityId();
        String preRevokeToken = issueToken(revokedId, SessionKind.PLATFORM_ADMIN);
        grantService.revoke(granted.grantId(), adminId);

        // 服务直调（「检查先于撤销提交、执行晚于其」的时序等价构造）：
        // 事务内 grant 域锁 + 锁内重验 → 拒绝且零副作用
        AdminGrantException denied = assertThrows(AdminGrantException.class,
                () -> tenantService.openTenant("华景口腔", "dental", targetOwnerPhone, revokedId));
        assertEquals("操作人管理授权已失效", denied.getMessage());
        assertEquals(0, countRows("SELECT COUNT(*) FROM tenant"),
                "拒绝须零副作用（租户）");
        assertEquals(0, countRows(
                        "SELECT COUNT(*) FROM identity WHERE phone = '" + targetOwnerPhone + "'"),
                "拒绝须零副作用（老板身份）");
        assertEquals(0, countRows("SELECT COUNT(*) FROM role"), "拒绝须零副作用（角色）");
        assertEquals(0, countRows(
                        "SELECT COUNT(*) FROM admin_audit WHERE op_code = 'TENANT_CREATE'"),
                "拒绝须零副作用（审计）");
        // HTTP 层对照一：撤销前令牌的会话已被撤销同事务撤销 → 过滤器 401
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/admin/tenants", preRevokeToken,
                Map.of("name", "华景口腔", "businessType", "dental", "ownerPhone", targetOwnerPhone),
                new ParameterizedTypeReference<Map<String, Object>>() {
                })));
        // HTTP 层对照二：撤销后签发的 PLATFORM_ADMIN 会话 → 会话校验（PLATFORM_ADMIN 需
        // active grant 动态成立，§6.2）在过滤器层拒绝 401；Guard 的动态校验只覆盖
        // 过滤→守卫之间的微观在途窗口（HTTP 无法确定性直达），403 分支由守卫路径语义承载
        String lateToken = issueToken(revokedId, SessionKind.PLATFORM_ADMIN);
        assertEquals(401, status(exchange(HttpMethod.POST, "/api/admin/tenants", lateToken,
                Map.of("name", "华景口腔", "businessType", "dental", "ownerPhone", targetOwnerPhone),
                new ParameterizedTypeReference<Map<String, Object>>() {
                })));
    }
}