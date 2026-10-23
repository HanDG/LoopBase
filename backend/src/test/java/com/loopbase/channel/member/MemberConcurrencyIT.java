package com.loopbase.channel.member;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.*;
import com.loopbase.channel.wechat.LocalMemberPhoneAuthorization;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.port.MemberPhoneAuthorization;
import com.loopbase.kernel.identity.service.*;
import com.loopbase.kernel.memory.MemberEntryService;
import com.loopbase.platform.LoopBaseApplication;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.*;

/** Real PG waits, not sleeps used as a substitute for a concurrent transaction. */
@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase",
 "loopbase.member.fake-enabled=true","loopbase.member.application-id=wp22-local","loopbase.member.scenes.clinic-a=1","loopbase.member.scenes.clinic-b=2"})
class MemberConcurrencyIT extends AbstractPostgresIT {
    @Autowired JdbcTemplate db; @Autowired ObjectMapper json; @Autowired SessionService sessions;
    @Autowired MemberEntryService members; @Autowired MemberProofService proofs;
    @Autowired IdentityService identities; @Autowired CredentialUnbindService credentials; @Autowired MergeService merges;
    @Autowired TenantService tenants; @Autowired PlatformTransactionManager manager; @Autowired TestRestTemplate rest;
    @Autowired RoleService roles;
    @Autowired com.loopbase.kernel.memory.PatientService patients;
    @SpyBean LocalMemberPhoneAuthorization provider;
    private ResponseEntity<JsonNode> call(String path,String token,Object body) {
        HttpHeaders h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);
        return rest.exchange(path,HttpMethod.POST,new HttpEntity<>(body,h),JsonNode.class);
    }
    private void clinic() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('甲诊所','CLINIC','ACTIVE'),('乙诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800001001','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE')");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
    }
    private String owner() {return sessions.issue(new SessionService.IssueSpec(1L,SessionKind.TENANT,false,1L,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,"owner")).token();}
    private Map<String,Object> authorization(String phone,String openid) {
        String n=UUID.randomUUID().toString();provider.register(new LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p",openid,phone,"wp22-local"));
        return Map.of("operationId",n,"scene","clinic-a","loginCode",n+"-l","phoneAuthorizationCode",n+"-p");
    }
    private String platform(String phone,String openid) {
        var r=call("/api/member/authorize",null,authorization(phone,openid));assertEquals(200,r.getStatusCode().value(),r.getBody().toString());return r.getBody().path("token").asText();
    }
    private JsonNode enterForm() {return json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"scene","clinic-a","name","本人"));}
    private String member(String platform) {
        var r=call("/api/member/enter-clinic",platform,enterForm());assertEquals(200,r.getStatusCode().value(),r.getBody().toString());return r.getBody().path("token").asText();
    }
    private long source(String token) {return sessions.validate(token).orElseThrow().sessionId();}
    private final class Held<T> implements AutoCloseable {
        final ExecutorService worker=Executors.newSingleThreadExecutor();final CountDownLatch release=new CountDownLatch(1);
        final Future<T> result;final int pid;
        Held(Callable<T> action) throws Exception {
            var ready=new CompletableFuture<Integer>();
            result=worker.submit(()->new TransactionTemplate(manager).execute(status->{
                try {T value=action.call();ready.complete(db.queryForObject("SELECT pg_backend_pid()",Integer.class));
                    if(!release.await(20,TimeUnit.SECONDS))throw new IllegalStateException("barrier timed out");return value;
                }catch(Exception e){ready.completeExceptionally(e);throw new RuntimeException(e);}
            }));pid=ready.get(12,TimeUnit.SECONDS);
        }
        T commit() throws Exception {release.countDown();return result.get(12,TimeUnit.SECONDS);}
        public void close() throws Exception {try{commit();}finally{worker.shutdownNow();}}
    }
    private void blocked(int pid,int count) throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
        while(System.nanoTime()<end) {
            int n=db.queryForObject("WITH RECURSIVE w AS (SELECT pid FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid)) UNION SELECT a.pid FROM pg_stat_activity a JOIN w ON w.pid=ANY(pg_blocking_pids(a.pid))) SELECT count(*) FROM w",Integer.class,pid);
            if(n>=count)return;Thread.sleep(10);
        }fail("No actual PG blocking dependency on "+pid);
    }
    @Test void duplicateVerifiedProviderResponsesStillCommitOneAuthorizationOutsideProviderTransaction() throws Exception {
        clinic();var f=authorization("13800004001","concurrent-auth-wx");
        var calls=new AtomicInteger();var both=new CountDownLatch(2);var release=new CountDownLatch(1);
        doAnswer(inv->{assertFalse(TransactionSynchronizationManager.isActualTransactionActive());calls.incrementAndGet();both.countDown();assertTrue(release.await(10,TimeUnit.SECONDS));
            return new MemberPhoneAuthorization.Verified("wp22-local","concurrent-auth-wx","13800004001",OffsetDateTime.now(),"FAKE");
        }).when(provider).exchange((String)f.get("loginCode"),(String)f.get("phoneAuthorizationCode"));
        var workers=Executors.newFixedThreadPool(2);
        try(var hold=new Held<>(()->{db.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",Object.class,"member:AUTHORIZE:"+f.get("operationId"));return true;})) {
            var a=workers.submit(()->call("/api/member/authorize",null,f));var b=workers.submit(()->call("/api/member/authorize",null,f));
            assertTrue(both.await(10,TimeUnit.SECONDS));release.countDown();blocked(hold.pid,2);hold.commit();
            var codes=new TreeSet<>(List.of(a.get(12,TimeUnit.SECONDS).getStatusCode().value(),b.get(12,TimeUnit.SECONDS).getStatusCode().value()));
            assertEquals(Set.of(200,409),codes);assertEquals(2,calls.get());
            assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM member_operation"));assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM session"));
        }finally{release.countDown();workers.shutdownNow();}
    }
    @Test void sameEnterOperationReallyWaitsAndCannotIssueTwice() throws Exception {
        clinic();String p=platform("13800004002","same-enter-wx");long source=source(p);var form=enterForm();var worker=Executors.newSingleThreadExecutor();
        try(var first=new Held<>(()->members.enter(source,form))) {
            var later=worker.submit(()->call("/api/member/enter-clinic",p,form));blocked(first.pid,1);first.commit();
            assertEquals(401,later.get(12,TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM member_operation WHERE action='ENTER'"));assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM clinic_patient"));
        }finally{worker.shutdownNow();}
    }
    @Test void twoIndependentPlatformSessionsProduceOneProfileWithoutOverwritingName() throws Exception {
        clinic();String a=platform("13800004003","two-enter-wx"),b=platform("13800004003","two-enter-wx");
        long one=source(a),two=source(b);var worker=Executors.newSingleThreadExecutor();
        try(var first=new Held<>(()->members.enter(one,enterForm()))) {
            var later=worker.submit(()->members.enter(two,json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"scene","clinic-a","name","不能覆盖"))));
            blocked(first.pid,1);first.commit();later.get(12,TimeUnit.SECONDS);
            assertEquals(List.of("本人"),queryStrings("SELECT name FROM clinic_patient"));assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM role WHERE role_type='MEMBER' AND status='ACTIVE'"));
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @CsvSource({"phone,true","phone,false","unbind,true","unbind,false","stop,true","stop,false","disable,true","disable,false","logout,true","logout,false","proof,true","proof,false"})
    void enterAndLifecycleHaveOnlyLegalCommitOrders(String change,boolean enterFirst) throws Exception {
        clinic();String owner=owner();long ownerSource=source(owner);
        member(platform("13800004004","lifecycle-wx"));String p=platform("13800004004","lifecycle-wx");long source=source(p);
        long identity=db.queryForObject("SELECT identity_id FROM clinic_patient",Long.class),patient=db.queryForObject("SELECT id FROM clinic_patient",Long.class);
        long credential=db.queryForObject("SELECT id FROM wechat_credential WHERE identity_id=?",Long.class,identity);
        Callable<Boolean> lifecycle=()->{
            switch(change) {
                case "phone"->identities.changePhoneOwn(identity,"13800004999");
                case "unbind"->credentials.unbind(credential,"IN_PERSON_VERIFICATION","现场核对",1L);
                case "stop"->members.manage(ownerSource,patient,json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"action","REVOKE","reason","本人要求")));
                case "disable"->tenants.disableTenant(1L,1L);
                case "logout"->sessions.revoke(source);
                case "proof"->{db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",identity);proofs.invalidate(identity);}
            }return true;
        };
        long baseline=db.queryForObject("SELECT count(*) FROM member_operation WHERE action='ENTER'",Long.class);
        var worker=Executors.newSingleThreadExecutor();
        try {
            if(enterFirst) {
                String issued;
                try(var first=new Held<>(()->members.enter(source,enterForm()))) {
                    var later=worker.submit(lifecycle);blocked(first.pid,1);issued=((Map<?,?>)first.commit()).get("token").toString();later.get(12,TimeUnit.SECONDS);
                }
                assertEquals(baseline+1,db.queryForObject("SELECT count(*) FROM member_operation WHERE action='ENTER'",Long.class));
                if(!change.equals("logout"))assertTrue(sessions.validate(issued).isEmpty());
            }else {
                try(var first=new Held<>(lifecycle)) {
                    var later=worker.submit(()->members.enter(source,enterForm()));blocked(first.pid,1);first.commit();
                    var e=assertThrows(ExecutionException.class,()->later.get(12,TimeUnit.SECONDS));assertInstanceOf(MemberAccessException.class,e.getCause());
                }
                assertEquals(baseline,db.queryForObject("SELECT count(*) FROM member_operation WHERE action='ENTER'",Long.class));
            }
            assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM clinic_patient"));
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @CsvSource({"read,phone,true","read,phone,false","renew,phone,true","renew,phone,false","read,logout,true","read,logout,false","renew,logout,true","renew,logout,false","read,stop,true","read,stop,false","renew,stop,true","renew,stop,false","read,disable,true","read,disable,false","renew,disable,true","renew,disable,false","read,unbind,true","read,unbind,false","renew,unbind,true","renew,unbind,false"})
    void memberReadAndRenewSerializeWithRevocation(String operation,String change,boolean readFirst) throws Exception {
        clinic();long owner=source(owner());String token=member(platform("13800004005","reader-wx"));long source=source(token);
        long identity=db.queryForObject("SELECT identity_id FROM clinic_patient",Long.class),patient=db.queryForObject("SELECT id FROM clinic_patient",Long.class);
        long credential=db.queryForObject("SELECT id FROM wechat_credential WHERE identity_id=?",Long.class,identity);
        Callable<Boolean> read=()->{
            try {if(operation.equals("renew"))return sessions.renew(source)!=null;members.me(source);return true;}
            catch(MemberAccessException e){assertEquals(401,e.status());return false;}
        };
        Callable<Boolean> lifecycle=()->{
            switch(change) {
                case "phone"->identities.changePhoneOwn(identity,"13800004998");
                case "logout"->sessions.revoke(source);
                case "stop"->members.manage(owner,patient,json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"action","REVOKE","reason","停止本人访问")));
                case "disable"->tenants.disableTenant(1L,1L);
                case "unbind"->credentials.unbind(credential,"IN_PERSON_VERIFICATION","现场核对",1L);
            }return true;
        };
        var worker=Executors.newSingleThreadExecutor();
        try {
            if(readFirst)try(var first=new Held<>(read)){var later=worker.submit(lifecycle);blocked(first.pid,1);assertTrue(first.commit());later.get(12,TimeUnit.SECONDS);}
            else try(var first=new Held<>(lifecycle)){var later=worker.submit(read);blocked(first.pid,1);first.commit();assertFalse(later.get(12,TimeUnit.SECONDS));}
            assertTrue(sessions.validate(token).isEmpty());assertNull(sessions.renew(source));
        }finally{worker.shutdownNow();}
    }
    @Test void tenantEnableAcquiresOperatorAuditFkBeforeTenantWrite() throws Exception {
        clinic();member(platform("13800001001","admin-also-customer"));exec("UPDATE tenant SET status='DISABLED' WHERE id=1");
        var worker=Executors.newSingleThreadExecutor();
        try(var conn=openConnection()) {
            conn.setAutoCommit(false);try(var st=conn.createStatement()) {
                st.execute("SELECT id FROM identity WHERE id=1 FOR UPDATE");
                int pid;try(var rs=st.executeQuery("SELECT pg_backend_pid()")){rs.next();pid=rs.getInt(1);}
                var enable=worker.submit(()->{tenants.enableTenant(1L,1L);return true;});blocked(pid,1);
                // Old tenant->audit order holds this row and would complete a cycle with our identity lock.
                st.execute("SELECT id FROM tenant WHERE id=1 FOR NO KEY UPDATE NOWAIT");conn.commit();assertTrue(enable.get(12,TimeUnit.SECONDS));
            }
        }finally{worker.shutdownNow();}
        assertEquals(List.of("ACTIVE"),queryStrings("SELECT status FROM tenant WHERE id=1"));
    }
    @ParameterizedTest @CsvSource({"read,true","read,false","renew,true","renew,false"})
    void adminAlsoMemberReadAndRenewCannotCycleWithEnableAudit(String operation,boolean readFirst) throws Exception {
        clinic();String token=member(platform("13800001001","enable-member-wx"));long source=source(token);
        Callable<Boolean> read=()->{if(operation.equals("renew"))return sessions.renew(source)!=null;members.me(source);return true;};
        Callable<Boolean> enable=()->{tenants.enableTenant(1L,1L);return true;};
        var worker=Executors.newSingleThreadExecutor();
        try {
            if(readFirst)try(var first=new Held<>(read)){var later=worker.submit(enable);blocked(first.pid,1);assertTrue(first.commit());assertTrue(later.get(12,TimeUnit.SECONDS));}
            else try(var first=new Held<>(enable)){var later=worker.submit(read);blocked(first.pid,1);first.commit();assertTrue(later.get(12,TimeUnit.SECONDS));}
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void providerGapAndTenantEnableDoNotHoldNetworkInsideLocks(boolean enableFirst) throws Exception {
        clinic();member(platform("13800001001","enable-auth-wx"));
        var f=authorization("13800001001","enable-auth-wx");var providerDone=new CountDownLatch(1);
        doAnswer(inv->{assertFalse(TransactionSynchronizationManager.isActualTransactionActive());providerDone.countDown();return inv.callRealMethod();})
                .when(provider).exchange((String)f.get("loginCode"),(String)f.get("phoneAuthorizationCode"));
        var workers=Executors.newFixedThreadPool(2);
        try {
            if(enableFirst) {
                exec("UPDATE tenant SET status='DISABLED' WHERE id=1");
                try(var first=new Held<>(()->{tenants.enableTenant(1L,1L);return true;})) {
                    var later=workers.submit(()->call("/api/member/authorize",null,f));assertTrue(providerDone.await(10,TimeUnit.SECONDS));blocked(first.pid,1);first.commit();
                    assertEquals(200,later.get(12,TimeUnit.SECONDS).getStatusCode().value());
                }
            }else {
                try(var carrier=new Held<>(()->{db.queryForList("SELECT id FROM tenant WHERE id=1 FOR NO KEY UPDATE");return true;})) {
                    var authorize=workers.submit(()->call("/api/member/authorize",null,f));assertTrue(providerDone.await(10,TimeUnit.SECONDS));blocked(carrier.pid,1);
                    var enable=workers.submit(()->{tenants.enableTenant(1L,1L);return true;});blocked(carrier.pid,2);carrier.commit();
                    assertEquals(200,authorize.get(12,TimeUnit.SECONDS).getStatusCode().value());assertTrue(enable.get(12,TimeUnit.SECONDS));
                }
            }
        }finally{workers.shutdownNow();}
    }
    @ParameterizedTest @CsvSource({"transfer,true","transfer,false","logout,true","logout,false","disable,true","disable,false"})
    void ownerAccessManagementRechecksItsSourceAfterWaiting(String change,boolean manageFirst) throws Exception {
        clinic();long owner=source(owner());member(platform("13800004006","management-wx"));
        long patient=db.queryForObject("SELECT id FROM clinic_patient",Long.class);
        exec("INSERT INTO identity(phone,status) VALUES ('13800004007','ACTIVE')");
        exec("INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (3,'MINIAPP','next-owner-wx','ACTIVE')");
        JsonNode form=json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"action","REVOKE","reason","合法老板操作"));
        Callable<Object> manage=()->members.manage(owner,patient,form);
        Callable<Boolean> lifecycle=()->{switch(change){case "transfer"->roles.transferOwner(1L,"13800004007",1L);case "logout"->sessions.revoke(owner);case "disable"->tenants.disableTenant(1L,1L);}return true;};
        var worker=Executors.newSingleThreadExecutor();
        try {
            if(manageFirst)try(var first=new Held<>(manage)){var later=worker.submit(lifecycle);blocked(first.pid,1);first.commit();later.get(12,TimeUnit.SECONDS);
                assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM patient_history WHERE action='ACCESS_REVOKE'"));}
            else try(var first=new Held<>(lifecycle)){var later=worker.submit(manage);blocked(first.pid,1);first.commit();
                var e=assertThrows(ExecutionException.class,()->later.get(12,TimeUnit.SECONDS));assertInstanceOf(MemberAccessException.class,e.getCause());
                assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM patient_history WHERE action='ACCESS_REVOKE'"));}
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @CsvSource({"true,true","true,false","false,true","false,false"})
    void mergeAndSelfRegistrationSerializeWithEitherOperatorIdOrder(boolean keepOwner,boolean enterFirst) throws Exception {
        clinic();String p=platform("13800004008","merge-member-wx");long source=source(p);
        String keep="13800001001";long operator=1;
        if(!keepOwner){exec("INSERT INTO identity(phone,status) VALUES ('13800004009','ACTIVE')");exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (3,'SYSTEM_BOOTSTRAP','ACTIVE')");keep="13800004009";operator=3;}
        String keepPhone=keep;long actor=operator;
        Callable<Boolean> merge=()->{merges.merge("13800004008",keepPhone,actor);return true;};
        var worker=Executors.newSingleThreadExecutor();
        try {
            if(enterFirst)try(var first=new Held<>(()->members.enter(source,enterForm()))){var later=worker.submit(merge);blocked(first.pid,1);first.commit();
                var e=assertThrows(ExecutionException.class,()->later.get(12,TimeUnit.SECONDS));assertInstanceOf(MergeException.class,e.getCause());assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM clinic_patient"));}
            else try(var first=new Held<>(merge)){var later=worker.submit(()->members.enter(source,enterForm()));blocked(first.pid,1);first.commit();
                var e=assertThrows(ExecutionException.class,()->later.get(12,TimeUnit.SECONDS));assertInstanceOf(MemberAccessException.class,e.getCause());assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM clinic_patient"));
                assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM member_authorization WHERE status='VALID'"));}
        }finally{worker.shutdownNow();}
    }
    private void expired(long source) throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
        while(System.nanoTime()<end) {
            if(db.queryForObject("SELECT expires_at<=clock_timestamp() FROM session WHERE id=?",Boolean.class,source))return;
            Thread.sleep(10);
        }fail("Real source expiration was not reached");
    }
    @ParameterizedTest @ValueSource(strings={"enter","phone","owner"})
    void naturalExpiryWhileQueuedPreventsAllWrites(String action) throws Exception {
        clinic();String owner=owner();String p=platform("13800004010","expiry-wx");
        String member=member(p);String fresh=platform("13800004010","expiry-wx");
        long customer=db.queryForObject("SELECT identity_id FROM clinic_patient",Long.class),patient=db.queryForObject("SELECT id FROM clinic_patient",Long.class);
        long source=source(action.equals("phone")?member:action.equals("owner")?owner:fresh);
        long identity=action.equals("owner")?1:customer;
        db.update("UPDATE session SET expires_at=clock_timestamp()+interval '2 seconds' WHERE id=?",source);
        long enterCount=db.queryForObject("SELECT count(*) FROM member_operation WHERE action='ENTER'",Long.class);
        var worker=Executors.newSingleThreadExecutor();
        try(var carrier=new Held<>(()->{db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",identity);return true;})) {
            var pending=worker.submit(()->{switch(action){case "enter"->members.enter(source,enterForm());case "phone"->identities.changePhoneOwn(customer,"13800004997",source);
                case "owner"->members.manage(source,patient,json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"action","REVOKE","reason","过期不得保存")));}return true;});
            blocked(carrier.pid,1);expired(source);carrier.commit();assertThrows(ExecutionException.class,()->pending.get(12,TimeUnit.SECONDS));
            assertEquals(enterCount,db.queryForObject("SELECT count(*) FROM member_operation WHERE action='ENTER'",Long.class));
            assertEquals(List.of("13800004010"),queryStrings("SELECT phone FROM identity WHERE id="+customer));
            assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM patient_history WHERE action='ACCESS_REVOKE'"));
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void staffRegistrationAndSelfEntryShareOneProfileWithTheTrueCreator(boolean selfFirst) throws Exception {
        clinic();long owner=source(owner());String p=platform("13800004011","staff-self-race");long source=source(p);
        var ctx=new com.loopbase.kernel.memory.PatientService.Context(owner,1L,1L);
        JsonNode form=json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"name","本人","phone","13800004011"));
        Callable<Object> staff=()->patients.create(ctx,form),self=()->members.enter(source,enterForm());var worker=Executors.newSingleThreadExecutor();
        try {
            try(var first=new Held<>(selfFirst?self:staff)){var later=worker.submit(selfFirst?staff:self);blocked(first.pid,1);first.commit();later.get(12,TimeUnit.SECONDS);}
            assertEquals(List.of(selfFirst?"MEMBER":"OWNER"),queryStrings("SELECT created_role FROM clinic_patient"));
            assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM patient_history WHERE action='REGISTER'"));
            assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM member_patient_link"));
        }finally{worker.shutdownNow();}
    }
}
