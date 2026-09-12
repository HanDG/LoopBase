package com.loopbase.channel.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.LoginConfirmationService;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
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
 * 登录确认流 IT（计划 T6 验收，规格 §8/§8a v19.1）：成功路径 A 端到端（发起→
 * 待确认卡片→确认→轮询→换发→旧受限会话 401）、统一拒绝防枚举（四失败同文案同码）、
 * 限流 429 与回滚、四项等值（他身份凭证/服务号/已解绑/换绑均不放行且不计码错）、
 * 码错三次作废、并发确认唯一成功（pg_locks 两等待者钉死交错）、新发起替代旧尝试
 * （旧会话 401 收口）、小程序拒绝置 VOIDED、PC 取消幂等与归属、惰性过期、
 * complete 前置/重放边界、受限会话权限面与跨端独立、complete 持久绑定发起会话
 * （M1 修复 Astra P1：新尝试会话不得完成旧 CONFIRMED 尝试，NULL 绑定拒绝）、
 * status/cancel 同一绑定核对（M1 修复轮 2 Sol P1：在途旧会话不得读/取消新尝试，
 * 旧会话查自己旧尝试仍返回 VOIDED）。
 *
 * <p>Sol 复审回归（真实事务交错）：并发换发 CAS 门闩恰一笔（P1）、撤权并发换发锁内
 * 重验拒绝且不消费尝试（P1）、换绑后旧凭证签发会话不可确认新凭证事务（Spec P1）、
 * 换号并发发起锁内核对手机号统一拒绝（P2）、过期判定锚 = 执行时刻 clock_timestamp()
 * （修复轮 F6：排队跨过 expires_at 的语句以执行时刻拒绝）。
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

    @Autowired
    private LoginConfirmationService loginConfirmationService;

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

    // ---------------------------------- Sol 复审：交错钉死模板（同 MiniappAuthIT）

    /** 持锁交错事务（线程 + 异常收集）。 */
    private record LockTxn(Thread thread, List<Throwable> failures) {
    }

    /**
     * 持锁交错事务（MiniappAuthIT 模板移植）：独立 JDBC 事务执行 lockSql 取行锁
     * → updateSql（须为真实 UPDATE——分配 xid，纯 FOR UPDATE 不分配，等待者无从探测）→
     * latch（已持锁——被测调用的锁前读必见旧值）→ 等待 minWaiters 个被测事务阻塞在
     * 本事务行锁上（pg_locks：xid 等待 ∨ 同表 tuple 锁等待——并发多等待者呈等待链：
     * 首者持 tuple 锁等 xid，次者排队等前者的 tuple 锁，两种形态都计）→ commit
     * （此后被测事务的锁后重验必见新值）。阻塞即其锁前读已完成（读后才会发 CAS）。
     * 两个同步点把交错钉死；barrier 只在 HTTP 前不构成此证明（Sol P2）。
     */
    private LockTxn holdLockThen(String lockSql, String updateSql, String relation,
                                 long minWaiters, CountDownLatch locked) {
        return holdLockThen(lockSql, updateSql, relation, minWaiters, locked, 0L);
    }

    /**
     * commitDelayMillis 版：探测到全部等待者后、提交前的逗留时长（F6 回归）——
     * 逗留跨过 expires_at 等业务时刻，钉死被测语句以执行时刻判定（EPQ 重评估时
     * 逐次求值）。0 = 探测即提交（既有用例语义不变）。
     */
    private LockTxn holdLockThen(String lockSql, String updateSql, String relation,
                                 long minWaiters, CountDownLatch locked, long commitDelayMillis) {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> {
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.executeQuery(lockSql);
                    if (updateSql != null) {
                        st.executeUpdate(updateSql);
                    }
                    locked.countDown();
                    awaitNBlockedOnOurLock(st, relation, minWaiters);
                    if (commitDelayMillis > 0) {
                        Thread.sleep(commitDelayMillis);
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

    /**
     * grant 域 advisory 锁版本（T4 GRANT_DOMAIN_LOCK_KEY=920501 包外不可见，字面同步）：
     * 持锁 + updateSql（如撤权）+ latch → 等待被测事务排队进域（advisory 未授予行）→
     * commit。被测换发 complete 须在域内重验 active grant——本交错钉死「锁内置 REVOKED
     * 未提交时换发已在途」的窗口。
     */
    private LockTxn holdGrantDomainLockThen(String updateSql, CountDownLatch locked) {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> {
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.executeQuery("SELECT pg_advisory_xact_lock(920501)");
                    if (updateSql != null) {
                        st.executeUpdate(updateSql);
                    }
                    locked.countDown();
                    awaitGrantDomainWaiter(st);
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

    /** 等待 ≥minWaiters 个被测事务阻塞在本事务行锁上（xid 等待 ∨ 同表 tuple 锁等待链；
     * 50ms 轮询 / 10s 超时显式失败，不留假阳性窗口）。 */
    private static void awaitNBlockedOnOurLock(Statement st, String relation, long minWaiters)
            throws Exception {
        String sql = "SELECT count(DISTINCT l.pid) FROM pg_locks l"
                + " WHERE NOT l.granted AND l.pid <> pg_backend_pid()"
                + " AND ( (l.locktype = 'tuple' AND l.relation = '" + relation + "'::regclass)"
                + "    OR (l.locktype = 'transactionid' AND l.transactionid::text = txid_current()::text) )";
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
        throw new AssertionError(minWaiters + " 个被测事务 10s 内未阻塞在本事务锁上——交错未固定，"
                + "本测试不得以未确认的时序出结果");
    }

    /** 等待被测事务排队在 grant 域 advisory 锁（单键 bigint：classid=0, objid=920501）。 */
    private static void awaitGrantDomainWaiter(Statement st) throws Exception {
        String sql = "SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted"
                + " AND classid = 0 AND objid = 920501";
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
        throw new AssertionError("被测事务 10s 内未阻塞在 grant 域 advisory 锁上——交错未固定");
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

        // 4) 换绑：旧凭证 UNBOUND、新凭证 ACTIVE——会话 openid 冻结旧值，解析不到 active 凭证
        //    （发起时冻结的期望 id = 旧凭证；期望 id ≠ 任何可由会话 openid 解析出的凭证）
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) VALUES ("
                + a.identityId() + ", 'MINIAPP', 'o-t6-cred-new', 'ACTIVE')", "换绑后新凭证");
        assertEquals(400, status(confirm(code, a.miniappToken())), "换绑后旧会话 openid 解析不到 active 凭证");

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

    /** 并发确认同一事务（正码 ×2，交错钉死）：外部事务持确认行锁 → 两确认事务均已完成
     * 锁前读（PENDING）并阻塞在 CAS 上（pg_locks ≥2 transactionid 等待者——两事务都已
     * 读取 PENDING 的硬证明）→ 持锁提交 → CAS 串行化恰一笔 200。
     * 修复前实现也可能偶然通过 barrier 版（Sol P2）；本版以锁等待者探测钉死交错。 */
    @Test
    void concurrentConfirmSingleWinner() throws Exception {
        AdminReady admin = adminReady("13900010801", "o-t6-race");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String code = (String) initiation.get("confirmCode");

        CountDownLatch locked = new CountDownLatch(1);
        // updateSql 为语义空操作（fail_count 不变）：仅为给持锁事务分配真实 xid——
        // 纯 SELECT FOR UPDATE 无 xid，等待者无法以 transactionid 锁形式被探测
        LockTxn txn = holdLockThen(
                "SELECT status FROM login_confirmation WHERE pc_attempt_id = '" + attemptId
                        + "' FOR UPDATE",
                "UPDATE login_confirmation SET fail_count = fail_count WHERE pc_attempt_id = '"
                        + attemptId + "'",
                "login_confirmation", 2, locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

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
        txn.thread().join(15_000);
        for (Thread t : threads) {
            t.join(15_000);
        }
        assertTrue(txn.failures().isEmpty(), "持锁事务不得异常: " + txn.failures());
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

    /** 并发换发同一受限 token（8 路，Sol P1）：CAS 门闩恰一笔 200（败者 400 或
     * 过滤器 401），恰一条有效 PLATFORM_ADMIN PC 会话（修复前 64 并发 37 条）。 */
    @Test
    void concurrentCompleteSingleExchange() throws Exception {
        AdminReady admin = adminReady("13900011801", "o-t6-race2");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String restrictedToken = (String) initiation.get("token");
        assertEquals(200, status(confirm((String) initiation.get("confirmCode"), admin.miniappToken())));

        List<ResponseEntity<Map<String, Object>>> results = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        CyclicBarrier barrier = new CyclicBarrier(8);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Thread t = new Thread(() -> {
                try {
                    barrier.await(10, TimeUnit.SECONDS);
                    results.add(post("/api/auth/login-confirmation/complete",
                            Map.of("attemptId", attemptId), restrictedToken));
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
        assertEquals(8, results.size());

        long okCount = results.stream().filter(r -> status(r) == 200).count();
        assertEquals(1, okCount, "恰一笔换发成功: " + results.stream().map(r -> status(r)).toList());
        for (ResponseEntity<Map<String, Object>> r : results) {
            assertTrue(status(r) == 200 || status(r) == 400 || status(r) == 401,
                    "败者 400（CAS 0 行）或 401（胜者提交后过滤器见已撤销）: " + status(r));
        }
        long distinctTokens = results.stream().filter(r -> status(r) == 200)
                .map(r -> (String) r.getBody().get("token")).distinct().count();
        assertEquals(1, distinctTokens, "胜者 token 唯一");

        assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM session WHERE identity_id = "
                        + admin.identityId() + " AND kind = 'PLATFORM_ADMIN' AND channel = 'PC' "
                        + "AND revoked = false"),
                "恰一条有效 PC 全权会话（修复前 64 并发 37 条）");
        assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM admin_audit "
                + "WHERE op_code = 'LOGIN_CONFIRM_COMPLETED'"), "恰一条换发审计");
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
                other, SessionKind.PLATFORM, true, null, null, null, null, SessionChannel.PC, null)).token();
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

    // ------------------------------------------------- M1 修复（Astra P1）：持久绑定

    /**
     * 确认尝试与发起它的受限会话持久绑定：A 确认后发起 B——B 的受限会话完成 attemptId_A
     * 必须 400 且不签发全权会话（绑定不匹配）；A 自己的会话已在 B 发起时撤销（401）；
     * 绑定列 NULL（存量行形态）同样拒绝（fail-closed）；正向对照：C 会话完成自己绑定的
     * C 尝试 200。绑定以 DB 行核验（非 attemptId/内存推导）。
     */
    @Test
    void completeRequiresOriginatingRestrictedSession() throws Exception {
        AdminReady admin = adminReady("13900011501", "o-m1-bind");
        Map<String, Object> first = initiateOk(admin.phone());
        String attemptA = (String) first.get("attemptId");
        String tokenA = (String) first.get("token");
        assertEquals(200, status(confirm((String) first.get("confirmCode"), admin.miniappToken())));
        assertEquals("CONFIRMED", pollStatus(attemptA, tokenA).getBody().get("status"));

        // 发起 B：A 保持 CONFIRMED（发起只作废 PENDING），A 的受限会话被撤销，B 获新会话
        Map<String, Object> second = initiateOk(admin.phone());
        String attemptB = (String) second.get("attemptId");
        String tokenB = (String) second.get("token");
        assertEquals(List.of("CONFIRMED"), confirmationField(attemptA, "status"),
                "新发起不作废已确认尝试（语义保持）——须由绑定拒绝跨会话换发");

        // 核心反例（Astra P1）：B 的新受限会话完成已确认的旧尝试 A → 400，不签发全权会话
        assertEquals(400, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptA), tokenB)), "跨会话完成旧 CONFIRMED 尝试须拒绝");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM session WHERE identity_id = "
                + admin.identityId() + " AND kind = 'PLATFORM_ADMIN' AND channel = 'PC' "
                + "AND revoked = false"), "拒绝即不签发任何全权会话");

        // 绑定落库核验：A↔SA（已撤销行）、B↔SB（活行），SA ≠ SB——持久绑定，非内存状态
        String sessionA = queryStrings("SELECT id FROM session WHERE identity_id = "
                + admin.identityId() + " AND restricted AND revoked AND channel = 'PC'").get(0);
        String sessionB = queryStrings("SELECT id FROM session WHERE identity_id = "
                + admin.identityId() + " AND restricted AND NOT revoked AND channel = 'PC'").get(0);
        assertNotEquals(sessionA, sessionB, "A/B 各自受限会话行");
        assertEquals(List.of(sessionA), confirmationField(attemptA, "restricted_session_id::text"),
                "尝试 A 绑定其发起会话 SA");
        assertEquals(List.of(sessionB), confirmationField(attemptB, "restricted_session_id::text"),
                "尝试 B 绑定其发起会话 SB");

        // A 自己的会话已随 B 发起撤销 → 过滤器 401（非 400）
        assertEquals(401, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptA), tokenA)), "旧会话已被新发起撤销");

        // fail-closed：绑定 NULL（存量行形态）同样拒绝——不得以缺失绑定放行
        exec("UPDATE login_confirmation SET restricted_session_id = NULL "
                + "WHERE pc_attempt_id = '" + attemptB + "'", "模拟存量未绑定行");
        assertEquals(400, status(post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptB), tokenB)), "绑定缺失（NULL）须拒绝");

        // 正向对照：C 会话确认并完成自己绑定的 C 尝试 → 200 全权（恰一条，不因反例重复签发）
        Map<String, Object> third = initiateOk(admin.phone());
        String attemptC = (String) third.get("attemptId");
        assertEquals(200, status(confirm((String) third.get("confirmCode"), admin.miniappToken())));
        Map<String, Object> completed = post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptC), (String) third.get("token")).getBody();
        assertEquals("PLATFORM_ADMIN", completed.get("kind"));
        assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM session WHERE identity_id = "
                + admin.identityId() + " AND kind = 'PLATFORM_ADMIN' AND channel = 'PC' "
                + "AND revoked = false"), "恰一条 PC 全权会话（C 的合法完成）");
    }

    /**
     * M1 修复轮 2（Sol P1）：status/cancel 在途竞态——旧受限会话的请求在过滤器验证
     * （validate 快照读）后才执行，此时新尝试 B 已签出（绑定 SB）。身份级归属恒真，
     * 须由会话-尝试绑定核对拒绝。服务层直调以 A 的 session id 模拟「已通过过滤器、
     * 执行晚于 B 提交」的在途请求（过滤器注入 service 的正是该 id；HTTP 层慢速
     * body 交错不可测，服务层时序等价）。合法路径保持：A 会话查自己发起的旧尝试
     * 仍返回 VOIDED（PC 客户端收口依赖）；B 会话经 HTTP 轮询/取消 B 正常。
     */
    @Test
    void statusAndCancelRejectInFlightStaleSession() throws Exception {
        AdminReady admin = adminReady("13900011502", "o-m1-race");
        Map<String, Object> first = initiateOk(admin.phone());
        String attemptA = (String) first.get("attemptId");
        // A 认证时刻（过滤器 validate 通过）其受限会话为活行 SA
        String sessionA = queryStrings("SELECT id FROM session WHERE identity_id = "
                + admin.identityId() + " AND restricted AND NOT revoked AND channel = 'PC'").get(0);

        // 竞态后帧：发起 B——SA 被撤销、A 尝试作废（superseded）、B 绑定新会话 SB
        Map<String, Object> second = initiateOk(admin.phone());
        String attemptB = (String) second.get("attemptId");
        String tokenB = (String) second.get("token");
        assertEquals(List.of("VOIDED"), confirmationField(attemptA, "status"),
                "A 尝试被新发起作废（superseded）");

        // 在途 A 请求此刻执行（服务层直调，身份级归属恒真）：读/取消 B 须拒绝
        assertTrue(loginConfirmationService.statusOf(admin.identityId(),
                        Long.parseLong(sessionA), attemptB).isEmpty(),
                "A 会话的在途 status 不得读新尝试 B");
        assertFalse(loginConfirmationService.cancel(admin.identityId(),
                        Long.parseLong(sessionA), attemptB),
                "A 会话的在途 cancel 不得取消新尝试 B");
        assertEquals(List.of("PENDING"), confirmationField(attemptB, "status"),
                "B 不被在途 A 请求破坏（仍 PENDING）");

        // 合法路径保持：A 会话查自己发起的旧尝试 → VOIDED（T-C 收口语义的服务端对应）
        assertEquals("VOIDED", loginConfirmationService.statusOf(admin.identityId(),
                Long.parseLong(sessionA), attemptA).orElseThrow().status(),
                "旧会话查自己发起的旧尝试仍放行（返回作废态）");

        // 正向对照（HTTP）：B 会话轮询/取消自己绑定的 B 正常
        assertEquals("PENDING", pollStatus(attemptB, tokenB).getBody().get("status"));
        assertEquals(200, status(post("/api/auth/login-confirmation/cancel",
                Map.of("attemptId", attemptB), tokenB)));
        assertEquals(List.of("CANCELLED"), confirmationField(attemptB, "status"),
                "B 会话取消自己绑定的 B 正常");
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

    // --------------------------------------------------- Sol 复审回归（交错钉死）

    /** 换绑后旧凭证签发的小程序会话（openid 冻结旧值）不可确认冻结到新凭证的事务
     * （Sol Spec P1：确认须绑定调用会话的 openid，非「身份当前 active 凭证」）；
     * 新会话可确认，旧会话拒绝不计码错。 */
    @Test
    void staleSessionCannotConfirmAttemptFrozenToNewCredential() throws Exception {
        AdminReady admin = adminReady("13900011901", "o-t6-stale-old");
        // 换绑（SQL 模拟管理员裁决换绑结果）：旧凭证 UNBOUND + 新凭证 ACTIVE
        exec("UPDATE wechat_credential SET status = 'UNBOUND', unbound_at = now() "
                + "WHERE identity_id = " + admin.identityId() + " AND openid = 'o-t6-stale-old'",
                "解绑旧凭证");
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) VALUES ("
                + admin.identityId() + ", 'MINIAPP', 'o-t6-stale-new', 'ACTIVE')", "换绑新凭证");

        // 发起：期望凭证冻结为新凭证（发起时身份的 active 凭证）
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String code = (String) initiation.get("confirmCode");

        // 旧凭证签发的会话（openid 冻结旧值）持正码确认 → 400：openid 解析不到 active 凭证
        // （修复前：按身份解析 active 凭证 == 新凭证 == expected，旧会话可通过）
        assertEquals(400, status(confirm(code, admin.miniappToken())),
                "旧凭证签发的会话不可确认冻结到新凭证的事务");
        assertEquals(List.of("0"), confirmationField(attemptId, "fail_count::text"),
                "凭证不符不计码错");
        assertEquals(List.of("PENDING"), confirmationField(attemptId, "status"));

        // 新凭证登录的会话（openid 冻结新值）确认 → 200
        String freshToken = (String) post("/api/auth/miniapp/session",
                Map.of("code", "dev:openid:o-t6-stale-new"), null).getBody().get("token");
        assertEquals(200, status(confirm(code, freshToken)), "新会话可确认（openid 解析 == expected）");
        assertEquals(List.of("CONFIRMED"), confirmationField(attemptId, "status"));
    }

    /** 换号并发发起（Sol P2）：外部事务持身份行锁换号提交，并发用旧号发起——锁内重载
     * 核对手机号：统一 401 拒绝、零事务零受限会话零审计（修复前：沿用锁前定位继续建事务）。 */
    @Test
    void initiateRejectedWhenPhoneRenumberedUnderIdentityLock() throws Exception {
        AdminReady admin = adminReady("13900012001", "o-t6-renum");
        CountDownLatch locked = new CountDownLatch(1);
        LockTxn txn = holdLockThen(
                "SELECT status FROM identity WHERE id = " + admin.identityId() + " FOR UPDATE",
                "UPDATE identity SET phone = '13900012002' WHERE id = " + admin.identityId(),
                "identity", 1, locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        List<ResponseEntity<Map<String, Object>>> results = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread caller = new Thread(() -> {
            try {
                results.add(post("/api/auth/login/pc", Map.of("phone", admin.phone()), null));
            } catch (Throwable e) {
                failures.add(e);
            }
        });
        caller.start();
        txn.thread().join(15_000);
        caller.join(15_000);
        assertTrue(txn.failures().isEmpty(), "持锁事务不得异常: " + txn.failures());
        assertEquals(List.of(), failures, "被测调用线程无异常");

        assertEquals(1, results.size());
        assertEquals(401, status(results.get(0)), "旧号发起统一拒绝（锁内重载手机号核对）");
        assertEquals("login_failed", results.get(0).getBody().get("error"));
        assertEquals("13900012002", queryStrings("SELECT phone FROM identity WHERE id = "
                + admin.identityId()).get(0), "身份保持换号结果");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM login_confirmation "
                + "WHERE admin_identity_id = " + admin.identityId()), "零确认事务");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM session WHERE identity_id = "
                + admin.identityId() + " AND restricted = true"), "零受限会话");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM admin_audit "
                + "WHERE op_code LIKE 'LOGIN_CONFIRM%'"), "拒绝零审计");
    }

    /** 撤权并发换发（Sol P1）：外部事务持 grant 域 advisory 锁内置 REVOKED（未提交），
     * complete 排队进域后锁内重验 → 400、零全权会话、受限会话未被消费（仍可轮询）；
     * 重新授权后同一 CONFIRMED 事务仍可换发。 */
    @Test
    void completeRejectedWhenGrantRevokedUnderDomainLock() throws Exception {
        AdminReady admin = adminReady("13900012101", "o-t6-grant2");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String restrictedToken = (String) initiation.get("token");
        assertEquals(200, status(confirm((String) initiation.get("confirmCode"), admin.miniappToken())));

        CountDownLatch locked = new CountDownLatch(1);
        LockTxn txn = holdGrantDomainLockThen(
                "UPDATE platform_admin_grant SET status = 'REVOKED', revoked_at = now() "
                        + "WHERE grantee_identity_id = " + admin.identityId(), locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁撤权事务未就绪");

        List<ResponseEntity<Map<String, Object>>> results = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread caller = new Thread(() -> {
            try {
                results.add(post("/api/auth/login-confirmation/complete",
                        Map.of("attemptId", attemptId), restrictedToken));
            } catch (Throwable e) {
                failures.add(e);
            }
        });
        caller.start();
        txn.thread().join(15_000);
        caller.join(15_000);
        assertTrue(txn.failures().isEmpty(), "持锁事务不得异常: " + txn.failures());
        assertEquals(List.of(), failures, "被测调用线程无异常");

        assertEquals(1, results.size());
        assertEquals(400, status(results.get(0)), "撤权窗口内换发被拒（锁内重验 active grant）");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM session WHERE identity_id = "
                        + admin.identityId() + " AND kind = 'PLATFORM_ADMIN' AND channel = 'PC'"),
                "零 PC 全权管理员会话（bind 的小程序会话不计——kind 同为 PLATFORM_ADMIN）");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM admin_audit "
                + "WHERE op_code = 'LOGIN_CONFIRM_COMPLETED'"), "零换发审计");
        assertEquals("CONFIRMED", pollStatus(attemptId, restrictedToken).getBody().get("status"),
                "受限会话未被消费（换发门闩未动），仍可轮询");

        // 重新授权后同一 CONFIRMED 事务仍可换发（grant 失败路径不消费尝试）
        exec("UPDATE platform_admin_grant SET status = 'ACTIVE' WHERE grantee_identity_id = "
                + admin.identityId(), "重新授权");
        ResponseEntity<Map<String, Object>> completed = post("/api/auth/login-confirmation/complete",
                Map.of("attemptId", attemptId), restrictedToken);
        assertEquals(200, status(completed), "重新授权后换发成功: " + completed);
        assertEquals("PLATFORM_ADMIN", completed.getBody().get("kind"));
    }

    /** 判定锚 = 执行时刻（Sol 修复轮 F6，P3）：外部事务持确认行锁、探测到三个被测
     * 语句（正码 CONFIRMED CAS / 错码自增 / reject VOIDED CAS）均已阻塞后再逗留
     * 跨过 expires_at 才提交——READ COMMITTED 下三者经 EPQ 重评估 WHERE，过期
     * 谓词以 clock_timestamp()（执行时刻逐次求值）判定 → 全部拒绝：正码 400、错码
     * 400 且不计失败、reject false，事务保持 PENDING、fail_count 不动，随后惰性
     * EXPIRED。修复前（绑定参数冻结于语句发出时刻）：正码确认跨过期成功 CONFIRMED
     * （Sol 实测阻塞 6.462s 后 200）。 */
    @Test
    void expiryAnchorIsExecutionTimeNotStatementStart() throws Exception {
        AdminReady admin = adminReady("13900012201", "o-t6-anchor");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        String code = (String) initiation.get("confirmCode");
        String wrongCode = "000000".equals(code) ? "999999" : "000000";
        String restrictedToken = (String) initiation.get("token");

        // 过期缩至 4s；持锁事务探测到 3 个等待者后逗留 4.5s——提交必晚于 expires_at
        // （逗留起点 = 全部等待者已阻塞 ≥ 各语句发出时刻 > 缩短时刻，恒不等式成立）
        exec("UPDATE login_confirmation SET expires_at = now() + interval '4 seconds' "
                + "WHERE pc_attempt_id = '" + attemptId + "'", "缩短过期窗口");

        CountDownLatch locked = new CountDownLatch(1);
        LockTxn txn = holdLockThen(
                "SELECT status FROM login_confirmation WHERE pc_attempt_id = '" + attemptId
                        + "' FOR UPDATE",
                "UPDATE login_confirmation SET fail_count = fail_count WHERE pc_attempt_id = '"
                        + attemptId + "'",
                "login_confirmation", 3, locked, 4_500L);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        // 三个语句并发发出（锁前读均见 PENDING 未过期），全部阻塞在持锁者的行锁上
        List<ResponseEntity<Map<String, Object>>> correct = new CopyOnWriteArrayList<>();
        List<ResponseEntity<Map<String, Object>>> wrong = new CopyOnWriteArrayList<>();
        List<ResponseEntity<Map<String, Object>>> rejected = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        CyclicBarrier barrier = new CyclicBarrier(3);
        List<Thread> threads = new ArrayList<>();
        for (Runnable call : List.<Runnable>of(
                () -> correct.add(confirm(code, admin.miniappToken())),
                () -> wrong.add(confirm(wrongCode, admin.miniappToken())),
                () -> rejected.add(post("/api/auth/login-confirmation/reject", null,
                        admin.miniappToken())))) {
            Thread t = new Thread(() -> {
                try {
                    barrier.await(10, TimeUnit.SECONDS);
                    call.run();
                } catch (Throwable e) {
                    failures.add(e);
                }
            });
            t.start();
            threads.add(t);
        }
        txn.thread().join(20_000);
        for (Thread t : threads) {
            t.join(20_000);
        }
        assertTrue(txn.failures().isEmpty(), "持锁事务不得异常: " + txn.failures());
        assertEquals(List.of(), failures, "并发线程无异常");
        assertEquals(1, correct.size(), "正码确认恰一笔响应");
        assertEquals(1, wrong.size(), "错码确认恰一笔响应");
        assertEquals(1, rejected.size(), "拒绝恰一笔响应");

        assertEquals(400, status(correct.get(0)), "正码：执行时刻已过期 → 拒绝（修复前 200 CONFIRMED）");
        assertEquals(400, status(wrong.get(0)), "错码：执行时刻已过期 → 拒绝");
        assertEquals(200, status(rejected.get(0)), "拒绝端点 200（false 非错误）");
        assertEquals(Boolean.FALSE, rejected.get(0).getBody().get("rejected"),
                "执行时刻已过期 → 不可置 VOIDED");

        assertEquals(List.of("PENDING"), confirmationField(attemptId, "status"),
                "三个语句均未迁移状态");
        assertEquals(List.of("0"), confirmationField(attemptId, "fail_count::text"),
                "错码未计失败（执行时刻判定）");

        // 受限会话未被消费：轮询触达惰性 EXPIRED；审计只有发起与过期
        assertEquals("EXPIRED", pollStatus(attemptId, restrictedToken).getBody().get("status"),
                "过期由查询路径收口（非 VOIDED/CANCELLED/CONFIRMED）");
        assertEquals(List.of("LOGIN_CONFIRM_INITIATED", "LOGIN_CONFIRM_EXPIRED"), confirmAudits(),
                "零确认/拒绝审计");
    }

    // ------------------------------------ T9 Sol P1 同类面：过期受限会话不可换发

    /**
     * T9 Sol P1 同类面修复回归（complete 换发门闩与轮换撤销 CAS 同锚）：受限会话
     * 过期后不得 complete 换发全权会话——confirmation 行虽 CONFIRMED，门闩 CAS
     * 谓词须以执行时刻要求该受限会话未过期（expires_at > clock_timestamp()），
     * 0 行 → empty，且零副作用（不签全权会话、不误撤销受限会话行、不消费尝试）。
     * 服务层直调 = 「已通过过滤器、执行晚于过期」的时序等价。
     */
    @Test
    void expiredRestrictedSessionCannotComplete() throws Exception {
        AdminReady admin = adminReady("13900011601", "o-t9-exp");
        Map<String, Object> initiation = initiateOk(admin.phone());
        String attemptId = (String) initiation.get("attemptId");
        assertEquals(200, status(confirm((String) initiation.get("confirmCode"),
                admin.miniappToken())));
        String restrictedSessionId = queryStrings("SELECT id FROM session WHERE identity_id = "
                + admin.identityId() + " AND restricted AND NOT revoked AND channel = 'PC'").get(0);

        exec("UPDATE session SET expires_at = clock_timestamp() - interval '1 hour' WHERE id = "
                + restrictedSessionId, "受限会话在过滤器校验后过期");

        assertTrue(loginConfirmationService.complete(admin.identityId(),
                Long.parseLong(restrictedSessionId), attemptId).isEmpty(),
                "过期受限会话不得换发全权会话");
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM session WHERE identity_id = "
                + admin.identityId() + " AND kind = 'PLATFORM_ADMIN' AND channel = 'PC' "
                + "AND revoked = false"), "零全权会话签发");
        assertEquals(List.of("false"), queryStrings(
                "SELECT revoked::text FROM session WHERE id = " + restrictedSessionId),
                "门闩 CAS 命中 0 行：受限会话行不得被误撤销");
        assertEquals(List.of("CONFIRMED"), confirmationField(attemptId, "status"),
                "确认行未被消费");
    }
}
