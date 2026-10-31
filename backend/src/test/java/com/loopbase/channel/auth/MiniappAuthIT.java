package com.loopbase.channel.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.service.BindingService;
import com.loopbase.kernel.identity.service.UnboundException;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * 小程序会话与绑定流 IT（计划 T5 验收，规格 §3/§3a/§5/§6.1/§6.4/D2）：
 * 基础 FIRST_BIND + UNBOUND 引导、告警落账（D8 Logback 断言）与无 SMS、
 * 认领边界（无凭证身份预授予 grant / 角色）、角色在位仍先 PLATFORM（D2）、
 * grant 优先 PLATFORM_ADMIN、NO_CHANGE 重登不带手机号语义、
 * REPLACE / OPENID_CONFLICT 统一 400（不泄露类别）、MERGED 防御、
 * 两种并发绑定（同 openid / 同身份）一笔成功、邀请消费三态（§6.1）。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true 时执行（见 AbstractPostgresIT javadoc）。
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
class MiniappAuthIT extends AbstractPostgresIT {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private BindingService bindingService;

    // ---------------------------------------------------------------- helpers

    /**
     * 持锁交错事务：独立 JDBC 事务内锁 identity 行 → 执行 updateSql → latch #1（已持锁——
     * 保证服务调用的锁前读必见旧值）→ 第二同步点：确认被测事务已阻塞在本事务行锁上
     * （其锁前读已完成、正等 FOR UPDATE）→ commit（此后锁后重验必见新值）。
     * 两个同步点把交错钉死；固定 sleep 不构成此证明——睡眠窗口滑过则提交先于被测读，
     * 父提交旧实现也会直接读到新值通过（Sol 复验 P1：假阳性窗口）。
     */
    private record LockTxn(Thread thread, List<Throwable> failures) {
    }

