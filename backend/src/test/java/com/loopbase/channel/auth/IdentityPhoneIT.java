package com.loopbase.channel.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.IdentityService;
import com.loopbase.kernel.identity.service.InvitationService;
import com.loopbase.kernel.identity.service.PhoneChangeException;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.kernel.identity.service.TenantService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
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
import org.springframework.http.ResponseEntity;

/**
 * 会员换手机号自助 IT（计划 T12 / 规格 §8 会员换手机号 + §4 失效③ + §5 身份行锁协议 v3.1）：
 * 单事务换号（identity 行锁 → 锁内重验 → 换号 → 旧号 PENDING 邀请 INVALIDATED(PHONE_CHANGED)）；
 * 渠道门 = MINIAPP 渠道会话（TENANT/管理员的小程序会话同为渠道门内，PC 渠道一律 403）；
 * 身份 id / 角色 / 会话 / 凭证不动；占用号拒绝（active 持有者）、MERGED 留痕号可用；
 * 旧号失效邀请不可被新认领者消费；identity 锁与重登消费的并发交错真实 PG 回归；
 * 双身份并发换同一空号恰一笔成功（uk_identity_phone_active 承载）。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true（scripts/backend-pg-tests.sh 传入）时执行；
 * 条件注解必须标在本具体类（JUnit 不沿超类查找条件注解，见 AbstractPostgresIT javadoc）。
 * code 经 FakeMiniappSessionExchange（loopbase.wechat.mode=fake 默认）：
 * "dev:openid:xxx" 透出 openid=xxx。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase",
                "spring.datasource.password=loopbase",
                "loopbase.admin.bootstrap-phone=13900009000"})
class IdentityPhoneIT extends AbstractPostgresIT {

    private static final String BOOTSTRAP_PHONE = "13900009000";
    private static final String OLD_PHONE = "13800012001";
    private static final String NEW_PHONE = "13800012002";
    private static final String OTHER_PHONE = "13800012003";
    private static final String OWNER2_PHONE = "13800012004";
    private static final String MERGED_PHONE = "13800012005";
    private static final String RACE_A_PHONE = "13800012011";
    private static final String RACE_B_PHONE = "13800012012";
    private static final String RACE_TARGET_PHONE = "13800012019";
    private static final String CHANNEL_PHONE_1 = "13800012021";
    private static final String CHANNEL_PHONE_2 = "13800012022";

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

    @Autowired
    private IdentityService identityService;

    // ---------------------------------------------------------------- helpers

    private ResponseEntity<Map<String, Object>> postAuth(String path, String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private ResponseEntity<Map<String, Object>> post(String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        HttpEntity<Object> entity = body == null ? new HttpEntity<>(headers) : new HttpEntity<>(body, headers);
        return rest.exchange(path, HttpMethod.POST, entity,
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private ResponseEntity<Map<String, Object>> getAuth(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers),
                new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private static int status(ResponseEntity<?> response) {
        return response.getStatusCode().value();
    }

    private Map<String, Object> okBody(ResponseEntity<Map<String, Object>> response) {
        assertEquals(200, status(response), "预期 200: " + response);
        return response.getBody();
    }

    private long identityIdByPhone(String phone) throws SQLException {
        return Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '" + phone + "'").get(0));
    }

    private int countRows(String sql) throws SQLException {
        return Integer.parseInt(queryStrings(sql).get(0));
    }

    /** 绑定成功快捷方式（返回响应体，含 token）。 */
    private Map<String, Object> bindOk(String openid, String phone) {
        return okBody(post("/api/auth/miniapp/bind",
                Map.of("code", "dev:openid:" + openid, "phone", phone)));
    }

    private String issueToken(long identityId, SessionKind kind, SessionChannel channel,
                              boolean restricted, String openid) {
        return sessionService.issue(new SessionService.IssueSpec(identityId,
                kind, restricted, null, null, null, null, channel, openid)).token();
    }

    /** 空库 bootstrap（断言 200）并返回管理员身份 id。 */
    private long bootstrapFirstAdmin() throws SQLException {
        assertEquals(200, status(post("/api/admin/bootstrap", null)));
        return identityIdByPhone(BOOTSTRAP_PHONE);
    }

    // ---------------------------------------------------------------- 成功路径

    /**
     * 换号成功：identity 行 phone 更新（id / 状态不变）、既有角色原样、旧号 PENDING 邀请
     * INVALIDATED(PHONE_CHANGED) 留痕、凭证零变化、会话不增不撤、旧 token 仍有效
     * （/api/me 按身份行现值读尾号——读到新号）。
     */
    @Test
    void changePhoneHappyPathKeepsIdentityRolesAndOldToken() throws Exception {
        long adminId = bootstrapFirstAdmin();
        Map<String, Object> bound = bindOk("o-change", OLD_PHONE);
        String oldToken = (String) bound.get("token");
        long xId = identityIdByPhone(OLD_PHONE);
        long t1 = tenantService.openTenant("康桥口腔", "dental", OLD_PHONE, adminId);
        long t2 = tenantService.openTenant("仁和口腔", "dental", OWNER2_PHONE, adminId);
        long owner2Id = identityIdByPhone(OWNER2_PHONE);
        invitationService.generateFrontdesk(t2, OLD_PHONE, owner2Id);

        assertEquals(200, status(postAuth("/api/identity/phone", oldToken,
                Map.of("newPhone", NEW_PHONE))), "小程序会话换号应成功");

        assertEquals(List.of(NEW_PHONE + "|ACTIVE"), queryStrings(
                "SELECT phone || '|' || status FROM identity WHERE id = " + xId),
                "phone 更新、状态仍 ACTIVE、身份 id 不变（同行更新非删建）");
        assertEquals(0, countRows(
                "SELECT count(*) FROM identity WHERE phone = '" + OLD_PHONE + "'"),
                "旧号不再被任何非 MERGED 身份持有");
        assertEquals(List.of("OWNER|ACTIVE|0"), queryStrings(
                "SELECT role_type || '|' || status || '|' || version FROM role "
                        + "WHERE identity_id = " + xId + " AND tenant_id = " + t1),
                "既有角色不动（类型/状态/版本）");
        assertEquals(List.of("INVALIDATED|PHONE_CHANGED"), queryStrings(
                "SELECT status || '|' || COALESCE(invalidate_reason, '') FROM invitation "
                        + "WHERE tenant_id = " + t2 + " AND phone = '" + OLD_PHONE + "'"),
                "旧号 PENDING 邀请同事务失效留痕（§4 失效③）");
        assertEquals(List.of("MINIAPP|o-change|ACTIVE"), queryStrings(
                "SELECT application || '|' || openid || '|' || status FROM wechat_credential "
                        + "WHERE identity_id = " + xId),
                "凭证零变化");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + xId
                        + " AND revoked = false"),
                "会话不增不撤");
        ResponseEntity<Map<String, Object>> me = getAuth("/api/me", oldToken);
        assertEquals(200, status(me), "旧 token 仍有效");
        assertEquals(NEW_PHONE.substring(NEW_PHONE.length() - 4), me.getBody().get("phoneTail"),
                "/api/me 按身份行现值读尾号（读到新号）");
    }

    // ---------------------------------------------------------------- 渠道门

    /**
     * 渠道门矩阵：门是渠道（channel=MINIAPP）而非 kind——PC 渠道的平台/管理员会话与
     * 受限会话一律 403；小程序进入租户的 TENANT 会话与小程序登录的管理员会话放行。
     */
    @Test
    void channelGateRejectsPcAndRestrictedSessions() throws Exception {
        long adminId = bootstrapFirstAdmin();
        Map<String, Object> bound = bindOk("o-matrix", OLD_PHONE);
        String miniToken = (String) bound.get("token");
        long xId = identityIdByPhone(OLD_PHONE);
        long tenantId = tenantService.openTenant("康桥口腔", "dental", OLD_PHONE, adminId);

        assertEquals(403, status(postAuth("/api/identity/phone",
                issueToken(xId, SessionKind.PLATFORM, SessionChannel.PC, false, null),
                Map.of("newPhone", CHANNEL_PHONE_1))), "PC 平台会话应拒绝");

        grantService.grant(OLD_PHONE, adminId);
        assertEquals(403, status(postAuth("/api/identity/phone",
                issueToken(xId, SessionKind.PLATFORM_ADMIN, SessionChannel.PC, false, null),
                Map.of("newPhone", CHANNEL_PHONE_1))), "PC 管理员会话应拒绝");

        assertEquals(403, status(postAuth("/api/identity/phone",
                issueToken(xId, SessionKind.PLATFORM, SessionChannel.MINIAPP, true, null),
                Map.of("newPhone", CHANNEL_PHONE_1))), "受限会话应被过滤器挡在端点之外");

        // 小程序进入租户的 TENANT 会话（通道继承 MINIAPP）→ 渠道门内
        Map<String, Object> selected = okBody(postAuth("/api/session/select-tenant",
                miniToken, Map.of("tenantId", tenantId)));
        assertEquals(200, status(postAuth("/api/identity/phone",
                (String) selected.get("token"), Map.of("newPhone", CHANNEL_PHONE_1))),
                "小程序 TENANT 会话应放行（门是渠道非 kind）");

        // 小程序登录的管理员会话 → 渠道门内
        assertEquals(200, status(postAuth("/api/identity/phone",
                issueToken(xId, SessionKind.PLATFORM_ADMIN, SessionChannel.MINIAPP, false, null),
                Map.of("newPhone", CHANNEL_PHONE_2))),
                "小程序管理员会话应放行（门是渠道非 kind）");

        assertEquals(List.of(CHANNEL_PHONE_2 + "|ACTIVE"), queryStrings(
                "SELECT phone || '|' || status FROM identity WHERE id = " + xId));
    }

    // ---------------------------------------------------------------- 占用与 MERGED 号

    /** 目标号被 active 身份持有 → 400（提示转平台处理），双方零变化。 */
    @Test
    void occupiedNewPhoneRejectedWithZeroChange() throws Exception {
        Map<String, Object> bound = bindOk("o-occ", OLD_PHONE);
        String token = (String) bound.get("token");
        long xId = identityIdByPhone(OLD_PHONE);
        bindOk("o-occ2", OTHER_PHONE);
        long otherId = identityIdByPhone(OTHER_PHONE);

        ResponseEntity<Map<String, Object>> resp = postAuth("/api/identity/phone", token,
                Map.of("newPhone", OTHER_PHONE));
        assertEquals(400, status(resp), "占用号应拒绝");
        String message = String.valueOf(resp.getBody().get("message"));
        assertTrue(message.contains("已被其他账号使用") && message.contains("平台"),
                "拒绝提示指向平台处理（合并属 T15），实际: " + message);

        assertEquals(List.of(OLD_PHONE), queryStrings(
                "SELECT phone FROM identity WHERE id = " + xId), "零变化（本人）");
        assertEquals(List.of(OTHER_PHONE), queryStrings(
                "SELECT phone FROM identity WHERE id = " + otherId), "零变化（占用者）");
    }

    /** 目标号仅被 MERGED 留痕身份持有 → 不占用（uk 部分索引口径），换号成功。 */
    @Test
    void mergedHolderPhoneIsClaimable() throws Exception {
        Map<String, Object> bound = bindOk("o-mg", OLD_PHONE);
        String token = (String) bound.get("token");
        long xId = identityIdByPhone(OLD_PHONE);
        exec("INSERT INTO identity (phone, status) VALUES ('" + MERGED_PHONE + "', 'MERGED')",
                "插入 MERGED 留痕身份");

        assertEquals(200, status(postAuth("/api/identity/phone", token,
                Map.of("newPhone", MERGED_PHONE))), "MERGED 留痕号应可用");

        assertEquals(List.of(MERGED_PHONE + "|ACTIVE"), queryStrings(
                "SELECT phone || '|' || status FROM identity WHERE id = " + xId));
        assertEquals(2, countRows(
                "SELECT count(*) FROM identity WHERE phone = '" + MERGED_PHONE + "'"),
                "MERGED 留痕行保留原号（不占用、不删除）");
    }

    // ---------------------------------------------------------------- 邀请失效边界

    /**
     * 旧号邀请失效后不可被消费：新身份认领旧号（FIRST_BIND）不消费已失效邀请、
     * 不物化角色；新号上的 PENDING 邀请不受换号影响（换号只失效旧号，§4 失效③）。
     */
    @Test
    void invalidatedOldPhoneInvitationNotConsumableByFreshBind() throws Exception {
        long adminId = bootstrapFirstAdmin();
        String token = (String) bindOk("o-inv", OLD_PHONE).get("token");
        long xId = identityIdByPhone(OLD_PHONE);
        long t2 = tenantService.openTenant("仁和口腔", "dental", OWNER2_PHONE, adminId);
        long owner2Id = identityIdByPhone(OWNER2_PHONE);
        invitationService.generateFrontdesk(t2, OLD_PHONE, owner2Id);
        invitationService.generateFrontdesk(t2, NEW_PHONE, owner2Id);

        assertEquals(200, status(postAuth("/api/identity/phone", token,
                Map.of("newPhone", NEW_PHONE))));

        assertEquals(List.of("INVALIDATED|PHONE_CHANGED"), queryStrings(
                "SELECT status || '|' || COALESCE(invalidate_reason, '') FROM invitation "
                        + "WHERE tenant_id = " + t2 + " AND phone = '" + OLD_PHONE + "'"),
                "旧号邀请失效留痕");
        assertEquals(List.of("PENDING|"), queryStrings(
                "SELECT status || '|' || COALESCE(invalidate_reason, '') FROM invitation "
                        + "WHERE tenant_id = " + t2 + " AND phone = '" + NEW_PHONE + "'"),
                "新号邀请不受换号影响（保持 PENDING）");

        // 新身份认领旧号：邀请已 INVALIDATED → 消费不命中（consume 仅扫 PENDING）、零角色物化
        bindOk("o-claim", OLD_PHONE);
        long freshId = identityIdByPhone(OLD_PHONE);
        assertNotEquals(xId, freshId, "旧号此刻自由 → 新建身份");
        assertEquals(List.of("INVALIDATED|PHONE_CHANGED"), queryStrings(
                "SELECT status || '|' || COALESCE(invalidate_reason, '') FROM invitation "
                        + "WHERE tenant_id = " + t2 + " AND phone = '" + OLD_PHONE + "'"),
                "失效邀请不被消费（保持 INVALIDATED 非 CONSUMED）");
        assertEquals(0, countRows(
                "SELECT count(*) FROM role WHERE identity_id = " + freshId),
                "新认领者零角色物化");
    }

    // ---------------------------------------------------------------- 参数拒绝

    /** 同号 / 空白 / 缺字段 / 空 body → 400，零变化。 */
    @Test
    void sameOrBlankNewPhoneRejected() throws Exception {
        Map<String, Object> bound = bindOk("o-same", OLD_PHONE);
        String token = (String) bound.get("token");
        long xId = identityIdByPhone(OLD_PHONE);

        assertEquals(400, status(postAuth("/api/identity/phone", token,
                Map.of("newPhone", OLD_PHONE))), "同号应拒绝");
        assertEquals(400, status(postAuth("/api/identity/phone", token,
                Map.of("newPhone", " "))), "空白应拒绝");
        assertEquals(400, status(postAuth("/api/identity/phone", token,
                Map.of())), "缺字段应拒绝");
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        assertEquals(400, status(rest.exchange("/api/identity/phone", HttpMethod.POST,
                new HttpEntity<>(headers),
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "空 body 应拒绝");

        assertEquals(List.of(OLD_PHONE), queryStrings(
                "SELECT phone FROM identity WHERE id = " + xId), "拒绝须零变化");
    }

    // ---------------------------------------------------------------- 锁内重验

    /** MINIAPP 凭证已被解绑（会话仍有效——validate 不查凭证）→ 服务锁内重验拒绝 403，零变化。 */
    @Test
    void changePhoneRejectedWhenMiniappCredentialUnbound() throws Exception {
        Map<String, Object> bound = bindOk("o-unb", OLD_PHONE);
        String token = (String) bound.get("token");
        long xId = identityIdByPhone(OLD_PHONE);
        exec("UPDATE wechat_credential SET status = 'UNBOUND', unbound_at = now() "
                + "WHERE openid = 'o-unb'", "凭证先行解绑（T14 前素材 SQL 直构）");

        assertEquals(403, status(postAuth("/api/identity/phone", token,
                Map.of("newPhone", NEW_PHONE))), "无 active MINIAPP 凭证应拒绝（锁内重验）");
        assertEquals(List.of(OLD_PHONE), queryStrings(
                "SELECT phone FROM identity WHERE id = " + xId), "拒绝须零变化");
    }

    /**
     * 身份已 MERGED → 锁内重验拒绝（服务直调：MERGED 身份的既有会话在过滤器即 401，
     * HTTP 不可达——本检查是 §5 v3.1 对 T15 合并交错的防御，钉住「锁内重验身份状态」存在）。
     */
    @Test
    void mergedIdentityRejectedInServiceUnderLockProtocol() throws Exception {
        bindOk("o-mg2", OLD_PHONE);
        long xId = identityIdByPhone(OLD_PHONE);
        exec("UPDATE identity SET status = 'MERGED' WHERE id = " + xId, "身份先行合并（T15 前素材 SQL 直构）");

        PhoneChangeException denied = assertThrows(PhoneChangeException.class,
                () -> identityService.changePhoneOwn(xId, NEW_PHONE));
        assertTrue(denied.isForbidden(), "身份状态拒绝属前提面（403 语义）: " + denied.getMessage());
        assertEquals(List.of(OLD_PHONE + "|MERGED"), queryStrings(
                "SELECT phone || '|' || status FROM identity WHERE id = " + xId),
                "拒绝须零变化");
    }

    // ---------------------------------------------------------------- 并发：占用号竞态

    /**
     * 双身份并发换同一空号：恰一笔 200、一笔 400 占用拒绝——定位读都未见对方（READ
     * COMMITTED 未提交不可见），收口载体 = uk_identity_phone_active 唯一索引（第二笔
     * UPDATE 撞索引 → 占用拒绝），败者保持原号。
     */
    @Test
    void concurrentChangePhoneToSameFreeNumberExactlyOneWins() throws Exception {
        String tokenA = (String) bindOk("o-race-a", RACE_A_PHONE).get("token");
        String tokenB = (String) bindOk("o-race-b", RACE_B_PHONE).get("token");

        int threads = 2;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Integer> statuses = new CopyOnWriteArrayList<>();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                String token = i == 0 ? tokenA : tokenB;
                pool.submit(() -> {
                    try {
                        barrier.await(5, TimeUnit.SECONDS);
                        statuses.add(status(postAuth("/api/identity/phone", token,
                                Map.of("newPhone", RACE_TARGET_PHONE))));
                    } catch (Throwable t) {
                        unexpected.add(t);
                    }
                    return null;
                });
            }
        } finally {
            pool.shutdown();
            assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS), "并发换号应在时限内收口");
        }
        assertTrue(unexpected.isEmpty(), "不得出现未预期异常: " + unexpected);
        assertEquals(List.of(200, 400), statuses.stream().sorted().toList(),
                "恰一笔成功、一笔占用拒绝，实际: " + statuses);
        assertEquals(1, countRows(
                "SELECT count(*) FROM identity WHERE phone = '" + RACE_TARGET_PHONE
                        + "' AND status = 'ACTIVE'"),
                "目标号恰被一个 active 身份持有");
    }

    // ---------------------------------------------------------------- 并发：identity 锁交错

    /**
     * 交错回归（真实 PG）：持锁事务钉 identity 行 → changePhone 先排队（pg_locks 确认）
     * → 同 openid 重登（loginByCode 消费身份手机号 PENDING 邀请，D5②）后至排队
     * （awaitBackendsWaitingOnLocks(2)）→ 释放 → 锁队列 FIFO：changePhone 先得锁提交
     * （换号 + 旧号邀请失效）→ 重登读锁后新号、消费零、双 200 无死锁、旧 token 仍有效。
     * 钉死模板与 TenantGovernanceIT / LoginConfirmationIT 同款（T11 修复轮统一观测）。
     */
    @Test
    void changePhoneAndReloginInterleaveUnderIdentityLock() throws Exception {
        long adminId = bootstrapFirstAdmin();
        Map<String, Object> bound = bindOk("o-inter", OLD_PHONE);
        String oldToken = (String) bound.get("token");
        long xId = identityIdByPhone(OLD_PHONE);
        long t2 = tenantService.openTenant("仁和口腔", "dental", OWNER2_PHONE, adminId);
        long owner2Id = identityIdByPhone(OWNER2_PHONE);
        invitationService.generateFrontdesk(t2, OLD_PHONE, owner2Id);

        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LockTxn txn = holdIdentityLockUntilReleased(xId,
                "UPDATE identity SET phone = '" + OLD_PHONE + "' WHERE id = " + xId,
                locked, confirmed, release);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        // A：changePhone 先排队在 identity 行锁上
        List<Integer> changeStatuses = new CopyOnWriteArrayList<>();
        List<Throwable> changeFailures = new CopyOnWriteArrayList<>();
        Thread change = new Thread(() -> {
            try {
                changeStatuses.add(status(postAuth("/api/identity/phone", oldToken,
                        Map.of("newPhone", NEW_PHONE))));
            } catch (Throwable t) {
                changeFailures.add(t);
            }
        });
        change.start();
        assertTrue(confirmed.await(10, TimeUnit.SECONDS),
                "changePhone 未在 identity 行锁上排队——交错未固定");

        // B：同 openid 重登后至（凭证读不阻塞，随后排在 A 之后）
        List<Integer> loginStatuses = new CopyOnWriteArrayList<>();
        List<Throwable> loginFailures = new CopyOnWriteArrayList<>();
        Thread login = new Thread(() -> {
            try {
                loginStatuses.add(status(post("/api/auth/miniapp/session",
                        Map.of("code", "dev:openid:o-inter"))));
            } catch (Throwable t) {
                loginFailures.add(t);
            }
        });
        login.start();
        awaitBackendsWaitingOnLocks(2);

        release.countDown();
        change.join(10_000);
        login.join(10_000);
        assertTrue(txn.failures().isEmpty(), "持锁事务不得异常: " + txn.failures());
        assertTrue(changeFailures.isEmpty(), "换号线程不得异常: " + changeFailures);
        assertTrue(loginFailures.isEmpty(), "重登线程不得异常: " + loginFailures);
        assertEquals(List.of(200), changeStatuses, "换号应成功（先得锁，无死锁）");
        assertEquals(List.of(200), loginStatuses, "重登应成功（排队其后，无死锁）");

        // 终态：FIFO 语义下换号先提交——重登的邀请消费按锁后新号定位，零消费
        assertEquals(List.of(NEW_PHONE + "|ACTIVE"), queryStrings(
                "SELECT phone || '|' || status FROM identity WHERE id = " + xId));
        assertEquals(List.of("INVALIDATED|PHONE_CHANGED"), queryStrings(
                "SELECT status || '|' || COALESCE(invalidate_reason, '') FROM invitation "
                        + "WHERE tenant_id = " + t2 + " AND phone = '" + OLD_PHONE + "'"),
                "旧号邀请失效且不被迟到重登消费");
        assertEquals(0, countRows(
                "SELECT count(*) FROM role WHERE identity_id = " + xId
                        + " AND tenant_id = " + t2),
                "零角色物化（邀请未被消费①路径）");
        assertEquals(200, status(getAuth("/api/me", oldToken)), "旧 token 仍有效");
    }

    // ---------------------------------------------------------------- 交错钉死模板（TenantGovernanceIT 同款）

    /** 持锁交错事务（线程 + 异常收集）。 */
    private record LockTxn(Thread thread, List<Throwable> failures) {
    }

    /**
     * 持 identity 行锁直到释放：独立 JDBC 事务锁 identity 行 FOR UPDATE → updateSql
     * （真实 UPDATE 分配 xid）→ locked → 等待被测事务阻塞在本事务行锁上 → confirmed →
     * release 才提交——两个同步点把「A 先排队、B 后至」的交错钉死在持锁事务提交前。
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

    /** 等待 ≥expected 个非本测试进程后端正在等锁（pg_stat_activity；10s 超时显式失败）。 */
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
}
