package com.loopbase.channel.auth;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.platform.LoopBaseApplication;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled", matches="true")
@SpringBootTest(classes=LoopBaseApplication.class, webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
        "spring.datasource.username=loopbase", "spring.datasource.password=loopbase",
        "loopbase.admin.bootstrap-phone=13800009991"})
class AdminPasswordIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;

    void administrator() throws Exception {
        exec("INSERT INTO identity(phone,status) VALUES ('13800009991','ACTIVE')");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
    }

    ResponseEntity<JsonNode> login(String username, String password) {
        return rest.postForEntity("/api/auth/admin/login", Map.of("username",username,"password",password), JsonNode.class);
    }

    ResponseEntity<JsonNode> activate(String current, String next) {
        return rest.postForEntity("/api/auth/admin/initial-password", Map.of("username","admin",
                "currentPassword",current,"newPassword",next), JsonNode.class);
    }

    ResponseEntity<JsonNode> tenants(String token) {
        var headers=new HttpHeaders(); headers.setBearerAuth(token);
        return rest.exchange("/api/admin/tenants",HttpMethod.GET,new HttpEntity<>(headers),JsonNode.class);
    }

    @Test void initialPasswordNeverIssuesAnAdminSession() throws Exception {
        administrator();
        var response=login("admin","123456");
        assertEquals(200,response.getStatusCode().value());
        assertTrue(response.getBody().path("requiresPasswordChange").asBoolean());
        assertFalse(response.getBody().hasNonNull("token"));
        assertEquals(401,rest.getForEntity("/api/admin/tenants",JsonNode.class).getStatusCode().value());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM session"));
    }

    @Test void firstChangePersistsAndOnlyNewPasswordCanLogInWithoutWechat() throws Exception {
        administrator();
        assertEquals(200,login("admin","123456").getStatusCode().value());
        var response=activate("123456","Synthetic-New-Password-71");
        assertEquals(200,response.getStatusCode().value());
        assertEquals(200,tenants(response.getBody().path("token").asText()).getStatusCode().value());
        assertEquals(java.util.List.of("false"),queryStrings("SELECT must_change::text FROM platform_admin_password"));
        String stored=queryStrings("SELECT password_hash FROM platform_admin_password").get(0);
        assertTrue(stored.startsWith("pbkdf2-sha256$600000$"));
        assertFalse(stored.contains("123456")); assertFalse(stored.contains("Synthetic-New"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM wechat_credential"));
        assertEquals(401,login("admin","123456").getStatusCode().value());
        assertEquals(200,login("admin","Synthetic-New-Password-71").getStatusCode().value());
        assertEquals(stored,queryStrings("SELECT password_hash FROM platform_admin_password").get(0),"login never resets credential");
        assertEquals(401,activate("123456","Synthetic-Another-Password").getStatusCode().value());
        assertEquals(409,activate("Synthetic-New-Password-71","Synthetic-Another-Password").getStatusCode().value());
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM admin_audit WHERE op_code='ADMIN_INITIAL_PASSWORD_CHANGED'"));
        assertTrue(queryStrings("SELECT params_summary FROM admin_audit").stream().noneMatch(s -> s.contains("123456") || s.contains("Synthetic-")));
    }

    @Test void noPrivilegeIsCreatedForMissingOrNonAdminIdentity() throws Exception {
        assertEquals(401,login("admin","123456").getStatusCode().value());
        exec("INSERT INTO identity(phone,status) VALUES ('13800009991','ACTIVE')");
        assertEquals(401,login("admin","123456").getStatusCode().value());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM platform_admin_password"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM platform_admin_grant"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM session"));
    }

    @Test void wrongUsernameAndWrongPasswordHaveSameResponse() throws Exception {
        administrator();
        var unknown=login("nobody","123456");
        var wrong=login("admin","incorrect");
        assertEquals(401,unknown.getStatusCode().value());
        assertEquals(unknown.getBody(),wrong.getBody());
        assertEquals("no-store",wrong.getHeaders().getCacheControl());
    }

    @Test void failuresPersistAndLockBothLoginAndFirstChange() throws Exception {
        administrator();
        for (int n=0;n<4;n++) assertEquals(401,login("admin","incorrect").getStatusCode().value());
        assertEquals(429,login("admin","incorrect").getStatusCode().value());
        assertEquals(java.util.List.of("5"),queryStrings("SELECT failed_attempts FROM platform_admin_password"));
        assertEquals(429,login("admin","123456").getStatusCode().value());
        assertEquals(429,activate("123456","Synthetic-New-Password-71").getStatusCode().value());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM session"));
        exec("UPDATE platform_admin_password SET locked_until=now()-interval '1 second'");
        assertEquals(401,login("admin","incorrect").getStatusCode().value());
        assertEquals(java.util.List.of("1"),queryStrings("SELECT failed_attempts FROM platform_admin_password"));
        assertEquals(200,login("admin","123456").getStatusCode().value());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT failed_attempts FROM platform_admin_password"));
    }

    @Test void invalidNewPasswordOrMissingProofCannotActivate() throws Exception {
        administrator();
        assertEquals(400,activate("123456","123456").getStatusCode().value());
        assertEquals(400,activate("123456"," ".repeat(12)).getStatusCode().value());
        assertEquals(400,activate("123456","a".repeat(129)).getStatusCode().value());
        assertEquals(401,activate("wrong","Synthetic-New-Password-71").getStatusCode().value());
        assertEquals(java.util.List.of("true"),queryStrings("SELECT must_change::text FROM platform_admin_password"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM session"));
    }

    @Test void revokedGrantAndMergedIdentityRejectCredentialsAndExistingSession() throws Exception {
        administrator();
        var result=activate("123456","Synthetic-New-Password-71");
        String token=result.getBody().path("token").asText();
        exec("UPDATE platform_admin_grant SET status='REVOKED'");
        assertEquals(401,login("admin","Synthetic-New-Password-71").getStatusCode().value());
        assertEquals(401,tenants(token).getStatusCode().value());
        exec("UPDATE platform_admin_grant SET status='ACTIVE'");
        exec("UPDATE identity SET status='MERGED'");
        assertEquals(401,login("admin","Synthetic-New-Password-71").getStatusCode().value());
        assertEquals(401,tenants(token).getStatusCode().value());
    }

    @Test void changingBootstrapPhoneDoesNotMoveAnExistingAccount() throws Exception {
        administrator();
        assertEquals(200,activate("123456","Synthetic-New-Password-71").getStatusCode().value());
        exec("UPDATE identity SET phone='13800009992' WHERE id=1");
        assertEquals(200,login("admin","Synthetic-New-Password-71").getStatusCode().value());
        assertEquals(java.util.List.of("1"),queryStrings("SELECT identity_id FROM platform_admin_password"));
    }

    @Test void simultaneousFirstChangeOnlyOneSucceeds() throws Exception {
        administrator();
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        var start=new java.util.concurrent.CountDownLatch(1);
        try {
            var a=pool.submit(() -> {start.await();return activate("123456","Synthetic-First-Password").getStatusCode().value();});
            var b=pool.submit(() -> {start.await();return activate("123456","Synthetic-Second-Password").getStatusCode().value();});
            start.countDown();
            var statuses=java.util.List.of(a.get(20,java.util.concurrent.TimeUnit.SECONDS),b.get(20,java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(1,statuses.stream().filter(s -> s==200).count());
            assertEquals(1,statuses.stream().filter(s -> s==401).count());
            assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM session"));
            assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM admin_audit WHERE op_code='ADMIN_INITIAL_PASSWORD_CHANGED'"));
        } finally { pool.shutdownNow(); }
    }

    @Test void grantRevocationCommittedAheadOfLoginCannotMintSession() throws Exception {
        administrator();
        assertEquals(200,activate("123456","Synthetic-New-Password-71").getStatusCode().value());
        var pool=java.util.concurrent.Executors.newSingleThreadExecutor();
        try (var connection=openConnection()) {
            connection.setAutoCommit(false);
            try (var statement=connection.createStatement()) {
                var backend=statement.executeQuery("SELECT pg_backend_pid()"); backend.next(); int blocker=backend.getInt(1); backend.close();
                statement.execute("SELECT pg_advisory_xact_lock(920501)");
                statement.execute("UPDATE platform_admin_grant SET status='REVOKED'");
                var pending=pool.submit(() -> login("admin","Synthetic-New-Password-71").getStatusCode().value());
                waitForBlockedBy(blocker);
                connection.commit();
                assertEquals(401,pending.get(20,java.util.concurrent.TimeUnit.SECONDS));
            }
        } finally { pool.shutdownNow(); }
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM session"));
    }

    @Test void bootstrapPhoneMustStillMatchAfterWaitingForIdentityLock() throws Exception {
        administrator();
        var pool=java.util.concurrent.Executors.newSingleThreadExecutor();
        try (var connection=openConnection()) {
            connection.setAutoCommit(false);
            try (var statement=connection.createStatement()) {
                var backend=statement.executeQuery("SELECT pg_backend_pid()"); backend.next(); int blocker=backend.getInt(1); backend.close();
                statement.execute("UPDATE identity SET phone='13800009992' WHERE id=1");
                var pending=pool.submit(() -> activate("123456","Synthetic-New-Password-71").getStatusCode().value());
                waitForBlockedBy(blocker);
                connection.commit();
                assertEquals(401,pending.get(20,java.util.concurrent.TimeUnit.SECONDS));
            }
        } finally { pool.shutdownNow(); }
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM platform_admin_password"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM session"));
    }

    void waitForBlockedBy(int blocker) throws Exception {
        long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime()<deadline) {
            if (Integer.parseInt(queryStrings("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND "+blocker+"=ANY(pg_blocking_pids(pid))").get(0))>0) return;
            Thread.sleep(20);
        }
        fail("Authentication never reached the held PostgreSQL lock");
    }

    @Test void newStaticResourcesLoadAnonymouslyButNearMatchApiDoesNot() {
        for (String path:java.util.List.of("/login.html","/admin-login.css","/admin-login.js"))
            assertEquals(200,rest.getForEntity(path,String.class).getStatusCode().value());
        assertEquals(401,rest.postForEntity("/api/auth/admin/login-extra",Map.of(),JsonNode.class).getStatusCode().value());
        assertEquals(401,rest.getForEntity("/api/auth/admin/login",JsonNode.class).getStatusCode().value());
    }
}