    private LockTxn holdIdentityLockThen(long identityId, String updateSql, CountDownLatch locked) {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        Thread t = new Thread(() -> {
            try (Connection conn = openConnection()) {
                conn.setAutoCommit(false);
                try (Statement st = conn.createStatement()) {
                    st.executeQuery("SELECT status FROM identity WHERE id = " + identityId + " FOR UPDATE");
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
     * 第二同步点：等待「有事务正在等待本事务 xid」——被测调用已完成锁前读取、阻塞在行锁上
     * （PG 行锁等待在 pg_locks 呈现为对本事务 transactionid 的未授予锁请求）。
     * 未见等待者绝不提交（交错未固定，测试不得出结果）；10s 超时显式失败，不留假阳性窗口。
     */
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

    private ResponseEntity<Map<String, Object>> post(String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        HttpEntity<Object> entity = body == null ? new HttpEntity<>(headers) : new HttpEntity<>(body, headers);
        return rest.exchange(path, HttpMethod.POST, entity,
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

    /** 绑定成功快捷方式：返回响应体。 */
    private Map<String, Object> bindOk(String openid, String phone) {
        return okBody(post("/api/auth/miniapp/bind", Map.of("code", "dev:openid:" + openid, "phone", phone)));
    }

    /** 挂上 ListAppender 捕获 PlatformAlerts 日志行。 */
    private static ListAppender<ILoggingEvent> attachAlertsAppender() {
        Logger alerts = (Logger) LoggerFactory.getLogger("PlatformAlerts");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        alerts.addAppender(appender);
        return appender;
    }

    private static void detachAlertsAppender(ListAppender<ILoggingEvent> appender) {
        ((Logger) LoggerFactory.getLogger("PlatformAlerts")).detachAppender(appender);
        appender.stop();
    }

    private static List<String> warnMessages(ListAppender<ILoggingEvent> appender) {
        return appender.list.stream()
                .filter(e -> e.getLevel() == Level.WARN)
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
    }

    // ------------------------------------------------------------ 基础绑定与登录

    /** 基础流：FIRST_BIND 成功（PLATFORM + 告警）、session 端点换会话、未绑定 403 UNBOUND。 */
    @Test
    void firstBindThenSessionAndUnboundGuide() throws Exception {
        // 未绑定微信先打 session → 403 UNBOUND 引导进绑定流
        ResponseEntity<Map<String, Object>> unbound =
                post("/api/auth/miniapp/session", Map.of("code", "dev:openid:o-new"));
        assertEquals(403, status(unbound), "未绑定 → 403");
        assertEquals("UNBOUND", unbound.getBody().get("error"));

        ListAppender<ILoggingEvent> alerts = attachAlertsAppender();
        Map<String, Object> bound;
        try {
            bound = bindOk("o-new", "13800001001");
        } finally {
            detachAlertsAppender(alerts);
        }

        assertEquals("PLATFORM", bound.get("kind"), "无 grant 无角色 → 平台会话（D2）");
        assertEquals(false, bound.get("restricted"));
        assertTrue(((String) bound.get("token")).length() > 0, "签发明文 token（仅此一次返回）");
        assertEquals(List.of(), ((List<?>) bound.get("merchants")), "无角色 → merchants 空");

        // 凭证落库：ACTIVE、MINIAPP、openid 冻结
        long identityId = identityIdByPhone("13800001001");
        assertEquals(List.of("MINIAPP|o-new|ACTIVE"), queryStrings(
                "SELECT application || '|' || openid || '|' || status FROM wechat_credential "
                        + "WHERE identity_id = " + identityId));
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + identityId
                        + " AND kind = 'PLATFORM' AND channel = 'MINIAPP' AND revoked = false"));

        // FIRST_BIND retains the audit identity and masked phone, never raw credentials.
        assertEquals(1, warnMessages(alerts).size(), "FIRST_BIND 恰一条 WARN 告警");
        String alertLine = warnMessages(alerts).get(0);
        assertTrue(alertLine.contains("event=first_bind_completed"), alertLine);
        assertTrue(alertLine.contains("identityId=" + identityId), alertLine);
        assertTrue(alertLine.contains("phoneTail=****1001"), alertLine);
        assertFalse(alertLine.contains("13800001001"), alertLine);
        assertFalse(alertLine.contains("o-new"), alertLine);

        // 已绑定微信打 session → 200 换新会话；NO_CHANGE 重登不触发新告警
        ListAppender<ILoggingEvent> reloginAlerts = attachAlertsAppender();
        Map<String, Object> session;
        try {
            session = okBody(post("/api/auth/miniapp/session", Map.of("code", "dev:openid:o-new")));
        } finally {
            detachAlertsAppender(reloginAlerts);
        }
        assertEquals("PLATFORM", session.get("kind"));
        assertEquals(0, warnMessages(reloginAlerts).size(), "重登不再告警（仅 FIRST_BIND 告警）");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = " + identityId),
                "重登凭证零变化（不新增不重写）");
    }

    // ------------------------------------------------------------ 认领边界（§3a）

    /** 认领边界：无凭证身份的预授予 grant 被首次填写该手机号者认领 → 直接 PLATFORM_ADMIN。 */
    @Test
    void claimingPrestinedGrantYieldsPlatformAdmin() throws Exception {
        exec("INSERT INTO identity (phone, status) VALUES ('13900008000', 'ACTIVE')",
                "插入管理员身份（grant 授予人）");
        long admin = identityIdByPhone("13900008000");
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) VALUES ("
                + admin + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')", "管理员 grant");
        exec("INSERT INTO identity (phone, status) VALUES ('13800002001', 'ACTIVE')",
                "无凭证身份（被认领目标）");
        long target = identityIdByPhone("13800002001");
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, "
                        + "grantor_identity_id, status) VALUES ("
                        + target + ", 'NATURAL_IDENTITY', " + admin + ", 'ACTIVE')",
                "对无凭证身份预授予 grant");

        // 首次填写该手机号的微信认领：bind 成功且直接 PLATFORM_ADMIN（认领 grant）
        Map<String, Object> bound = bindOk("o-claim-grant", "13800002001");
        assertEquals("PLATFORM_ADMIN", bound.get("kind"),
                "认领预授予 grant → 会话直接平台管理员级（D2：有 active grant）");
        assertEquals(List.of("MINIAPP|o-claim-grant|ACTIVE"), queryStrings(
                "SELECT application || '|' || openid || '|' || status FROM wechat_credential "
                        + "WHERE identity_id = " + target),
                "认领即完成绑定（同一身份，无新身份产生）");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13800002001'"),
                "认领复用预授予时的无凭证身份（§3a 诚实声明信任首次填写者）");
    }

    /** 认领边界：无凭证身份的预授予商户角色（老板）被首次填写该手机号者认领 → PLATFORM + merchants 含租户。 */
    @Test
    void claimingPrestinedOwnerRoleYieldsPlatformSessionWithMerchant() throws Exception {
        exec("INSERT INTO identity (phone, status) VALUES ('13800002002', 'ACTIVE')",
                "无凭证身份（被认领目标）");
        long target = identityIdByPhone("13800002002");
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('认领诊所', 'DENTAL', 'ACTIVE')",
                "插入租户");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + target + ", 1, 'OWNER', 'ACTIVE')", "预授予老板角色（管理员直接物化，D17）");

        Map<String, Object> bound = bindOk("o-claim-owner", "13800002002");
        assertEquals("PLATFORM", bound.get("kind"),
                "角色在位仍先 PLATFORM——TENANT 只能经 select-tenant（D2，T9）");
        List<?> merchants = (List<?>) bound.get("merchants");
        assertEquals(1, merchants.size(), "认领的老板角色出现在 merchants 概要");
        Map<?, String> merchant = (Map<?, String>) merchants.get(0);
        assertTrue(merchant.get("tenantName").equals("认领诊所"), String.valueOf(merchant));
        assertEquals("OWNER", merchant.get("roleType"));
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = " + target
                        + " AND openid = 'o-claim-owner' AND status = 'ACTIVE'"),
                "认领即完成绑定（凭证落位）");
    }

    // ------------------------------------------------------------ D2 会话签发序

    /** D2：grant 优先于角色——既有 OWNER 角色 + active grant → PLATFORM_ADMIN（merchants 仍返回）。 */
    @Test
    void grantTakesPrecedenceOverRolesForSessionKind() throws Exception {
        exec("INSERT INTO identity (phone, status) VALUES ('13800003001', 'ACTIVE')");
        long identityId = identityIdByPhone("13800003001");
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('租户A', 'DENTAL', 'ACTIVE')");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + identityId + ", 1, 'OWNER', 'ACTIVE')");
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) VALUES ("
                + identityId + ", 'SYSTEM_BOOTSTRAP', 'ACTIVE')");

        Map<String, Object> bound = bindOk("o-admin-owner", "13800003001");
        assertEquals("PLATFORM_ADMIN", bound.get("kind"), "有 active grant → PLATFORM_ADMIN（grant 优先）");
        assertEquals(1, ((List<?>) bound.get("merchants")).size(),
                "merchants 概要与 kind 无关，照常返回");

        // 登录路径同样 PLATFORM_ADMIN
        Map<String, Object> session =
                okBody(post("/api/auth/miniapp/session", Map.of("code", "dev:openid:o-admin-owner")));
        assertEquals("PLATFORM_ADMIN", session.get("kind"));
    }

    // ------------------------------------------------------------ 分类拒绝（§5）

    /** REPLACE：新 openid 声明已绑定手机号 → 统一 400，凭证零变化、不签发会话。 */
    @Test
    void replaceRejectedWithNoCredentialChange() throws Exception {
        bindOk("o-first", "13800004001");
        long identityId = identityIdByPhone("13800004001");

        ResponseEntity<Map<String, Object>> rejected =
                post("/api/auth/miniapp/bind", Map.of("code", "dev:openid:o-second", "phone", "13800004001"));
        assertEquals(400, status(rejected), "换绑 = REPLACE → v1 拒绝转裁决");
        assertEquals("绑定未完成，请联系平台管理员", rejected.getBody().get("message"));
        assertEquals("bind_rejected", rejected.getBody().get("error"));

        assertEquals(List.of("o-first"), queryStrings(
                "SELECT openid FROM wechat_credential WHERE identity_id = " + identityId),
                "原凭证原样（REPLACE 零变化）");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE openid = 'o-second'"),
                "被拒 openid 不落库");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + identityId),
                "拒绝不签发会话（仅首绑那笔）");
    }

    /** OPENID_CONFLICT：openid 已属他身份 + 新手机号 → 与 REPLACE 同响应形态（不泄露类别）。 */
    @Test
    void openidConflictSameShapeAsReplace() throws Exception {
        bindOk("o-shared", "13800005001");

        ResponseEntity<Map<String, Object>> conflict =
                post("/api/auth/miniapp/bind", Map.of("code", "dev:openid:o-shared", "phone", "13800005002"));
        assertEquals(400, status(conflict), "openid 属他身份 → OPENID_CONFLICT 拒绝");
        assertEquals("绑定未完成，请联系平台管理员", conflict.getBody().get("message"),
                "与 REPLACE 同文案——对外不区分类别");
        assertEquals("bind_rejected", conflict.getBody().get("error"));

        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13800005002'"),
                "冲突身份不建档（事务回滚）");
        assertEquals(List.of("13800005001"), queryStrings(
                "SELECT phone FROM identity WHERE id = (SELECT identity_id FROM wechat_credential "
                        + "WHERE openid = 'o-shared')"),
                "openid 仍属原身份");
    }

    /** MERGED 防御：MERGED 身份行存在时 bind 拒绝（服务层防御——v1 手机号路径结构性不可达）。 */
    @Test
    void mergedIdentityRejectedByServiceDefense() throws Exception {
        exec("INSERT INTO identity (phone, status) VALUES ('13800006001', 'MERGED')",
                "插入 MERGED 留痕身份（v1 正常路径不定位，防御层用）");
        long merged = identityIdByPhone("13800006001");

        // 服务层直调构造 MERGED 交错：绑定请求定位到该行（locateOrCreate 口径排除 MERGED——
        // 正常不可能返回该行；此处经 SQL 把行改为 ACTIVE 定位后、锁前再改回 MERGED 模拟交错不可行，
        // 改由 classify 单测覆盖（BindingServiceClassifyTest.mergedIdentityTakesPrecedence）。
        // IT 侧覆盖可达面：MERGED 身份既有 active 凭证（历史遗留形态）→ session 登录拒绝。
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) VALUES ("
                + merged + ", 'MINIAPP', 'o-merged', 'ACTIVE')", "MERGED 身份的历史凭证");
        assertEquals(403, status(post("/api/auth/miniapp/session",
                Map.of("code", "dev:openid:o-merged"))), "MERGED 身份不可登录");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + merged),
                "MERGED 身份零会话签发");
    }

    // ------------------------------------------------------------ 并发收口

    /** 并发①：两身份同手机号（同 openid 不同身份交错不可达——同号两微信并发 FIRST_BIND）。 */
    @Test
    void concurrentSamePhoneTwoOpenidsExactlyOneCommits() throws Exception {
        int threads = 2;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Integer> statuses = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final String openid = i == 0 ? "o-race-a" : "o-race-b";
            Thread t = new Thread(() -> {
                try {
                    barrier.await(5, TimeUnit.SECONDS);
                    statuses.add(status(post("/api/auth/miniapp/bind",
                            Map.of("code", "dev:openid:" + openid, "phone", "13800007001"))));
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
        assertTrue(failures.isEmpty(), "并发绑定不得抛未处理异常: " + failures);
        assertEquals(2, statuses.size());
        assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "恰一笔成功");
        int loser = statuses.stream().filter(s -> s != 200).findFirst().orElseThrow();
        assertTrue(loser == 400 || loser == 409,
                "败笔收口形态 ∈ {400 分类拒绝（锁内看见对方凭证）, 409 索引冲突}，实际 " + loser);

        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '13800007001'"),
                "同号建档归一（uk_identity_phone_active）");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = "
                        + "(SELECT id FROM identity WHERE phone = '13800007001')"),
                "归一身份恰一条 active 凭证——另一笔 openid 被拒（REPLACE/冲突），不留半绑定");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = "
                        + "(SELECT id FROM identity WHERE phone = '13800007001')"),
                "恰一笔会话（胜者）");
    }

    /** 并发②：两身份（不同手机号）并发认领同一 openid → uk_credential_app_openid_active 收口，恰一笔成功。 */
    @Test
    void concurrentSameOpenidTwoPhonesExactlyOneCommits() throws Exception {
        int threads = 2;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Integer> statuses = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final String phone = i == 0 ? "13800007101" : "13800007102";
            Thread t = new Thread(() -> {
                try {
                    barrier.await(5, TimeUnit.SECONDS);
                    statuses.add(status(post("/api/auth/miniapp/bind",
                            Map.of("code", "dev:openid:o-race-shared", "phone", phone))));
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
        assertTrue(failures.isEmpty(), "并发绑定不得抛未处理异常: " + failures);
        assertEquals(2, statuses.size());
        assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "恰一笔成功");
        int loser = statuses.stream().filter(s -> s != 200).findFirst().orElseThrow();
        assertTrue(loser == 400 || loser == 409,
                "败笔收口形态 ∈ {400 分类拒绝, 409 索引冲突}，实际 " + loser);

        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE openid = 'o-race-shared' "
                        + "AND status = 'ACTIVE'"),
                "(应用, openid) active 唯一——恰一条 active 凭证");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = (SELECT identity_id "
                        + "FROM wechat_credential WHERE openid = 'o-race-shared')"),
                "胜者恰一笔会话；败者身份零凭证零会话（回滚干净）");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone IN ('13800007101', '13800007102')"),
                "败者事务整体回滚（含建档归一）——两手机号只留胜者一行身份，无半绑定");
    }

    /** 并发③：同一身份两 openid（手机号同号归一后同身份并发）：一笔成功、另一笔拒绝。 */
    @Test
    void concurrentSameIdentityTwoOpenidsExactlyOneCredential() throws Exception {
        // 同手机号两笔并发在用例①已覆盖同身份路径（归一后双方锁同一 identity 行，
        // 锁内分类必见对方凭证——本用例补充确定性版本：先绑定后，第二条同身份请求被 REPLACE 拒）。
        bindOk("o-solo-a", "13800007002");
        long identityId = identityIdByPhone("13800007002");
        assertEquals(400, status(post("/api/auth/miniapp/bind",
                Map.of("code", "dev:openid:o-solo-b", "phone", "13800007002"))),
                "同身份第二 openid → REPLACE 拒绝（确定性版本）");
        assertEquals(List.of("o-solo-a"), queryStrings(
                "SELECT openid FROM wechat_credential WHERE identity_id = " + identityId));
    }

    // ------------------------------------------------------------ 邀请消费（§6.1）

    /** 邀请三态：FIRST_BIND 物化 / 幂等跳过 / ROLE_CONFLICT 作废 + NO_CHANGE 重登按身份手机号消费。 */
    @Test
    void invitationConsumptionThreeStates() throws Exception {
        exec("INSERT INTO identity (phone, status) VALUES ('13900008100', 'ACTIVE')",
                "邀请创建人（T8 前测试直造行）");
        long creator = identityIdByPhone("13900008100");
        exec("INSERT INTO tenant (name, business_type, status) VALUES ('邀请租户', 'DENTAL', 'ACTIVE')");
        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                        + "VALUES (1, '13800008101', 'FRONTDESK', 'PENDING', " + creator + ")",
                "PENDING 前台邀请（按声明手机号 13800008101）");

        // ①FIRST_BIND 物化：首次填写该手机号者认领邀请 → role 行 + 邀请 CONSUMED
        Map<String, Object> bound = bindOk("o-invited", "13800008101");
        long invited = identityIdByPhone("13800008101");
        assertEquals(List.of("FRONTDESK|ACTIVE|CONSUMED|" + invited), queryStrings(
                "SELECT r.role_type || '|' || r.status || '|' || i.status || '|' || i.consumed_by_identity_id "
                        + "FROM role r JOIN invitation i ON i.consumed_by_identity_id = r.identity_id "
                        + "AND r.tenant_id = i.tenant_id AND r.role_type = i.role_type"),
                "邀请消费物化 FRONTDESK 角色行 + 邀请置 CONSUMED（消费人 = 认领身份）");
        List<?> merchants = (List<?>) bound.get("merchants");
        assertEquals(1, merchants.size(), "物化的角色进入 merchants 概要");

        // ②幂等：同身份再领同角色邀请 → 不新增角色行
        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                + "VALUES (1, '13800008101', 'FRONTDESK', 'PENDING', " + creator + ")");
        assertEquals(200, status(post("/api/auth/miniapp/session",
                Map.of("code", "dev:openid:o-invited"))), "NO_CHANGE 重登成功");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM role WHERE identity_id = " + invited
                        + " AND role_type = 'FRONTDESK' AND status = 'ACTIVE'"),
                "已有 active 同角色行 → 幂等（不新增）");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM invitation WHERE status = 'PENDING' AND phone = '13800008101'"),
                "重登按身份手机号消费 PENDING 邀请（D5②重新入职路径）");

        // ③ROLE_CONFLICT：同租户已有 active 老板 + 前台邀请 → 角色不产生、邀请作废、绑定继续
        exec("INSERT INTO identity (phone, status) VALUES ('13800008102', 'ACTIVE')");
        long ownerIdentity = identityIdByPhone("13800008102");
        exec("INSERT INTO role (identity_id, tenant_id, role_type, status) VALUES ("
                + ownerIdentity + ", 1, 'OWNER', 'ACTIVE')", "该身份已是本租户老板");
        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                + "VALUES (1, '13800008102', 'FRONTDESK', 'PENDING', " + creator + ")");
        Map<String, Object> conflicted = bindOk("o-owner-new-wechat", "13800008102");
        assertEquals("PLATFORM", conflicted.get("kind"), "冲突不阻塞绑定——会话照常签发");
        assertEquals(List.of("ROLE_CONFLICT|INVALIDATED"), queryStrings(
                "SELECT invalidate_reason || '|' || status FROM invitation "
                        + "WHERE phone = '13800008102'"),
                "老板/前台互斥 → 邀请 INVALIDATED(ROLE_CONFLICT)");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM role WHERE identity_id = " + ownerIdentity
                        + " AND role_type = 'FRONTDESK'"),
                "冲突角色不产生");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = " + ownerIdentity),
                "绑定本身继续（邀请是旁路钩子，不阻塞绑定）");
    }

    // ------------------------------------------------------------ 输入面

    /** 请求面：blank code / blank phone → 400；畸形 JSON → 400（GlobalExceptionHandler）。 */
    @Test
    void blankFieldsAndMalformedBodyRejected() {
        assertEquals(400, status(post("/api/auth/miniapp/session", Map.of("code", " "))));
        assertEquals(400, status(post("/api/auth/miniapp/bind", Map.of("code", "dev:openid:o-x", "phone", ""))));
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        assertEquals(400, status(rest.exchange("/api/auth/miniapp/bind", HttpMethod.POST,
                new HttpEntity<>("not-json", jsonHeaders),
                new ParameterizedTypeReference<Map<String, Object>>() {
                })), "畸形 JSON → 400 不落 500");
    }

    // -------------------------------------------- Sol 复审 P1 回归：锁后重验

    /**
     * 复审 P1 交错一：持锁事务将凭证置 UNBOUND 并提交，并发 session 请求锁前读到旧 ACTIVE——
     * 修复前等锁拿到后仍用锁前状态签发（credential=UNBOUND 但新增 session）。
     * 修复后锁内重验凭证（仍 active 且仍指向本身份），按未绑定拒绝、零会话。
     * 两个同步点钉死交错：latch=持锁先于服务调用（锁前读必见旧 ACTIVE），
     * pg_locks 等待者探测=被测调用阻塞在行锁后才提交（锁后重验必见 UNBOUND）。
     */
    @Test
    void sessionRejectedWhenCredentialUnboundUnderIdentityLock() throws Exception {
        exec("INSERT INTO identity (phone, status) VALUES ('13800009901', 'ACTIVE')",
                "插入持锁目标身份");
        long x = identityIdByPhone("13800009901");
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) VALUES ("
                + x + ", 'MINIAPP', 'o-under-unbind', 'ACTIVE')", "active 凭证（并发解绑素材）");

        CountDownLatch locked = new CountDownLatch(1);
        LockTxn txn = holdIdentityLockThen(x,
                "UPDATE wechat_credential SET status = 'UNBOUND', unbound_at = now() "
                        + "WHERE identity_id = " + x + " AND openid = 'o-under-unbind'",
                locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        assertThrows(UnboundException.class,
                () -> bindingService.loginByCode("dev:openid:o-under-unbind"),
                "锁后凭证已 UNBOUND → 必须按未绑定拒绝（修复前：锁前 ACTIVE 仍签发）");
        txn.thread().join(10_000);
        assertTrue(txn.failures().isEmpty(), "持锁事务不得异常: " + txn.failures());

        assertEquals(List.of("UNBOUND"), queryStrings(
                "SELECT status FROM wechat_credential WHERE identity_id = " + x));
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + x),
                "凭证已 UNBOUND 的身份零会话签发");
    }

    /**
     * 复审 P1 交错二：持锁事务将身份换号（旧号释放）并提交，并发 bind 用旧号定位——
     * 修复前 openid 与会话落到已换号的原身份。修复后锁内重载核验手机号归属，
     * 过时则重试定位：旧号此刻自由 → 新建身份，openid 落新身份，原身份零新凭证。
     */
    @Test
    void bindLandsOnFreshIdentityWhenPhoneRenumberedUnderIdentityLock() throws Exception {
        exec("INSERT INTO identity (phone, status) VALUES ('13800009901', 'ACTIVE')",
                "插入将被换号的身份（无凭证——FIRST_BIND 素材）");
        long x = identityIdByPhone("13800009901");

        CountDownLatch locked = new CountDownLatch(1);
        LockTxn txn = holdIdentityLockThen(x,
                "UPDATE identity SET phone = '13800009902' WHERE id = " + x, locked);
        assertTrue(locked.await(5, TimeUnit.SECONDS), "持锁事务未就绪");

        BindingService.BindingResult result = bindingService.bindByCodeAndPhone(
                "dev:openid:o-under-renumber", "13800009901");
        txn.thread().join(10_000);
        assertTrue(txn.failures().isEmpty(), "持锁事务不得异常: " + txn.failures());

        assertTrue(result.firstBind(), "旧号已释放 → 新身份 FIRST_BIND");
        long fresh = identityIdByPhone("13800009901");
        assertNotEquals(x, fresh, "旧号此刻自由——绑定必须落新建身份");
        assertEquals(fresh, result.identityId().longValue(), "签发会话的身份 = 新身份");
        assertEquals(List.of(String.valueOf(fresh)), queryStrings(
                "SELECT identity_id FROM wechat_credential WHERE openid = 'o-under-renumber'"),
                "凭证落新身份（修复前落到已换号的原身份）");
        assertEquals(List.of("13800009902"), queryStrings(
                "SELECT phone FROM identity WHERE id = " + x), "原身份保持换号结果");
        assertEquals(List.of("0"), queryStrings(
                "SELECT count(*) FROM wechat_credential WHERE identity_id = " + x),
                "原身份零新凭证");
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM session WHERE identity_id = " + fresh),
                "恰一笔会话，落新身份");
    }
}
