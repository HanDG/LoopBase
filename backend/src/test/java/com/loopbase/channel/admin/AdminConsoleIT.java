package com.loopbase.channel.admin;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.service.*;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.*;
import java.util.Map;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@org.springframework.test.context.TestPropertySource(properties="loopbase.admin.miniapp-enabled=false")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
        "spring.datasource.username=loopbase","spring.datasource.password=loopbase",
        "loopbase.admin.bootstrap-phone=13800009991"})
class AdminConsoleIT extends AbstractPostgresIT {
    private static final String OLD="Synthetic-Old-Password-71",NEW="Synthetic-New-Password-72";
    @Autowired TestRestTemplate rest;
    @Autowired TokenGenerator tokens;
    @Autowired AdminAccountService accounts;
    @Autowired SessionService sessions;

    ResponseEntity<JsonNode> request(HttpMethod method,String path,String token,Object body) {
        var headers=new HttpHeaders();if(token!=null)headers.setBearerAuth(token);
        return rest.exchange(path,method,new HttpEntity<>(body,headers),JsonNode.class);
    }
    ResponseEntity<JsonNode> post(String path,String token,Object body) { return request(HttpMethod.POST,path,token,body); }
    ResponseEntity<JsonNode> get(String path,String token) { return request(HttpMethod.GET,path,token,null); }
    String setup() throws Exception {
        exec("INSERT INTO identity(phone,status) VALUES('13800009991','ACTIVE'),('13800009992','ACTIVE')");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES(1,'SYSTEM_BOOTSTRAP','ACTIVE'),(2,'SYSTEM_BOOTSTRAP','ACTIVE')");
        var result=post("/api/auth/admin/initial-password",null,Map.of("username","admin","currentPassword","123456","newPassword",OLD));
        assertEquals(200,result.getStatusCode().value());return result.getBody().path("token").asText();
    }
    long scalar(String sql) throws Exception {
        try(var c=openConnection();var s=c.createStatement();var r=s.executeQuery(sql)){r.next();return r.getLong(1);}
    }
    String session(String name,int identity,String kind,String channel) throws Exception {
        exec("INSERT INTO session(token_hash,identity_id,kind,restricted,channel,tenant_id,role_type,role_version,tenant_version,expires_at) VALUES('"+tokens.hash(name)+"',"+identity+",'"+kind+"',false,'"+channel+"',"+(kind.equals("TENANT")?"1,'OWNER',0,0":"NULL,NULL,0,0")+",now()+interval '1 hour')");return name;
    }
    Map<String,String> change(String current,String next) { return Map.of("currentPassword",current,"newPassword",next); }

    @Test void passwordChangeRevokesAllOwnPcKindsOnlyAndNeverLeaksPassword() throws Exception {
        String current=setup();
        exec("INSERT INTO tenant(name,business_type,status) VALUES('虚构诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES(1,1,'OWNER','ACTIVE')");
        String web=session("other-web",1,"PLATFORM_ADMIN","PC");
        String derived=session("derived-web",1,"TENANT","PC");
        String mobile=session("clinic-mobile",1,"TENANT","MINIAPP");
        String other=session("other-identity",2,"PLATFORM_ADMIN","PC");
        assertEquals(200,post("/api/admin/account/password",current,change(OLD,NEW)).getStatusCode().value());
        for(String token:new String[]{current,web,derived})assertEquals(401,get("/api/me",token).getStatusCode().value());
        assertEquals(200,get("/api/me",mobile).getStatusCode().value());assertEquals(200,get("/api/me",other).getStatusCode().value());
        assertEquals(401,post("/api/auth/admin/login",null,Map.of("username","admin","password",OLD)).getStatusCode().value());
        assertEquals(200,post("/api/auth/admin/login",null,Map.of("username","admin","password",NEW)).getStatusCode().value());
        assertEquals(1,scalar("SELECT count(*) FROM admin_audit WHERE op_code='ADMIN_PASSWORD_CHANGED'"));
        assertEquals(0,scalar("SELECT count(*) FROM admin_audit WHERE params_summary LIKE '%"+OLD+"%' OR params_summary LIKE '%"+NEW+"%'"));
    }

