package com.loopbase.channel.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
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
import org.springframework.http.ResponseEntity;

/**
 * 登录确认流 IT（计划 T6 验收，规格 §8/§8a v19.1）：成功路径 A 端到端（发起→
 * 待确认卡片→确认→轮询→换发→旧受限会话 401）、统一拒绝防枚举（四失败同文案同码）、
 * 限流 429 与回滚、四项等值（他身份凭证/服务号/已解绑/换绑均不放行且不计码错）、
 * 码错三次作废、并发确认唯一成功、新发起替代旧尝试（旧会话 401 收口）、
 * 小程序拒绝置 VOIDED、PC 取消幂等与归属、惰性过期、complete 前置/重放边界、
 * 受限会话权限面与跨端独立。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true 时执行（见 AbstractPostgresIT javadoc）。
 * code 经 FakeMiniappSessionExchange："dev:openid:xxx" 透出 openid=xxx。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase",
                "spring.datasource.password=loopbase"})
class LoginConfirmationIT extends AbstractPostgresIT {

    /** 统一拒绝文案（§8a 冻结，AuthController 同款）。 */
    private static final String REJECT_MESSAGE = "登录失败：请确认手机号正确且已完成小程序绑定";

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

    private ResponseEntity<Map<String, Object>> post(String path, Object body, String token) {
        return exchange(HttpMethod.POST, path, body, token);
    }

    private ResponseEntity<Map<String, Object>> get(String path, String token) {
        return exchange(HttpMethod.GET, path, null, token);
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

    private void insertActiveGrant(long identityId) throws SQLException {
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) VALUES ("
                + identityId + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')", "插入 active 管理员授权");
    }

    /** 管理员就绪：身份 + active grant + 小程序绑定（凭证）+ 小程序全权会话（grant → PLATFORM_ADMIN）。 */
    private record AdminReady(long identityId, String miniappToken, String phone) {
    }

    private AdminReady adminReady(String phone, String openidSuffix) throws SQLException {
        long identityId = insertActiveIdentity(phone);
        insertActiveGrant(identityId);
        ResponseEntity<Map<String, Object>> bound = post("/api/auth/miniapp/bind",
                Map.of("code", "dev:openid:" + openidSuffix, "phone", phone), null);
        assertEquals(200, status(bound), "绑定成功（预置身份认领）: " + bound);
        return new AdminReady(identityId, (String) bound.getBody().get("token"), phone);
    }

    /** PC 发起成功快捷方式：返回响应体（token/attemptId/confirmCode/...）。 */
    private Map<String, Object> initiateOk(String phone) {
        ResponseEntity<Map<String, Object>> response = post("/api/auth/login/pc",
                Map.of("phone", phone), null);
        assertEquals(200, status(response), "发起成功: " + response);
        return response.getBody();
    }

    /** 确认快捷方式（小程序全权会话）。 */
    private ResponseEntity<Map<String, Object>> confirm(String code, String miniappToken) {
        return post("/api/auth/login-confirmation/confirm", Map.of("code", code), miniappToken);
    }

    /** PC 状态轮询快捷方式（受限会话）。 */
    private ResponseEntity<Map<String, Object>> pollStatus(String attemptId, String restrictedToken) {
        return get("/api/auth/login-confirmation/status?attemptId=" + attemptId, restrictedToken);
    }

    private List<String> confirmationField(String attemptId, String field) throws SQLException {
        return queryStrings("SELECT " + field + " FROM login_confirmation WHERE pc_attempt_id = '"
                + attemptId + "'");
    }

    /** 登录确认相关审计（op_code 列表，按 id 升序）。 */
    private List<String> confirmAudits() throws SQLException {
        return queryStrings("SELECT op_code FROM admin_audit WHERE op_code LIKE 'LOGIN_CONFIRM%' "
                + "ORDER BY id");
    }

    private String oneAuditParams(String opCode) throws SQLException {
        return queryStrings("SELECT params_summary FROM admin_audit WHERE op_code = '" + opCode
                + "' ORDER BY id").get(0);
    }

    // -------------------------------------------------------------- 成功路径 A

    /** 端到端：发起（受限会话+码明文一次）→ 卡片 → 确认 → 轮询 CONFIRMED → 换发全权 → 旧受限会话 401。 */
    @Test
    void endToEndConfirmAndComplete() throws Exception {
        AdminReady admin = adminReady("13900010101", "o-t6-e2e");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String confirmCode = (String) initiation.get("confirmCode");
        String restrictedToken = (String) initiation.get("token");

        assertTrue(confirmCode.matches("\\d{6}"), "6 位数字确认码（含前导零）: " + confirmCode);
        assertTrue(((String) initiation.get("phoneTail")).equals("0101"), "尾号");
        assertEquals(43, attemptId.length(), "attemptId = 256 位 Base64URL（43 字符）");

        // 发起落库：PENDING、码只存哈希（64 hex）、冻结期望凭证；受限会话行存在
        assertEquals(List.of("PENDING"), confirmationField(attemptId, "status"));
        String codeHash = confirmationField(attemptId, "code_hash").get(0);
        assertEquals(64, codeHash.length(), "SHA-256 hex");
        assertNotEquals(confirmCode, codeHash, "明文码不入库");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + admin.identityId()
                        + " AND restricted = true AND revoked = false AND channel = 'PC'"),
                "受限平台会话（v19 唯一产生场景）");

        // 小程序全权会话读卡片：attemptId 归属 + 尾号
        Map<String, Object> card = get("/api/auth/login-confirmation/pending", admin.miniappToken()).getBody();
        assertEquals(attemptId, card.get("attemptId"));
        assertEquals("0101", card.get("phoneTail"));

        // 确认（正码）→ CONFIRMED + confirmed_at；码错不沾
        assertEquals(200, status(confirm(confirmCode, admin.miniappToken())), "正码确认成功");
        assertEquals(List.of("CONFIRMED"), confirmationField(attemptId, "status"));
        assertEquals(List.of("true"), confirmationField(attemptId, "confirmed_at IS NOT NULL::text"));

        // PC 轮询 → CONFIRMED；换发 → 全权会话；旧受限会话撤销（重放 401）
        assertEquals("CONFIRMED", pollStatus(attemptId, restrictedToken).getBody().get("status"));
        ResponseEntity<Map<String, Object>> completed = post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), restrictedToken);
        assertEquals(200, status(completed), "换发成功: " + completed);
        assertEquals("PLATFORM_ADMIN", completed.getBody().get("kind"));
        String fullToken = (String) completed.getBody().get("token");

        ResponseEntity<Map<String, Object>> me = get("/api/me", fullToken);
        assertEquals(200, status(me));
        assertEquals("PLATFORM_ADMIN", me.getBody().get("kind"));
        assertEquals(Boolean.FALSE, me.getBody().get("restricted"), "换发为全权会话");

        assertEquals(401, status(pollStatus(attemptId, restrictedToken)),
                "受限会话已撤销——旧轮询 401 收口");
        assertEquals(List.of("t"), queryStrings(
                "SELECT revoked FROM session WHERE identity_id = " + admin.identityId()
                        + " AND restricted = true"), "受限会话行 revoked=true");
        assertEquals(List.of("LOGIN_CONFIRM_INITIATED", "LOGIN_CONFIRM_CONFIRMED",
                "LOGIN_CONFIRM_COMPLETED"), confirmAudits(), "全流程审计恰三笔");
    }

    // ------------------------------------------------------- 统一拒绝与防枚举

    /** 四种失败（未注册 / 无 grant / 无凭证 / MERGED）同状态码同文案；零确认行零受限会话。 */
    @Test
    void unifiedRejectionPreventsEnumeration() throws Exception {
        // 1) 未注册手机号
        ResponseEntity<Map<String, Object>> unregistered = post("/api/auth/login/pc",
                Map.of("phone", "13000009999"), null);
        // 2) 身份存在 ACTIVE 已绑定小程序但无 grant
        long noGrant = insertActiveIdentity("13900010201");
        assertEquals(200, status(post("/api/auth/miniapp/bind",
                Map.of("code", "dev:openid:o-t6-nogrant", "phone", "13900010201"), null)),
                "无 grant 身份仍可正常绑定（拒绝只挡 PC 发起）");
        // 3) 身份存在 ACTIVE 有 grant 但无小程序凭证
        long noCredential = insertActiveIdentity("13900010301");
        insertActiveGrant(noCredential);
        // 4) 身份存在但 MERGED（锁前按 ACTIVE 定位即不中）
        exec("INSERT INTO identity (phone, status) VALUES ('13900010401', 'MERGED')",
                "插入 MERGED 身份");
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) VALUES ("
                + "(SELECT id FROM identity WHERE phone = '13900010401'), 'SYSTEM_BOOTSTRAP', 'ACTIVE')",
                "MERGED 身份的历史 grant");

        for (ResponseEntity<Map<String, Object>> rejected : List.of(
                unregistered,
                post("/api/auth/login/pc", Map.of("phone", "13900010201"), null),
                post("/api/auth/login/pc", Map.of("phone", "13900010301"), null),
                post("/api/auth/login/pc", Map.of("phone", "13900010401"), null))) {
            assertEquals(401, status(rejected), "统一 401");
            assertEquals("login_failed", rejected.getBody().get("error"));
            assertEquals(REJECT_MESSAGE, rejected.getBody().get("message"),
                    "三种失败与未注册同文案（防枚举）");
        }

        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM login_confirmation"),
                "零确认事务");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM session WHERE restricted = true"),
                "零受限会话");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM admin_audit WHERE op_code LIKE 'LOGIN_CONFIRM%'"),
                "拒绝不落登录确认审计（无信息泄露面）");
    }

    /** 限流：近 1 小时第 5 次发起 429；拒绝事务回滚（不建行、不撤旧会话）。 */
    @Test
    void hourlyAttemptLimit() throws Exception {
        AdminReady admin = adminReady("13900010501", "o-t6-limit");
        long credentialId = Long.parseLong(queryStrings(
                "SELECT id FROM wechat_credential WHERE identity_id = " + admin.identityId()).get(0));
        // 回填 4 笔 10 分钟前的历史尝试（VOIDED，仍在 1 小时窗内）
        exec("INSERT INTO login_confirmation (admin_identity_id, expected_wechat_credential_id, "
                        + "pc_attempt_id, code_hash, expires_at, fail_count, status, created_at) SELECT "
                        + admin.identityId() + ", " + credentialId + ", 'bf-' || g, 'hash', "
                        + "now() - interval '10 minutes', 0, 'VOIDED', now() - interval '10 minutes' "
                        + "FROM generate_series(1,4) g",
                "回填 4 笔窗口内历史尝试");

        Map<String, Object> fifth = initiateOk(admin.phone()); // 第 5 次 → 放行边界
        assertEquals(List.of("5"), queryStrings("SELECT count(*) FROM login_confirmation "
                + "WHERE admin_identity_id = " + admin.identityId()), "4 回填 + 1 新建");

        ResponseEntity<Map<String, Object>> sixth = post("/api/auth/login/pc",
                Map.of("phone", admin.phone()), null);
        assertEquals(429, status(sixth), "窗口内第 6 次 → 429");
        assertEquals("rate_limited", sixth.getBody().get("error"));

        // 拒绝事务回滚：第 6 笔未建行、未作废第 5 笔 PENDING、未撤销其受限会话
        assertEquals(List.of("5"), queryStrings("SELECT count(*) FROM login_confirmation "
                + "WHERE admin_identity_id = " + admin.identityId()), "429 不落新行");
        assertEquals(List.of("PENDING"), confirmationField((String) fifth.get("attemptId"), "status"));
        assertEquals(200, status(pollStatus((String) fifth.get("attemptId"),
                (String) fifth.get("token"))), "第 5 次的受限会话未被 429 事务撤销");
    }

    // ------------------------------------------------------------- 四项等值校验

    /** 凭证四项等值：他身份 / 服务号 / 已解绑 / 换绑均 400，事务保持 PENDING 且不计码错。 */
    @Test
    void confirmValidatesCredentialEquality() throws Exception {
        AdminReady a = adminReady("13900010601", "o-t6-cred-a");
        AdminReady b = adminReady("13900010602", "o-t6-cred-b");
        Map<String, Object> initiation = initiateOk(a.phone());
        String attemptId = (String) initiation.get("attemptId");
        String code = (String) initiation.get("confirmCode");

        // 1) 他身份小程序全权会话持 A 的正码：B 名下无待确认 → 400，A 事务不动
        assertEquals(400, status(confirm(code, b.miniappToken())), "他身份会话不可确认 A 的尝试");
        assertEquals(List.of("PENDING"), confirmationField(attemptId, "status"));

        // 2) 期望凭证被改为服务号应用（MINIAPP 解析为空）
        exec("UPDATE wechat_credential SET application = 'OFFICE_ACCOUNT' WHERE identity_id = "
                + a.identityId(), "凭证翻为服务号");
        assertEquals(400, status(confirm(code, a.miniappToken())), "服务号凭证不等值");
        exec("UPDATE wechat_credential SET application = 'MINIAPP' WHERE identity_id = "
                + a.identityId(), "翻回小程序（供后续子场景）");

        // 3) 期望凭证已解绑
        exec("UPDATE wechat_credential SET status = 'UNBOUND', unbound_at = now() WHERE identity_id = "
                + a.identityId(), "解绑旧凭证");
        assertEquals(400, status(confirm(code, a.miniappToken())), "已解绑凭证不等值");

        // 4) 换绑：旧凭证 UNBOUND、新凭证 ACTIVE——active 凭证 id ≠ 发起时冻结的期望 id
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) VALUES ("
                + a.identityId() + ", 'MINIAPP', 'o-t6-cred-new', 'ACTIVE')", "换绑后新凭证");
        assertEquals(400, status(confirm(code, a.miniappToken())), "换绑后新凭证 id 不等于冻结的期望 id");

        // 四类凭证不符均不计码错（码错才计）：fail_count 恒 0、仍 PENDING、未确认审计
        assertEquals(List.of("0"), confirmationField(attemptId, "fail_count::text"));
        assertEquals(List.of("PENDING"), confirmationField(attemptId, "status"));
        assertEquals(List.of("LOGIN_CONFIRM_INITIATED"), confirmAudits());
    }

    // ------------------------------------------------------------- 码错三次作废

    /** 码错两次计失败；第三次错码作废（审计 reason=code_fail_limit）；作废后正码也不可用。 */
    @Test
    void threeWrongCodesVoidAttempt() throws Exception {
        AdminReady admin = adminReady("13900010701", "o-t6-fail");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String code = (String) initiation.get("confirmCode");

        assertEquals(400, status(confirm("000000".equals(code) ? "999999" : "000000", admin.miniappToken())));
        assertEquals(List.of("1"), confirmationField(attemptId, "fail_count::text"));
        assertEquals(400, status(confirm("111111".equals(code) ? "999999" : "111111", admin.miniappToken())));
        assertEquals(List.of("2"), confirmationField(attemptId, "fail_count::text"));
        assertEquals(List.of("PENDING"), confirmationField(attemptId, "status"));

        assertEquals(400, status(confirm("222222".equals(code) ? "999999" : "222222", admin.miniappToken())),
                "第三次错码 → 400");
        assertEquals(List.of("VOIDED"), confirmationField(attemptId, "status"), "三次错码作废");
        assertTrue(oneAuditParams("LOGIN_CONFIRM_VOIDED").contains("code_fail_limit"), "作废审计带原因");

        assertEquals(400, status(confirm(code, admin.miniappToken())),
                "作废后正码也不可用（须重新走登录流程）");
        assertEquals(List.of("LOGIN_CONFIRM_INITIATED", "LOGIN_CONFIRM_VOIDED"), confirmAudits());
    }

    // ------------------------------------------------------------- 并发唯一成功

    /** 并发确认同一事务（正码 ×2）：恰一笔 200，败者 400；DB 恰一条 CONFIRMED 审计。 */
    @Test
    void concurrentConfirmSingleWinner() throws Exception {
        AdminReady admin = adminReady("13900010801", "o-t6-race");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String code = (String) initiation.get("confirmCode");

        List<ResponseEntity<Map<String, Object>>> results = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        CyclicBarrier barrier = new CyclicBarrier(2);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Thread t = new Thread(() -> {
                try {
                    barrier.await(10, TimeUnit.SECONDS);
                    results.add(confirm(code, admin.miniappToken()));
                } catch (Throwable e) {
                    failures.add(e);
                }
            });
            t.start();
            threads.add(t);
        }
        for (Thread t : threads) {
            t.join(15_000);
        }
        assertEquals(List.of(), failures, "并发线程无异常");

        assertEquals(2, results.size());
        long okCount = results.stream().filter(r -> status(r) == 200).count();
        long rejectedCount = results.stream().filter(r -> status(r) == 400).count();
        assertEquals(1, okCount, "恰一笔确认成功: " + results);
        assertEquals(1, rejectedCount, "并发败者 400");

        assertEquals(List.of("CONFIRMED"), confirmationField(attemptId, "status"));
        assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM admin_audit "
                + "WHERE op_code = 'LOGIN_CONFIRM_CONFIRMED'"), "恰一条确认审计");
    }

    // ------------------------------------------------------------- 新发起替代

    /** 新发起同一事务内：旧 PENDING → VOIDED（reason=superseded）、旧受限会话撤销（401）；旧码对新尝试是错码。 */
    @Test
    void newInitiationSupersedesOld() throws Exception {
        AdminReady admin = adminReady("13900010901", "o-t6-supersede");
        Map<String, Object> first = initiateOk(admin.phone());
        Map<String, Object> second = initiateOk(admin.phone());

        String oldAttemptId = (String) first.get("attemptId");
        String newAttemptId = (String) second.get("attemptId");
        assertNotEquals(oldAttemptId, newAttemptId, "每次发起独立 attemptId");

        // 旧尝试作废 + 审计；旧受限会话撤销 → 旧 PC 轮询 401 收口
        assertEquals(List.of("VOIDED"), confirmationField(oldAttemptId, "status"));
        assertTrue(oneAuditParams("LOGIN_CONFIRM_VOIDED").contains("superseded"), "作废原因 = 新发起替代");
        assertEquals(401, status(pollStatus(oldAttemptId, (String) first.get("token"))),
                "旧受限会话已撤销——旧 PC 401");
        assertEquals(401, status(get("/api/me", (String) first.get("token"))), "旧受限会话任何端点 401");

        // 同身份恰一个待确认事务：新尝试 PENDING、新受限会话可轮询
        assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM login_confirmation "
                + "WHERE admin_identity_id = " + admin.identityId() + " AND status = 'PENDING'"));
        assertEquals("PENDING", pollStatus(newAttemptId, (String) second.get("token")).getBody().get("status"));

        // 旧确认码对新尝试是错码：400（计失败不作废）；新码 200
        assertEquals(400, status(confirm((String) first.get("confirmCode"), admin.miniappToken())),
                "旧码对新尝试无效");
        assertEquals(List.of("1"), confirmationField(newAttemptId, "fail_count::text"), "旧码按错码计一次");
        assertEquals(200, status(confirm((String) second.get("confirmCode"), admin.miniappToken())),
                "新码确认成功");
    }

    // ------------------------------------------------------------- 小程序拒绝

    /** 拒绝：本人当前 PENDING → VOIDED + 审计；受限会话仍可轮询到终态；complete/再拒绝/正码确认均不可用。 */
    @Test
    void miniappRejectVoidsAttempt() throws Exception {
        AdminReady admin = adminReady("13900011001", "o-t6-reject");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String restrictedToken = (String) initiation.get("token");

        assertEquals(200, status(post("/api/auth/login-confirmation/reject", null, admin.miniappToken())));
        assertEquals(List.of("VOIDED"), confirmationField(attemptId, "status"), "拒绝即作废（v19.1）");
        assertEquals(List.of("LOGIN_CONFIRM_INITIATED", "LOGIN_CONFIRM_REJECTED"), confirmAudits());

        // 发起方受限会话未被撤销：可轮询到 VOIDED 终态（PC 等待页据此提示重新发起）
        assertEquals("VOIDED", pollStatus(attemptId, restrictedToken).getBody().get("status"));
        assertEquals(400, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), restrictedToken)), "作废后不可换发");
        assertEquals(200, status(post("/api/auth/login-confirmation/reject", null, admin.miniappToken())),
                "再拒绝 200（无迁移）");
        assertEquals(List.of("LOGIN_CONFIRM_INITIATED", "LOGIN_CONFIRM_REJECTED"), confirmAudits(),
                "再拒绝不产生第二条拒绝审计");
        assertEquals(400, status(confirm((String) initiation.get("confirmCode"), admin.miniappToken())),
                "作废后正码不可确认");
    }

    // ------------------------------------------------------------- PC 取消

    /** 取消：本人 PENDING → CANCELLED + 审计；幂等（再取消 false）；不归属 attemptId → false。 */
    @Test
    void pcCancelIsIdempotentAndOwnerScoped() throws Exception {
        AdminReady a = adminReady("13900011101", "o-t6-cancel-a");
        Map<String, Object> initiation = initiateOk(a.phone());
        String attemptId = (String) initiation.get("attemptId");
        String restrictedToken = (String) initiation.get("token");

        ResponseEntity<Map<String, Object>> cancelled = post("/api/auth/login-confirmation/cancel",
                Map.of("attemptId", attemptId), restrictedToken);
        assertEquals(200, status(cancelled));
        assertEquals(Boolean.TRUE, cancelled.getBody().get("cancelled"));
        assertEquals(List.of("CANCELLED"), confirmationField(attemptId, "status"));
        assertEquals(List.of("LOGIN_CONFIRM_INITIATED", "LOGIN_CONFIRM_CANCELLED"), confirmAudits());

        assertEquals(Boolean.FALSE, post("/api/auth/login-confirmation/cancel",
                Map.of("attemptId", attemptId), restrictedToken).getBody().get("cancelled"),
                "幂等：终态再取消 false");

        // 他身份受限会话取消 A 的 attemptId → false（归属校验，非 403/500）
        long other = insertActiveIdentity("13900011102");
        String otherRestricted = sessionService.issue(new SessionService.IssueSpec(
                other, SessionKind.PLATFORM, true, null, null, null, null, SessionChannel.PC)).token();
        assertEquals(Boolean.FALSE, post("/api/auth/login-confirmation/cancel",
                Map.of("attemptId", attemptId), otherRestricted).getBody().get("cancelled"),
                "不归属 attemptId → false");
        assertEquals(List.of("CANCELLED"), confirmationField(attemptId, "status"), "状态不被他身份迁移");
    }

    // ------------------------------------------------------------- 惰性过期

    /** 无后台任务：过期由查询路径收口——status 读 EXPIRED + 审计；确认/换发/卡片均不可用。 */
    @Test
    void lazyExpiryOnRead() throws Exception {
        AdminReady admin = adminReady("13900011201", "o-t6-expire");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String restrictedToken = (String) initiation.get("token");

        exec("UPDATE login_confirmation SET expires_at = now() - interval '1 minute' "
                + "WHERE pc_attempt_id = '" + attemptId + "'", "回拨过期时刻");

        assertEquals("EXPIRED", pollStatus(attemptId, restrictedToken).getBody().get("status"),
                "轮询触达即惰性置 EXPIRED");
        assertEquals(List.of("LOGIN_CONFIRM_INITIATED", "LOGIN_CONFIRM_EXPIRED"), confirmAudits());
        assertEquals(400, status(confirm((String) initiation.get("confirmCode"), admin.miniappToken())),
                "过期不可确认");
        assertEquals(400, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), restrictedToken)), "过期不可换发");
        assertNull(get("/api/auth/login-confirmation/pending", admin.miniappToken())
                .getBody().get("attemptId"), "过期后无待确认卡片");
    }

    // ------------------------------------------------------------- 换发边界

    /** complete：未确认 400；确认后换发全权并撤销受限会话；重放换发 → 旧受限会话 401。 */
    @Test
    void completeGuardsAndReplay() throws Exception {
        AdminReady admin = adminReady("13900011301", "o-t6-complete");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String restrictedToken = (String) initiation.get("token");

        assertEquals(400, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), restrictedToken)), "未确认不可换发");
        assertEquals(200, status(confirm((String) initiation.get("confirmCode"), admin.miniappToken())));

        Map<String, Object> completed = post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), restrictedToken).getBody();
        assertEquals("PLATFORM_ADMIN", completed.get("kind"));

        // 重放：受限会话已撤销 → 过滤器 401（非 400）
        assertEquals(401, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), restrictedToken)), "重放换发 → 401");
        assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM session WHERE identity_id = "
                        + admin.identityId() + " AND kind = 'PLATFORM_ADMIN' AND channel = 'PC' "
                        + "AND revoked = false"),
                "恰一条 PC 全权会话（不因重放重复签发）");
    }

    // --------------------------------------------------- 受限权限面与跨端独立

    /** 受限会话仅 status/cancel/complete（其余 403）；小程序全权会话仅 pending/confirm/reject；期间换会话不受影响。 */
    @Test
    void restrictedSurfaceAndCrossChannel() throws Exception {
        AdminReady admin = adminReady("13900011401", "o-t6-surface");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String restrictedToken = (String) initiation.get("token");
        String miniappToken = admin.miniappToken();

        // 受限会话：登录确认三端点可达；其余一切（含 me/renew/logout/pending/confirm/reject）403
        assertEquals(200, status(pollStatus(attemptId, restrictedToken)), "status 可达");
        assertEquals(400, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), restrictedToken)), "complete 可达（未确认 → 400）");
        assertEquals(200, status(post("/api/auth/login-confirmation/cancel",
                Map.of("attemptId", attemptId), restrictedToken)), "cancel 可达");
        for (Map.Entry<String, ResponseEntity<Map<String, Object>>> denied : Map.of(
                "me", get("/api/me", restrictedToken),
                "renew", post("/api/session/renew", null, restrictedToken),
                "logout", post("/api/session/logout", null, restrictedToken),
                "pending", get("/api/auth/login-confirmation/pending", restrictedToken),
                "confirm", confirm("000000", restrictedToken),
                "reject", post("/api/auth/login-confirmation/reject", null, restrictedToken)).entrySet()) {
            assertEquals(403, status(denied.getValue()), "受限会话 → " + denied.getKey() + " 403");
        }

        // 小程序全权会话：pending/confirm/reject 可达；受限专属三端点 403
        assertEquals(200, status(get("/api/auth/login-confirmation/pending", miniappToken)),
                "pending 可达");
        assertEquals(200, status(post("/api/auth/login-confirmation/reject", null, miniappToken)),
                "reject 可达");
        assertEquals(403, status(pollStatus(attemptId, miniappToken)), "小程序会话不可轮询");
        assertEquals(403, status(post("/api/auth/login-confirmation/cancel",
                Map.of("attemptId", attemptId), miniappToken)), "小程序会话不可取消");
        assertEquals(403, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), miniappToken)), "小程序会话不可换发");

        // 期间小程序登录通道不受影响：重登（NO_CHANGE）正常换会话
        assertEquals(200, status(post("/api/auth/miniapp/session",
                Map.of("code", "dev:openid:o-t6-surface"), null)), "受限窗口不干扰小程序登录");
    }
}
