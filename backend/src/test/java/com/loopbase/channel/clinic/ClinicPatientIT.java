package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.SQLException;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

/** Approved public seams: first-flow plan §3 clinic HTTP endpoints, backed by real PostgreSQL. */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase", "spring.datasource.password=loopbase"})
class ClinicPatientIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired SessionService sessions;
    @Autowired com.loopbase.kernel.identity.service.MergeService merges;
    @Autowired com.loopbase.kernel.memory.PatientService patients;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired com.loopbase.kernel.identity.service.RoleService roles;
    @Autowired com.loopbase.kernel.identity.service.TenantService tenants;
    @Autowired com.fasterxml.jackson.databind.ObjectMapper json;

    private String staff(String phone, String clinic, RoleType role) throws SQLException {
        exec("INSERT INTO identity(phone,status) VALUES ('" + phone + "','ACTIVE')");
        long identity = Long.parseLong(queryStrings("SELECT id FROM identity WHERE phone='" + phone + "'").get(0));
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('" + clinic + "','CLINIC','ACTIVE')");
        long tenant = Long.parseLong(queryStrings("SELECT id FROM tenant WHERE name='" + clinic + "'").get(0));
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (" + identity + "," + tenant + ",'" + role + "','ACTIVE')");
        return sessions.issue(new SessionService.IssueSpec(identity, SessionKind.TENANT, false,
                tenant, role, 0L, 0L, SessionChannel.MINIAPP, "clinic-test-" + phone)).token();
    }

    private ResponseEntity<JsonNode> call(HttpMethod method, String path, String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) headers.setBearerAuth(token);
        return rest.exchange("/api/clinic/patients" + path, method, new HttpEntity<>(body, headers), JsonNode.class);
    }

    private Map<String, Object> patient(String name, String phone) {
        return Map.of("operationId", UUID.randomUUID().toString(), "name", name, "phone", phone);
    }

    @Test
    void clinicStaffCanSaveAndReadPatientAfterANewRequest() throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.OWNER);
        var saved = call(HttpMethod.POST, "", token, patient("李四", "13800002001"));
        assertEquals(200, saved.getStatusCode().value());
        long id = saved.getBody().path("id").asLong();
        assertTrue(id > 0);
        var read = call(HttpMethod.GET, "/" + id, token, null);
        assertEquals(200, read.getStatusCode().value());
        assertEquals("李四", read.getBody().path("name").asText());
        assertEquals("13800002001", read.getBody().path("phone").asText());
        assertEquals(1, call(HttpMethod.GET, "/" + id + "/history", token, null).getBody().size());
    }

    @Test
    void receptionCanKeepReferralAndOriginalNoteThenReadTheirChanges() throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.FRONTDESK);
        long zhang = call(HttpMethod.POST, "", token, patient("张三", "13800002001")).getBody().path("id").asLong();
        var form = new java.util.HashMap<String, Object>(patient("李四", "13800002002"));
        form.put("referrerId", zhang); form.put("historical", true); form.put("note", "接待时说是张三介绍的，具体日期未知。");
        var saved = call(HttpMethod.POST, "", token, form);
        assertEquals(200, saved.getStatusCode().value());
        long li = saved.getBody().path("id").asLong();
        assertEquals("张三", saved.getBody().path("referrerName").asText());
        assertTrue(saved.getBody().path("referralDate").isNull());
        assertEquals(200, call(HttpMethod.PUT, "/" + li + "/contact", token,
                Map.of("operationId", UUID.randomUUID().toString(), "expectedContactVersion", "1", "note", "下周电话联系。", "contactDate", "2026-11-01")).getStatusCode().value());
        var history = call(HttpMethod.GET, "/" + li + "/history", token, null).getBody();
        assertEquals(2, history.size());
        assertEquals("接待时说是张三介绍的，具体日期未知。", history.get(0).path("before").path("note").asText());
        assertEquals("下周电话联系。", history.get(0).path("after").path("note").asText());
        assertEquals("FRONTDESK", history.get(0).path("actorRole").asText());
        assertFalse(history.get(0).path("recordedAt").asText().isBlank());
        assertEquals(400, call(HttpMethod.PUT, "/" + zhang + "/referrer", token,
                Map.of("operationId", UUID.randomUUID().toString(), "referrerId", li)).getStatusCode().value());
        assertTrue(call(HttpMethod.GET, "/" + zhang, token, null).getBody().path("referrerId").isNull());
    }

    @Test
    void patientRecordsPreventIdentityMergeAndRemainReadable() throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.OWNER);
        var saved = call(HttpMethod.POST, "", token, patient("李四", "13800002001")).getBody();
        exec("INSERT INTO identity(phone,status) VALUES ('13800002002','ACTIVE')");
        assertFalse(merges.precheck("13800002001", "13800002002").mergeable());
        assertThrows(com.loopbase.kernel.identity.service.MergeException.class,
                () -> merges.merge("13800002001", "13800002002", 1L));
        assertEquals("13800002001", call(HttpMethod.GET, "/" + saved.path("id").asLong(), token, null).getBody().path("phone").asText());
    }

    @Test
    void scopeAndRoleAreServerOwnedAndAnotherClinicCannotReadRecords() throws Exception {
        String owner = staff("13800001001", "甲诊所", RoleType.OWNER);
        var saved = call(HttpMethod.POST, "", owner, patient("李四", "13800002001")).getBody();
        String other = staff("13800001002", "乙诊所", RoleType.FRONTDESK);
        long id = saved.path("id").asLong();
        assertEquals(401, call(HttpMethod.GET, "/" + id, null, null).getStatusCode().value());
        assertEquals(404, call(HttpMethod.GET, "/" + id, other, null).getStatusCode().value());
        assertEquals(0, call(HttpMethod.GET, "?query=13800002001", other, null).getBody().path("patients").size());
        String platform = sessions.issue(new SessionService.IssueSpec(1L, SessionKind.PLATFORM, false,
                null, null, null, null, SessionChannel.MINIAPP, "own")).token();
        assertEquals(403, call(HttpMethod.POST, "", platform, patient("拒绝", "13800002003")).getStatusCode().value());
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'MEMBER','ACTIVE')");
        String member = sessions.issue(new SessionService.IssueSpec(1L, SessionKind.TENANT, false,
                1L, RoleType.MEMBER, 0L, 0L, SessionChannel.MINIAPP, "own")).token();
        assertEquals(401, call(HttpMethod.GET, "/" + id, member, null).getStatusCode().value(), "旧无授权依据的 MEMBER 会话失败关闭");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        String admin = sessions.issue(new SessionService.IssueSpec(1L, SessionKind.PLATFORM_ADMIN, false,
                null, null, null, null, SessionChannel.MINIAPP, "own")).token();
        assertEquals(403, call(HttpMethod.GET, "/" + id, admin, null).getStatusCode().value());
        var forged = new java.util.HashMap<>(patient("拒绝", "13800002003")); forged.put("tenantId", 1);
        assertEquals(400, call(HttpMethod.POST, "", other, forged).getStatusCode().value());
        var foreign = new java.util.HashMap<>(patient("拒绝", "13800002003")); foreign.put("referrerId", id);
        assertEquals(404, call(HttpMethod.POST, "", other, foreign).getStatusCode().value());
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM identity WHERE phone='13800002003'"));
    }

    @Test
    void existingIdentityIsReusedAcrossClinicsWhileProfilesAndHistoryStayIndependent() throws Exception {
        String first = staff("13800001001", "甲诊所", RoleType.OWNER);
        String second = staff("13800001002", "乙诊所", RoleType.FRONTDESK);
        exec("INSERT INTO identity(phone,status) VALUES ('13800002001','ACTIVE')");
        var identityCount = queryStrings("SELECT count(*) FROM identity");
        var identityId = queryStrings("SELECT id FROM identity WHERE phone='13800002001'");
        var firstForm = new java.util.HashMap<String, Object>(patient("甲诊所姓名", "13800002001"));
        firstForm.put("note", "甲诊所接待原话。");
        var secondForm = new java.util.HashMap<String, Object>(patient("乙诊所姓名", "13800002001"));
        secondForm.put("note", "乙诊所接待原话。");
        var firstSaved = call(HttpMethod.POST, "", first, firstForm);
        var secondSaved = call(HttpMethod.POST, "", second, secondForm);
        assertEquals(200, firstSaved.getStatusCode().value());
        assertEquals(200, secondSaved.getStatusCode().value());
        long a = firstSaved.getBody().path("id").asLong();
        long b = secondSaved.getBody().path("id").asLong();
        assertNotEquals(a, b);
        assertEquals(identityCount, queryStrings("SELECT count(*) FROM identity"));
        assertEquals(List.of(identityId.get(0), identityId.get(0)),
                queryStrings("SELECT identity_id FROM clinic_patient ORDER BY id"));
        var secondBefore = call(HttpMethod.GET, "/" + b, second, null).getBody();
        var secondHistory = call(HttpMethod.GET, "/" + b + "/history", second, null).getBody();
        assertEquals("乙诊所姓名", secondBefore.path("name").asText());
        assertEquals("乙诊所接待原话。", secondBefore.path("note").asText());
        assertEquals(1, secondHistory.size());
        assertEquals("FRONTDESK", secondHistory.get(0).path("actorRole").asText());
        assertEquals(200, call(HttpMethod.PUT, "/" + a + "/contact", first,
                Map.of("operationId", UUID.randomUUID().toString(), "expectedContactVersion", "1", "note", "只更新甲诊所。",
                        "contactDate", "2026-11-01")).getStatusCode().value());
        var firstAfter = call(HttpMethod.GET, "/" + a, first, null).getBody();
        assertEquals("甲诊所姓名", firstAfter.path("name").asText());
        assertEquals("只更新甲诊所。", firstAfter.path("note").asText());
        assertEquals("2026-11-01", firstAfter.path("contactDate").asText());
        assertEquals(2, call(HttpMethod.GET, "/" + a + "/history", first, null).getBody().size());
        assertEquals(secondBefore, call(HttpMethod.GET, "/" + b, second, null).getBody());
        assertEquals(secondHistory, call(HttpMethod.GET, "/" + b + "/history", second, null).getBody());
        assertEquals(1, call(HttpMethod.GET, "?query=13800002001", first, null).getBody().path("patients").size());
        assertEquals(1, call(HttpMethod.GET, "?query=13800002001", second, null).getBody().path("patients").size());
        for (String suffix : List.of("", "/history")) {
            assertEquals(404, call(HttpMethod.GET, "/" + a + suffix, second, null).getStatusCode().value());
            assertEquals(404, call(HttpMethod.GET, "/" + b + suffix, first, null).getStatusCode().value());
        }
    }

    @Test
    void retriesDuplicatesAndNameConflictNeverOverwriteOriginalRecord() throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.OWNER);
        var form = patient("李四", "13800002001");
        var saved = call(HttpMethod.POST, "", token, form).getBody();
        assertEquals(saved, call(HttpMethod.POST, "", token, form).getBody());
        long id = saved.path("id").asLong();
        assertTrue(call(HttpMethod.POST, "", token, patient("李四", "13800002001")).getBody().path("reused").asBoolean());
        var wrong = call(HttpMethod.POST, "", token, patient("另一个姓名", "13800002001"));
        assertEquals(409, wrong.getStatusCode().value()); assertEquals(id, wrong.getBody().path("patientId").asLong());
        var reusedOperation = new java.util.HashMap<>(form); reusedOperation.put("name", "更改了载荷");
        assertEquals(409, call(HttpMethod.POST, "", token, reusedOperation).getStatusCode().value());
        assertEquals("李四", call(HttpMethod.GET, "/" + id, token, null).getBody().path("name").asText());
        assertEquals(1, call(HttpMethod.GET, "/" + id + "/history", token, null).getBody().size());
        exec("UPDATE identity SET phone='13800002002' WHERE phone='13800002001'");
        assertEquals(saved, call(HttpMethod.POST, "", token, form).getBody());
        assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM identity WHERE phone='13800002001' AND status='ACTIVE'"));
    }

    @Test
    void failureWhileSavingHistoryRollsBackIdentityProfileMemberAndOperation() throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.OWNER);
        exec("CREATE FUNCTION fail_patient_history() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'test failure'; END $$");
        exec("CREATE TRIGGER fail_history BEFORE INSERT ON patient_history FOR EACH ROW EXECUTE FUNCTION fail_patient_history()");
        var form = patient("李四", "13800002001");
        try {
            assertEquals(500, call(HttpMethod.POST, "", token, form).getStatusCode().value());
            assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM identity WHERE phone='13800002001'"));
            for (String table : List.of("clinic_patient", "patient_history", "patient_operation")) {
                assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM " + table));
            }
            assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM role WHERE role_type='MEMBER'"));
        } finally {
            exec("DROP TRIGGER fail_history ON patient_history"); exec("DROP FUNCTION fail_patient_history()");
        }
        assertEquals(200, call(HttpMethod.POST, "", token, form).getStatusCode().value());
    }

    private com.loopbase.kernel.memory.PatientService.Context context(String token) {
        var s = sessions.validate(token).orElseThrow();
        return new com.loopbase.kernel.memory.PatientService.Context(s.sessionId(), s.identityId(), s.tenantId());
    }

    /** Holds an actual service transaction after its work; pg_blocking_pids proves the competing wait. */
    private final class Held<T> implements AutoCloseable {
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        final CountDownLatch release = new CountDownLatch(1);
        final Future<T> result;
        final int pid;
        Held(Callable<T> action) throws Exception {
            var owner = new CompletableFuture<Integer>();
            result = executor.submit(() -> new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(status -> {
                try {
                    T value = action.call();
                    owner.complete(db.queryForObject("SELECT pg_backend_pid()", Integer.class));
                    if (!release.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("test release timed out");
                    return value;
                } catch (Exception e) { owner.completeExceptionally(e); throw new RuntimeException(e); }
            }));
            pid = owner.get(10, TimeUnit.SECONDS);
        }
        void commit() throws Exception { release.countDown(); result.get(10, TimeUnit.SECONDS); }
        @Override public void close() throws Exception { try { commit(); } finally { executor.shutdownNow(); } }
    }

    private void blockedBy(int pid, int count) throws Exception {
        long end = System.nanoTime() + Duration.ofSeconds(8).toNanos();
        while (System.nanoTime() < end) {
            if (db.queryForObject("WITH RECURSIVE waiters AS (SELECT pid FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid)) "
                    + "UNION SELECT a.pid FROM pg_stat_activity a JOIN waiters w ON w.pid=ANY(pg_blocking_pids(a.pid))) SELECT count(*) FROM waiters", Integer.class, pid) >= count) return;
            Thread.sleep(10);
        }
        fail("No authoritative PG lock wait on pid " + pid);
    }

    @Test
    void concurrentSamePhoneProducesOnePatientAndOneRegistrationHistory() throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.OWNER);
        var workers = Executors.newFixedThreadPool(2);
        try (var hold = new Held<>(() -> { db.execute("SELECT pg_advisory_xact_lock(920501)"); return true; })) {
            var one = workers.submit(() -> call(HttpMethod.POST, "", token, patient("李四", "13800002001")));
            var two = workers.submit(() -> call(HttpMethod.POST, "", token, patient("李四", "13800002001")));
            blockedBy(hold.pid, 2); hold.commit();
            var a = one.get(10, TimeUnit.SECONDS); var b = two.get(10, TimeUnit.SECONDS);
            assertEquals(200, a.getStatusCode().value()); assertEquals(200, b.getStatusCode().value());
            assertEquals(a.getBody().path("id"), b.getBody().path("id"));
            assertEquals(1, call(HttpMethod.GET, "/" + a.getBody().path("id").asLong() + "/history", token, null).getBody().size());
        } finally { workers.shutdownNow(); }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void reciprocalReferralWritesReadLatestGraphAfterWaiting(boolean reverse) throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.OWNER);
        long a = call(HttpMethod.POST, "", token, patient("甲", "13800002001")).getBody().path("id").asLong();
        long b = call(HttpMethod.POST, "", token, patient("乙", "13800002002")).getBody().path("id").asLong();
        long first = reverse ? b : a, second = reverse ? a : b;
        var workers = Executors.newFixedThreadPool(2);
        try (var hold = new Held<>(() -> { db.queryForList("SELECT id FROM tenant WHERE id=1 FOR NO KEY UPDATE"); return true; })) {
            var one = workers.submit(() -> call(HttpMethod.PUT, "/" + first + "/referrer", token,
                    Map.of("operationId", UUID.randomUUID().toString(), "referrerId", second)));
            blockedBy(hold.pid, 1);
            var two = workers.submit(() -> call(HttpMethod.PUT, "/" + second + "/referrer", token,
                    Map.of("operationId", UUID.randomUUID().toString(), "referrerId", first)));
            hold.commit();
            assertEquals(200, one.get(10, TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(400, two.get(10, TimeUnit.SECONDS).getStatusCode().value());
            assertTrue(call(HttpMethod.GET, "/" + second, token, null).getBody().path("referrerId").isNull());
        } finally { workers.shutdownNow(); }
    }

    @ParameterizedTest
    @CsvSource({"revoke,true", "revoke,false", "transfer,true", "transfer,false", "disable,true", "disable,false", "logout,true", "logout,false"})
    void saveAndIdentityLifecycleHaveOnlyLegalCommitOrders(String action, boolean writeFirst) throws Exception {
        String owner = staff("13800001001", "首流诊所", RoleType.OWNER);
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800001002','ACTIVE')");
        exec("INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (2,'MINIAPP','new-owner','ACTIVE')");
        String token = owner;
        if (action.equals("revoke")) {
            exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (2,1,'FRONTDESK','ACTIVE')");
            token = sessions.issue(new SessionService.IssueSpec(2L, SessionKind.TENANT, false, 1L,
                    RoleType.FRONTDESK, 0L, 0L, SessionChannel.MINIAPP, "new-owner")).token();
        }
        // Existing identity + disabled MEMBER: no ORM insert can accidentally flush a stale auth cache.
        exec("INSERT INTO identity(phone,status) VALUES ('13800002001','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status,disabled_at) VALUES (3,1,'MEMBER','DISABLED',now())");
        var ctx = context(token);
        var form = json.valueToTree(patient("李四", "13800002001"));
        Callable<Boolean> lifecycle = () -> {
            switch (action) {
                case "revoke" -> roles.revokeFrontdeskByOwner(1L,
                        db.queryForObject("SELECT id FROM role WHERE identity_id=2 AND role_type='FRONTDESK'", Long.class), 1L);
                case "transfer" -> roles.transferOwner(1L, "13800001002", 1L);
                case "disable" -> tenants.disableTenant(1L, 1L);
                case "logout" -> sessions.revoke(ctx.sessionId());
                default -> throw new IllegalArgumentException(action);
            }
            return true;
        };
        var worker = Executors.newSingleThreadExecutor();
        try {
            if (writeFirst) {
                try (var hold = new Held<>(() -> patients.create(ctx, form))) {
                    var later = worker.submit(lifecycle);
                    blockedBy(hold.pid, 1); hold.commit(); later.get(10, TimeUnit.SECONDS);
                }
                assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM clinic_patient"));
                assertEquals(List.of("1"), queryStrings("SELECT count(*) FROM patient_history"));
            } else {
                try (var hold = new Held<>(lifecycle)) {
                    var later = worker.submit(() -> patients.create(ctx, form));
                    blockedBy(hold.pid, 1); hold.commit();
                    var rejected = assertThrows(ExecutionException.class, () -> later.get(10, TimeUnit.SECONDS));
                    assertInstanceOf(com.loopbase.kernel.memory.PatientException.class, rejected.getCause());
                    assertEquals(401, ((com.loopbase.kernel.memory.PatientException) rejected.getCause()).status());
                }
                assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM clinic_patient"));
                assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM patient_history"));
                assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM patient_operation"));
            }
            assertTrue(sessions.validate(token).isEmpty(), "Old source token must not retain access");
            assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM role WHERE identity_id=3 AND role_type='MEMBER' AND status='ACTIVE'"));
        } finally { worker.shutdownNow(); }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void adminWhoOwnsClinicCanRegisterWhileMergingWithoutAnOperatorFkDeadlock(boolean mergeFirst) throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.OWNER);
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800002001','ACTIVE'),('13800002002','ACTIVE')");
        var ctx = context(token);
        var form = json.valueToTree(patient("李四", "13800002001"));
        var workers = Executors.newFixedThreadPool(2);
        try {
            if (mergeFirst) {
                try (var hold = new Held<>(() -> { db.queryForList("SELECT id FROM identity WHERE id IN (2,3) ORDER BY id FOR UPDATE"); return true; })) {
                    var merge = workers.submit(() -> { merges.merge("13800002001", "13800002002", 1L); return true; });
                    blockedBy(hold.pid, 1);
                    var create = workers.submit(() -> patients.create(ctx, form));
                    blockedBy(hold.pid, 2); hold.commit();
                    assertTrue(merge.get(10, TimeUnit.SECONDS));
                    var rejected = assertThrows(ExecutionException.class, () -> create.get(10, TimeUnit.SECONDS));
                    assertInstanceOf(com.loopbase.kernel.memory.PatientException.class, rejected.getCause());
                    assertEquals(409, ((com.loopbase.kernel.memory.PatientException) rejected.getCause()).status());
                    assertEquals(List.of("0"), queryStrings("SELECT count(*) FROM clinic_patient"));
                }
            } else {
                try (var hold = new Held<>(() -> patients.create(ctx, form))) {
                    var merge = workers.submit(() -> { merges.merge("13800002001", "13800002002", 1L); return true; });
                    blockedBy(hold.pid, 1); hold.commit();
                    var rejected = assertThrows(ExecutionException.class, () -> merge.get(10, TimeUnit.SECONDS));
                    assertInstanceOf(com.loopbase.kernel.identity.service.MergeException.class, rejected.getCause());
                    assertEquals(1, call(HttpMethod.GET, "?query=13800002001", token, null).getBody().path("patients").size());
                }
            }
        } finally { workers.shutdownNow(); }
    }

    @ParameterizedTest
    @ValueSource(strings = {"contact", "referrer"})
    void updateRetriesReturnOriginalResultWithoutAnotherHistoryEntry(String edit) throws Exception {
        String token = staff("13800001001", "首流诊所", RoleType.OWNER);
        long id = call(HttpMethod.POST, "", token, patient("李四", "13800002001")).getBody().path("id").asLong();
        long ref = call(HttpMethod.POST, "", token, patient("张三", "13800002002")).getBody().path("id").asLong();
        var form = new java.util.HashMap<String, Object>();
        form.put("operationId", UUID.randomUUID().toString());
        if (edit.equals("contact")) { form.put("expectedContactVersion", "1"); form.put("note", "第一次联系情况"); } else form.put("referrerId", ref);
        var saved = call(HttpMethod.PUT, "/" + id + "/" + edit, token, form);
        assertEquals(200, saved.getStatusCode().value());
        var replay = call(HttpMethod.PUT, "/" + id + "/" + edit, token, form);
        assertEquals(200, replay.getStatusCode().value(), "same operation and payload must return the original result");
        assertEquals(saved.getBody(), replay.getBody());
        if (edit.equals("contact")) form.put("note", "变更后的内容"); else form.put("reason", "变更后的说明");
        assertEquals(409, call(HttpMethod.PUT, "/" + id + "/" + edit, token, form).getStatusCode().value());
        assertEquals(2, call(HttpMethod.GET, "/" + id + "/history", token, null).getBody().size());
    }
}