    @Test void wrongCurrentPasswordCommitsCountersWithoutLoggingOutAndRestartsAfterExpiry() throws Exception {
        String token=setup();
        for(int n=1;n<=5;n++){
            assertEquals(n==5?429:400,post("/api/admin/account/password",token,change("wrong-current",NEW)).getStatusCode().value());
            assertEquals(n,scalar("SELECT failed_attempts FROM platform_admin_password"));
            assertEquals(200,get("/api/me",token).getStatusCode().value());
        }
        assertEquals(429,post("/api/admin/account/password",token,change(OLD,NEW)).getStatusCode().value());
        exec("UPDATE platform_admin_password SET locked_until=now()-interval '1 minute'");
        assertEquals(400,post("/api/admin/account/password",token,change("wrong-current",NEW)).getStatusCode().value());
        assertEquals(1,scalar("SELECT failed_attempts FROM platform_admin_password"));
        assertEquals(200,post("/api/admin/account/password",token,change(OLD,NEW)).getStatusCode().value());
    }

    @Test void invalidNewPasswordAndOtherGrantCannotChangeOrReadBoundAccount() throws Exception {
        String token=setup();
        for(String next:new String[]{"short",OLD," ".repeat(12),"x".repeat(129)})assertEquals(400,post("/api/admin/account/password",token,change(OLD,next)).getStatusCode().value());
        String other=session("other-admin",2,"PLATFORM_ADMIN","PC");
        assertEquals(401,get("/api/admin/account",other).getStatusCode().value());
        assertEquals(401,post("/api/admin/account/password",other,change(OLD,NEW)).getStatusCode().value());
        assertEquals(401,get("/api/admin/account",null).getStatusCode().value());
        assertEquals(403,get("/api/admin/account",session("mobile-platform",1,"PLATFORM","MINIAPP")).getStatusCode().value());
        assertEquals(403,get("/api/admin/account",session("pc-platform",1,"PLATFORM","PC")).getStatusCode().value());
        assertEquals(0,scalar("SELECT failed_attempts FROM platform_admin_password"));
        assertEquals(200,get("/api/me",token).getStatusCode().value());
    }

    @Test void accountReadHasNoPasswordWritesAndCountsWebSessionsNotDevices() throws Exception {
        String token=setup();session("second-web",1,"PLATFORM_ADMIN","PC");session("mobile",1,"PLATFORM","MINIAPP");
        exec("INSERT INTO tenant(name,business_type,status) VALUES('虚构已失效角色诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES(1,1,'OWNER','ACTIVE')");
        session("stale-derived",1,"TENANT","PC");
        exec("UPDATE session SET role_version=999 WHERE token_hash='"+tokens.hash("stale-derived")+"'");
        long modified=scalar("SELECT extract(epoch FROM updated_at)*1000000 FROM platform_admin_password");
        var result=get("/api/admin/account",token);
        assertEquals(200,result.getStatusCode().value());assertEquals(2,result.getBody().path("activeWebSessions").asInt());
        assertFalse(result.getBody().path("lastLoginAt").isNull());assertFalse(result.getBody().has("passwordHash"));
        assertEquals(modified,scalar("SELECT extract(epoch FROM updated_at)*1000000 FROM platform_admin_password"));
        assertEquals(0,scalar("SELECT failed_attempts FROM platform_admin_password"));
    }

    @Test void endOthersPreservesCurrentMobileAndOtherIdentity() throws Exception {
        String token=setup(),web=session("other-web",1,"PLATFORM_ADMIN","PC"),mobile=session("mobile",1,"PLATFORM","MINIAPP"),other=session("other",2,"PLATFORM_ADMIN","PC");
        assertEquals(200,post("/api/admin/account/end-other-sessions",token,Map.of()).getStatusCode().value());
        assertEquals(401,get("/api/me",web).getStatusCode().value());
        for(String kept:new String[]{token,mobile,other})assertEquals(200,get("/api/me",kept).getStatusCode().value());
    }

    @Test void failedAuditRollsBackPasswordAndAllWebRevocations() throws Exception {
        String token=setup();
        exec("CREATE FUNCTION reject_console_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.op_code='ADMIN_PASSWORD_CHANGED' THEN RAISE EXCEPTION 'synthetic audit rejection'; END IF; RETURN NEW; END $$");
        exec("CREATE TRIGGER console_audit_failure BEFORE INSERT ON admin_audit FOR EACH ROW EXECUTE FUNCTION reject_console_audit()");
        try{
            assertEquals(500,post("/api/admin/account/password",token,change(OLD,NEW)).getStatusCode().value());
            assertEquals(200,get("/api/me",token).getStatusCode().value());
            assertEquals(200,post("/api/auth/admin/login",null,Map.of("username","admin","password",OLD)).getStatusCode().value());
            assertEquals(0,scalar("SELECT count(*) FROM admin_audit WHERE op_code='ADMIN_PASSWORD_CHANGED'"));
        }finally{exec("DROP TRIGGER console_audit_failure ON admin_audit");exec("DROP FUNCTION reject_console_audit()");}
    }

    @Test void queuedRevokedSourceCannotChangePassword() throws Exception {
        String token=setup();long id=scalar("SELECT id FROM session WHERE token_hash='"+tokens.hash(token)+"'");
        try(var c=openConnection();var s=c.createStatement()){
            c.setAutoCommit(false);s.execute("SELECT id FROM session WHERE id="+id+" FOR UPDATE");
            var pool=Executors.newSingleThreadExecutor();
            try{
                var pending=pool.submit(()->accounts.change(1,id,OLD,NEW));
                awaitSessionWait();s.executeUpdate("UPDATE session SET revoked=true,revoked_at=now() WHERE id="+id);c.commit();
                assertEquals(401,pending.get(15,TimeUnit.SECONDS));
                assertEquals(0,scalar("SELECT count(*) FROM admin_audit WHERE op_code='ADMIN_PASSWORD_CHANGED'"));
            }finally{c.rollback();pool.shutdownNow();}
        }
    }

    @Test void lockWaitCrossingSourceExpiryCannotEndOtherSessions() throws Exception {
        String token=setup();session("other-web",1,"PLATFORM_ADMIN","PC");
        long id=scalar("SELECT id FROM session WHERE token_hash='"+tokens.hash(token)+"'");
        try(var c=openConnection();var s=c.createStatement()){
            c.setAutoCommit(false);s.execute("SELECT id FROM session WHERE id="+id+" FOR UPDATE");
            var pool=Executors.newSingleThreadExecutor();
            try{
                var pending=pool.submit(()->accounts.endOthers(1,id));awaitSessionWait();
                s.executeUpdate("UPDATE session SET expires_at=clock_timestamp()-interval '1 second' WHERE id="+id);c.commit();
                assertEquals(401,pending.get(15,TimeUnit.SECONDS));assertEquals(200,get("/api/me","other-web").getStatusCode().value());
            }finally{c.rollback();pool.shutdownNow();}
        }
    }

    void awaitSessionWait() throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
        while(System.nanoTime()<deadline){
            if(scalar("SELECT count(*) FROM pg_stat_activity WHERE datname='loopbase_test' AND wait_event_type='Lock' AND query LIKE '%session%FOR UPDATE%'")>0)return;
            Thread.sleep(20);
        }
        fail("service never reached the source session lock");
    }

    @Test void racingEndOthersHasOnlyOneSurvivingSource() throws Exception {
        String first=setup(),second=session("second-admin",1,"PLATFORM_ADMIN","PC");
        long a=scalar("SELECT id FROM session WHERE token_hash='"+tokens.hash(first)+"'"),b=scalar("SELECT id FROM session WHERE token_hash='"+tokens.hash(second)+"'");
        var pool=Executors.newFixedThreadPool(2);try{
            var start=new CountDownLatch(1);
            var one=pool.submit(()->{start.await();return accounts.endOthers(1,a);});
            var two=pool.submit(()->{start.await();return accounts.endOthers(1,b);});start.countDown();
            assertEquals(java.util.Set.of(200,401),java.util.Set.of(one.get(20,TimeUnit.SECONDS),two.get(20,TimeUnit.SECONDS)));
            assertEquals(1,scalar("SELECT count(*) FROM session WHERE identity_id=1 AND channel='PC' AND revoked=false"));
        }finally{pool.shutdownNow();}
    }

    @Test void rotationBeforePasswordChangeIsSweptAndRotationAfterChangeCannotIssue() throws Exception {
        String token=setup(),rotation=session("rotation-source",1,"PLATFORM_ADMIN","PC");
        exec("INSERT INTO tenant(name,business_type,status) VALUES('虚构并发诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES(1,1,'OWNER','ACTIVE')");
        long source=scalar("SELECT id FROM session WHERE token_hash='"+tokens.hash(rotation)+"'");
        var derived=sessions.selectTenant(source,1L);
        assertEquals(200,post("/api/admin/account/password",token,change(OLD,NEW)).getStatusCode().value());
        assertEquals(401,get("/api/me",derived.token()).getStatusCode().value());
        assertThrows(SessionRotationException.class,()->sessions.selectTenant(source,1L));
        assertEquals(0,scalar("SELECT count(*) FROM session WHERE identity_id=1 AND channel='PC' AND revoked=false"));
    }

    @Test void queuedPasswordChangeFailsWhenAnEarlierChangeRevokedItsSource() throws Exception {
        String token=setup();long id=scalar("SELECT id FROM session WHERE token_hash='"+tokens.hash(token)+"'");
        var pool=Executors.newFixedThreadPool(2);try{
            var start=new CountDownLatch(1);
            var first=pool.submit(()->{start.await();return accounts.change(1,id,OLD,NEW);});
            var second=pool.submit(()->{start.await();return accounts.change(1,id,OLD,"Synthetic-Other-Password-73");});start.countDown();
            assertEquals(java.util.Set.of(200,401),java.util.Set.of(first.get(30,TimeUnit.SECONDS),second.get(30,TimeUnit.SECONDS)));
            assertEquals(1,scalar("SELECT count(*) FROM admin_audit WHERE op_code='ADMIN_PASSWORD_CHANGED'"));
        }finally{pool.shutdownNow();}
    }

    @Test void tenantNameAndAuditFiltersArePersistentAndScopeBounded() throws Exception {
        String token=setup();
        for(String name:new String[]{"虚构甲诊所","虚构乙诊所"})assertEquals(201,post("/api/admin/tenants",token,Map.of("name",name,"businessType","CLINIC","ownerPhone","13800009991")).getStatusCode().value());
        assertEquals(200,post("/api/admin/tenants/1/profile",token,Map.of("name","虚构新名称")).getStatusCode().value());
        assertEquals(400,post("/api/admin/tenants/1/profile",token,Map.of("name"," ")).getStatusCode().value());
        assertEquals(400,post("/api/admin/tenants/1/profile",token,Map.of("name","x".repeat(101))).getStatusCode().value());
        assertEquals(400,post("/api/admin/tenants",token,Map.of("name","x".repeat(101),"businessType","CLINIC","ownerPhone","13800009991")).getStatusCode().value());
        assertEquals(400,post("/api/admin/tenants",token,Map.of("name","虚构","businessType","x".repeat(33),"ownerPhone","13800009991")).getStatusCode().value());
        assertEquals(400,post("/api/admin/tenants/999/profile",token,Map.of("name","虚构")).getStatusCode().value());
        assertEquals(1,scalar("SELECT count(*) FROM tenant WHERE id=1 AND name='虚构新名称'"));
        var rows=get("/api/admin/audit?tenantId=1&operation=TENANT_PROFILE_CHANGED&from=2020-01-01&through=2099-12-31",token);
        assertEquals(200,rows.getStatusCode().value());assertEquals(1,rows.getBody().path("rows").size());
        assertEquals(0,get("/api/admin/audit?tenantId=2&operation=TENANT_PROFILE_CHANGED",token).getBody().path("rows").size());
        assertEquals(400,get("/api/admin/audit?scope=PLATFORM&from=2026-10-31&through=2026-10-01",token).getStatusCode().value());
        assertEquals(400,get("/api/admin/audit?scope=PLATFORM&operation=UNKNOWN",token).getStatusCode().value());
        assertEquals(0,get("/api/admin/audit?scope=PLATFORM&through=2020-01-01",token).getBody().path("rows").size());
        var overview=get("/api/admin/overview",token);assertEquals(200,overview.getStatusCode().value());
        assertEquals(2,overview.getBody().path("tenants").path("active").asInt());
        assertEquals("disabled",overview.getBody().path("services").path("ai").asText());
    }
}
