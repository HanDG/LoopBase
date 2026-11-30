package com.loopbase.channel.member;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.channel.wechat.LocalMemberPhoneAuthorization;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import com.loopbase.kernel.ledger.*;
import com.loopbase.kernel.identity.service.*;
import com.loopbase.kernel.memory.MemberEntryService;
import java.util.concurrent.*;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase",
 "loopbase.member.fake-enabled=true","loopbase.member.application-id=wp32-local","loopbase.member.scenes.clinic-a=1","loopbase.member.scenes.clinic-b=2"})
class MemberPointIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired SessionService sessions;
    @Autowired LocalMemberPhoneAuthorization provider;
    @Autowired ObjectMapper json;
    @Autowired MemberPointService points;
    @Autowired PointService employeePoints;
    @Autowired IdentityService identities;
    @Autowired MemberEntryService members;
    @Autowired MemberProofService proofs;
    @Autowired CredentialUnbindService credentials;
    @Autowired TenantService tenants;
    @Autowired PlatformTransactionManager manager;
    @SpyBean JdbcTemplate db;
    record Access(String token,long source,long patient,long identity,String scene) { }
    String owner;
    @BeforeEach void clinic() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('甲诊所','CLINIC','ACTIVE'),('乙诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800001001','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE')");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        owner=sessions.issue(new SessionService.IssueSpec(1L,SessionKind.TENANT,false,1L,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,"owner")).token();
    }
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body) {
        HttpHeaders h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);
        return rest.exchange(path,method,new HttpEntity<>(body,h),JsonNode.class);
    }
    JsonNode get(String path,String token) {var r=call(HttpMethod.GET,path,token,null);assertEquals(200,r.getStatusCode().value());return r.getBody();}
    Access member(String phone,String openid,String scene) {
        String n=UUID.randomUUID().toString();provider.register(new LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p",openid,phone,"wp32-local"));
        var auth=call(HttpMethod.POST,"/api/member/authorize",null,Map.of("operationId",n,"scene",scene,"loginCode",n+"-l","phoneAuthorizationCode",n+"-p"));
        assertEquals(200,auth.getStatusCode().value());
        var enter=call(HttpMethod.POST,"/api/member/enter-clinic",auth.getBody().path("token").asText(),Map.of("operationId",UUID.randomUUID().toString(),"scene",scene,"name","本人客户"));
        assertEquals(200,enter.getStatusCode().value());String token=enter.getBody().path("token").asText();
        var s=sessions.validate(token).orElseThrow();long patient=get("/api/member/me",token).path("patientId").asLong();
        return new Access(token,s.sessionId(),patient,s.identityId(),scene);
    }
    Set<String> keys(JsonNode node) {var names=new HashSet<String>();node.fieldNames().forEachRemaining(names::add);return names;}
    @Test void ownReadsNeverOpenAnAccountAndUseFixedDto() throws Exception {
        var a=member("13800006001","home-a","clinic-a");
        var r=call(HttpMethod.GET,"/api/member/point",a.token(),null);
        assertEquals(200,r.getStatusCode().value());
        assertEquals(Set.of("balance","asOf"),keys(r.getBody()));assertEquals("0",r.getBody().path("balance").asText());
        assertTrue(r.getHeaders().getCacheControl().contains("no-store"));
        var entries=get("/api/member/point-entries",a.token());assertEquals(Set.of("items","hasMore","nextBeforeId"),keys(entries));
        assertEquals(0,entries.path("items").size());assertTrue(entries.path("nextBeforeId").isNull());
        assertEquals(List.of("0:0:0"),queryStrings("SELECT (SELECT count(*) FROM point_account)||':'||(SELECT count(*) FROM point_entry)||':'||(SELECT count(*) FROM point_operation)"));
    }
    JsonNode post(String path,Object body) {var r=call(HttpMethod.POST,path,owner,body);assertEquals(200,r.getStatusCode().value());return r.getBody();}
    JsonNode adjust(Access a,String amount,String direction,Long original,boolean historical) {
        var f=json.createObjectNode().put("operationId",UUID.randomUUID().toString()).put("points",amount).put("direction",direction)
                .put("reason","内部哨兵赵六13912345678消费888元<script>third-party</script>").put("historicalOutstanding",historical);
        if(original!=null)f.put("originalRewardEntryId",original);
        return post("/api/clinic/patients/"+a.patient()+"/point-adjustments",f).path("entries").get(0);
    }
    JsonNode reward(Access consumer,Access direct,Access indirect,String a,String b) throws Exception {
        exec("UPDATE clinic_patient SET referrer_id="+direct.patient()+" WHERE id="+consumer.patient());
        if(indirect!=null)exec("UPDATE clinic_patient SET referrer_id="+indirect.patient()+" WHERE id="+direct.patient());
        var f=json.createObjectNode().put("operationId",UUID.randomUUID().toString()).put("consumerPatientId",consumer.patient())
                .put("expectedDirectPatientId",direct.patient()).put("note","内部哨兵赵六13912345678消费888元<script>third-party</script>");
        if(indirect==null)f.putNull("expectedIndirectPatientId");else f.put("expectedIndirectPatientId",indirect.patient());
        if(a!=null)f.put("directPoints",a);if(b!=null)f.put("indirectPoints",b);
        return post("/api/clinic/rewards",f).path("entries");
    }
    void safe(JsonNode row) {
        assertEquals(Set.of("id","kind","label","delta","balanceBefore","balanceAfter","recordedAt","originalEntryId"),keys(row));
        for(String field:List.of("id","delta","balanceBefore","balanceAfter"))assertTrue(row.path(field).isTextual(),field);
        for(String sentinel:List.of("赵六","13912345678","888元","<script>","third-party","operationId","source","reason","patientId","level"))
            assertFalse(row.toString().contains(sentinel),sentinel);
    }
    @Test void rewardsAdjustmentsAndLinkedHistoryHaveSafeNamesAndNoInternalSources() throws Exception {
        var a=member("13800006001","home-a","clinic-a");var b=member("13800006002","home-b","clinic-a");var c=member("13800006003","home-c","clinic-a");
        long original=reward(b,a,null,"20",null).get(0).path("id").asLong();
        reward(c,b,a,"5","10");
        adjust(a,"7","ADD",null,false);adjust(a,"3","DEDUCT",original,false);adjust(a,"40","ADD",original,true);
        assertEquals("74",get("/api/member/point",a.token()).path("balance").asText());
        var rows=get("/api/member/point-entries",a.token()).path("items");assertEquals(5,rows.size());
        assertEquals(List.of("历史未兑现奖励补加","奖励登记更正","补加积分","推荐带来的额外奖励","推荐奖励"),
                java.util.stream.StreamSupport.stream(rows.spliterator(),false).map(r->r.path("label").asText()).toList());
        for(var row:rows){safe(row);assertEquals(row,get("/api/member/point-entries/"+row.path("id").asText(),a.token()));}
        assertEquals(Long.toString(original),rows.get(0).path("originalEntryId").asText());
        assertEquals(2,get("/api/member/point-entries?kind=REWARD",a.token()).path("items").size());
        assertEquals(8, get("/api/member/me",a.token()).size());
        assertFalse(get("/api/member/me",a.token()).path("proxy").asBoolean());
    }
    @ParameterizedTest @ValueSource(strings={"patientId=2","tenantId=2","identityId=1","openid=other","kind=ADD","kind=REWARD&kind=ALL","beforeId=0","beforeId=-1","beforeId=1.5","beforeId=9223372036854775808","beforeId=","kind="})
    void invalidOrAccountSelectingQueriesAreRejected(String query) throws Exception {
        var a=member("13800006001","home-a","clinic-a");
        assertEquals(400,call(HttpMethod.GET,"/api/member/point-entries?"+query,a.token(),null).getStatusCode().value());
        assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM point_account"));
    }
    @Test void anotherCustomerClinicAndOriginalEntryAreNeverReadable() throws Exception {
        var a=member("13800006001","home-a","clinic-a");var b=member("13800006002","home-b","clinic-a");var other=member("13800006001","home-a","clinic-b");
        var own=adjust(a,"25","ADD",null,false);var foreign=adjust(b,"99","ADD",null,false);
        for(String id:List.of(own.path("id").asText(),foreign.path("id").asText())) {
            assertEquals(404,call(HttpMethod.GET,"/api/member/point-entries/"+id,other.token(),null).getStatusCode().value());
        }
        assertEquals(404,call(HttpMethod.GET,"/api/member/point-entries/"+foreign.path("id").asText(),a.token(),null).getStatusCode().value());
        assertEquals("0",get("/api/member/point",other.token()).path("balance").asText());
        assertEquals(400,call(HttpMethod.GET,"/api/member/point?patientId="+b.patient(),a.token(),null).getStatusCode().value());
        assertEquals(400,call(HttpMethod.GET,"/api/member/point-entries/"+own.path("id").asText()+"?tenantId=2",a.token(),null).getStatusCode().value());
        assertEquals(1,get("/api/member/point-entries?beforeId="+foreign.path("id").asText(),a.token()).path("items").size());
    }
    @ParameterizedTest @ValueSource(strings={"0","-1","1.1","9223372036854775808","abc"})
    void badDetailIdsReturnNoData(String id) throws Exception {
        var a=member("13800006001","home-a","clinic-a");assertEquals(400,call(HttpMethod.GET,"/api/member/point-entries/"+id,a.token(),null).getStatusCode().value());
    }
    @ParameterizedTest @CsvSource({"PLATFORM,MINIAPP,false","PLATFORM_ADMIN,MINIAPP,false","TENANT,MINIAPP,false","PLATFORM,MINIAPP,true","PLATFORM,PC,false"})
    void nonMemberSourcesCannotReadAnyNewEndpoint(SessionKind kind,SessionChannel channel,boolean restricted) throws Exception {
        String token=sessions.issue(new SessionService.IssueSpec(1L,kind,restricted,kind==SessionKind.TENANT?1L:null,kind==SessionKind.TENANT?RoleType.OWNER:null,0L,0L,channel,"owner")).token();
        for(String path:List.of("/api/member/point","/api/member/point-entries","/api/member/point-entries/1")) {
            assertEquals(403,call(HttpMethod.GET,path,token,null).getStatusCode().value());
            assertEquals(401,call(HttpMethod.GET,path,null,null).getStatusCode().value());
        }
    }
    @Test void largeIntegersAndIdsStayExactAndPaginationDoesNotLeakOrRepeat() throws Exception {
        var a=member("13800006001","home-a","clinic-a");
        adjust(a,"9007199254740993","ADD",null,false);adjust(a,"7","DEDUCT",null,false);
        for(int i=0;i<51;i++)adjust(a,"1","ADD",null,false);
        var page=get("/api/member/point-entries",a.token());assertTrue(page.path("hasMore").asBoolean());assertEquals(50,page.path("items").size());
        var next=get("/api/member/point-entries?beforeId="+page.path("nextBeforeId").asText(),a.token());assertEquals(3,next.path("items").size());assertFalse(next.path("hasMore").asBoolean());
        var ids=new HashSet<String>();for(var r:page.path("items"))assertTrue(ids.add(r.path("id").asText()));for(var r:next.path("items"))assertTrue(ids.add(r.path("id").asText()));
        assertEquals("9007199254741037",get("/api/member/point",a.token()).path("balance").asText());
        assertEquals("-7",next.path("items").get(1).path("delta").asText());
        exec("UPDATE point_entry SET id=9223372036854775807 WHERE id=53");
        var largest=get("/api/member/point-entries",a.token()).path("items").get(0);assertEquals("9223372036854775807",largest.path("id").asText());
        assertEquals(largest,get("/api/member/point-entries/9223372036854775807",a.token()));
    }
    @Test void memberNeverGainsStaffCapabilitiesOrWritesThroughReadRoutes() throws Exception {
        var a=member("13800006001","home-a","clinic-a");
        for(String path:List.of("/api/clinic/patients","/api/clinic/patients/"+a.patient()+"/point","/api/clinic/point-settings","/api/clinic/patients/"+a.patient()+"/reward-context"))
            assertEquals(403,call(HttpMethod.GET,path,a.token(),null).getStatusCode().value());
        for(var method:List.of(HttpMethod.POST,HttpMethod.PUT,HttpMethod.DELETE))assertTrue(call(method,"/api/member/point",a.token(),Map.of()).getStatusCode().is4xxClientError());
        assertEquals(List.of("0:0"),queryStrings("SELECT (SELECT count(*) FROM point_account)||':'||(SELECT count(*) FROM point_operation)"));
    }
    @Test void memberReadIsIndependentOfStaffPointSetting() throws Exception {
        var a=member("13800006001","home-a","clinic-a");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+a.identity()+",1,'FRONTDESK','ACTIVE')");
        String staff=sessions.issue(new SessionService.IssueSpec(a.identity(),SessionKind.TENANT,false,1L,RoleType.FRONTDESK,0L,0L,SessionChannel.MINIAPP,"home-a")).token();
        String path="/api/clinic/patients/"+a.patient()+"/point";
        assertEquals(403,call(HttpMethod.GET,path,staff,null).getStatusCode().value());assertEquals("0",get("/api/member/point",a.token()).path("balance").asText());
        for(boolean allow:List.of(true,false)) {
            var r=call(HttpMethod.PUT,"/api/clinic/point-settings",owner,Map.of("operationId",UUID.randomUUID().toString(),"allowDentistViewPoints",allow));assertEquals(200,r.getStatusCode().value());
            assertEquals(allow?200:403,call(HttpMethod.GET,path,staff,null).getStatusCode().value());get("/api/member/point",a.token());
            assertEquals(403,call(HttpMethod.POST,"/api/clinic/patients/"+a.patient()+"/point-adjustments",staff,Map.of()).getStatusCode().value());
        }
    }
    @ParameterizedTest @ValueSource(strings={"proof-status","proof-version","link","credential-status","credential-owner","credential-app","phone","role","role-version","tenant","tenant-version","logout","expiry"})
    void everyBusinessReadRechecksItsCurrentProofAndLifecycle(String change) throws Exception {
        var a=member("13800006001","home-a","clinic-a");var entry=adjust(a,"5","ADD",null,false).path("id").asText();
        switch(change) {
            case "proof-status"->exec("UPDATE member_authorization SET status='INVALID' WHERE identity_id="+a.identity());
            case "proof-version"->exec("UPDATE member_authorization SET version=version+1 WHERE identity_id="+a.identity());
            case "link"->exec("DELETE FROM member_patient_link WHERE patient_id="+a.patient());
            case "credential-status"->exec("UPDATE wechat_credential SET status='UNBOUND' WHERE identity_id="+a.identity());
            case "credential-owner"->exec("UPDATE wechat_credential SET identity_id=1 WHERE identity_id="+a.identity());
            case "credential-app"->exec("UPDATE wechat_credential SET application='OFFICE_ACCOUNT' WHERE identity_id="+a.identity());
            case "phone"->identities.changePhoneOwn(a.identity(),"13800006999");
            case "role"->exec("UPDATE role SET status='DISABLED' WHERE identity_id="+a.identity());
            case "role-version"->exec("UPDATE role SET version=version+1 WHERE identity_id="+a.identity());
            case "tenant"->exec("UPDATE tenant SET status='DISABLED' WHERE id=1");
            case "tenant-version"->exec("UPDATE tenant SET version=version+1 WHERE id=1");
            case "logout"->sessions.revoke(a.source());
            case "expiry"->exec("UPDATE session SET expires_at=clock_timestamp()-interval '1 second' WHERE id="+a.source());
        }
        for(String path:List.of("/api/member/point","/api/member/point-entries","/api/member/point-entries/"+entry)) {
            var r=call(HttpMethod.GET,path,a.token(),null);assertEquals(401,r.getStatusCode().value());assertFalse(r.getBody().has("balance"));assertFalse(r.getBody().has("items"));
        }
        assertEquals(List.of("5:1"),queryStrings("SELECT balance||':'||(SELECT count(*) FROM point_entry) FROM point_account"));
    }
    JsonNode read(String kind,Access a,String entry) {
        return switch(kind){case "summary"->points.summary(a.source());case "list"->points.entries(a.source(),null,"ALL");default->points.detail(a.source(),entry);};
    }
    final class Held<T> implements AutoCloseable {
        final ExecutorService worker=Executors.newSingleThreadExecutor();final CountDownLatch release=new CountDownLatch(1);final Future<T> result;final int pid;
        Held(Callable<T> action) throws Exception {
            var ready=new CompletableFuture<Integer>();
            result=worker.submit(()->new TransactionTemplate(manager).execute(status->{try{
                T value=action.call();ready.complete(db.queryForObject("SELECT pg_backend_pid()",Integer.class));
                if(!release.await(15,TimeUnit.SECONDS))throw new IllegalStateException("barrier timeout");return value;
            }catch(Exception e){ready.completeExceptionally(e);throw new RuntimeException(e);}}));pid=ready.get(10,TimeUnit.SECONDS);
        }
        T commit() throws Exception {release.countDown();return result.get(10,TimeUnit.SECONDS);}
        public void close() throws Exception {try{commit();}finally{worker.shutdownNow();}}
    }
    void blocked(int pid) throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
        while(System.nanoTime()<end){if(db.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid))",Integer.class,pid)>0)return;Thread.sleep(10);}
        fail("No actual PostgreSQL wait on "+pid);
    }
    @ParameterizedTest @CsvSource({"summary,true,ADD","summary,false,ADD","list,true,ADD","list,false,ADD","detail,true,ADD","detail,false,ADD",
        "summary,true,DEDUCT","summary,false,DEDUCT","list,true,DEDUCT","list,false,DEDUCT","detail,true,DEDUCT","detail,false,DEDUCT",
        "summary,true,REWARD","summary,false,REWARD","list,true,REWARD","list,false,REWARD","detail,true,REWARD","detail,false,REWARD"})
    void customerReadsAndLedgerWritesUseOnlyLegalOrders(String kind,boolean readFirst,String writeKind) throws Exception {
        var a=member("13800006001","home-a","clinic-a");String initial=writeKind.equals("DEDUCT")?"10":"1",after=writeKind.equals("DEDUCT")?"5":"6";
        String entry=adjust(a,initial,"ADD",null,false).path("id").asText();
        long ownerSource=sessions.validate(owner).orElseThrow().sessionId();
        var context=new PointService.Context(ownerSource,1,1);
        Callable<JsonNode> write;
        if(writeKind.equals("REWARD")) {
            var b=member("13800006002","home-b","clinic-a");var c=member("13800006003","home-c","clinic-a");
            exec("UPDATE clinic_patient SET referrer_id="+a.patient()+" WHERE id="+b.patient());exec("UPDATE clinic_patient SET referrer_id="+b.patient()+" WHERE id="+c.patient());
            write=()->employeePoints.reward(context,json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"consumerPatientId",c.patient(),"expectedDirectPatientId",b.patient(),"expectedIndirectPatientId",a.patient(),"directPoints","7","indirectPoints","5")));
        }else write=()->employeePoints.adjust(context,a.patient(),json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"points","5","direction",writeKind,"reason","核对")));
        var worker=Executors.newSingleThreadExecutor();
        try {
            JsonNode seen;
            if(readFirst)try(var first=new Held<>(()->read(kind,a,entry))){var later=worker.submit(write);blocked(first.pid);seen=first.commit();later.get(10,TimeUnit.SECONDS);}
            else try(var first=new Held<>(write)){var later=worker.submit(()->read(kind,a,entry));blocked(first.pid);first.commit();seen=later.get(10,TimeUnit.SECONDS);}
            if(kind.equals("summary"))assertEquals(readFirst?initial:after,seen.path("balance").asText());
            if(kind.equals("list"))assertEquals(readFirst?1:2,seen.path("items").size());
            if(kind.equals("detail"))assertEquals(initial,seen.path("balanceAfter").asText());
            assertEquals(after,points.summary(a.source()).path("balance").asText());
            assertEquals(List.of(after+":"+after),queryStrings("SELECT balance||':'||(SELECT sum(delta) FROM point_entry WHERE patient_id="+a.patient()+") FROM point_account WHERE patient_id="+a.patient()));
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @CsvSource({"stop,true","stop,false","disable,true","disable,false","phone,true","phone,false","unbind,true","unbind,false","logout,true","logout,false","proof,true","proof,false"})
    void allCustomerReadKindsSerializeWithLifecycle(String change,boolean readFirst) throws Exception {
        var a=member("13800006001","home-a","clinic-a");String entry=adjust(a,"1","ADD",null,false).path("id").asText();
        long ownerSource=sessions.validate(owner).orElseThrow().sessionId();
        long credential=db.queryForObject("SELECT id FROM wechat_credential WHERE identity_id=?",Long.class,a.identity());
        Callable<Boolean> lifecycle=()->{
            switch(change){
                case "stop"->members.manage(ownerSource,a.patient(),json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"action","REVOKE","reason","本人要求")));
                case "disable"->tenants.disableTenant(1L,1L);
                case "phone"->identities.changePhoneOwn(a.identity(),"13800006999");
                case "unbind"->credentials.unbind(credential,"IN_PERSON_VERIFICATION","现场核对",1L);
                case "logout"->sessions.revoke(a.source());
                case "proof"->{db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",a.identity());proofs.invalidate(a.identity());}
            }return true;
        };
        Callable<Boolean> reading=()->{try{for(String kind:List.of("summary","list","detail"))read(kind,a,entry);return true;}catch(MemberAccessException e){assertEquals(401,e.status());return false;}};
        var worker=Executors.newSingleThreadExecutor();
        try {
            if(readFirst)try(var first=new Held<>(reading)){var later=worker.submit(lifecycle);blocked(first.pid);assertTrue(first.commit());later.get(10,TimeUnit.SECONDS);}
            else try(var first=new Held<>(lifecycle)){var later=worker.submit(reading);blocked(first.pid);first.commit();assertFalse(later.get(10,TimeUnit.SECONDS));}
            for(String kind:List.of("summary","list","detail"))assertEquals(401,assertThrows(MemberAccessException.class,()->read(kind,a,entry)).status());
        }finally{worker.shutdownNow();}
    }
    void waitExpired(long source) throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
        while(System.nanoTime()<end){if(queryStrings("SELECT (clock_timestamp()>=expires_at)::text FROM session WHERE id="+source).equals(List.of("true")))return;Thread.sleep(10);}
        fail("Database clock never reached expiration");
    }
    @ParameterizedTest @ValueSource(strings={"summary","list","detail"})
    void expirationWhileReadingIsRejectedByFinalDatabaseClockBarrier(String kind) throws Exception {
        var a=member("13800006001","home-a","clinic-a");String entry=adjust(a,"1","ADD",null,false).path("id").asText();
        read(kind,a,entry);
        exec("UPDATE session SET expires_at=clock_timestamp()+interval '1 second' WHERE id="+a.source());
        if(kind.equals("summary"))doAnswer(inv->{Object value=inv.callRealMethod();waitExpired(a.source());return value;})
                .when(db).queryForObject(eq("SELECT clock_timestamp()::text"),eq(String.class));
        else doAnswer(inv->{Object value=inv.callRealMethod();waitExpired(a.source());return value;})
                .when(db).query(startsWith("SELECT e.id,e.kind"),any(RowMapper.class),any(Object[].class));
        assertEquals(401,assertThrows(MemberAccessException.class,()->read(kind,a,entry)).status());
        assertEquals(List.of("1"),queryStrings("SELECT balance FROM point_account"));
    }
    @ParameterizedTest @ValueSource(strings={"summary","list","detail"})
    void queuedReadCannotOutliveItsSourceSession(String kind) throws Exception {
        var a=member("13800006001","home-a","clinic-a");String entry=adjust(a,"1","ADD",null,false).path("id").asText();
        exec("UPDATE session SET expires_at=clock_timestamp()+interval '1 second' WHERE id="+a.source());
        var worker=Executors.newSingleThreadExecutor();
        try(var first=new Held<>(()->db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",a.identity()))) {
            var later=worker.submit(()->read(kind,a,entry));blocked(first.pid);waitExpired(a.source());first.commit();
            var e=assertThrows(ExecutionException.class,()->later.get(10,TimeUnit.SECONDS));assertEquals(401,((MemberAccessException)e.getCause()).status());
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @CsvSource({"summary,true","summary,false","list,true","list,false","detail,true","detail,false"})
    void customerReadCannotCycleWithOwnAdminEnableAudit(String kind,boolean readFirst) throws Exception {
        var a=member("13800001001","admin-also-member","clinic-a");String entry=adjust(a,"1","ADD",null,false).path("id").asText();
        Callable<Boolean> enable=()->{tenants.enableTenant(1L,1L);return true;};
        var worker=Executors.newSingleThreadExecutor();
        try {
            if(readFirst)try(var first=new Held<>(()->read(kind,a,entry))){var later=worker.submit(enable);blocked(first.pid);first.commit();assertTrue(later.get(10,TimeUnit.SECONDS));}
            else try(var first=new Held<>(enable)){var later=worker.submit(()->read(kind,a,entry));blocked(first.pid);first.commit();later.get(10,TimeUnit.SECONDS);}
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void pageCursorDoesNotIncludeNewerConcurrentEntries(boolean readFirst) throws Exception {
        var a=member("13800006001","home-a","clinic-a");long source=sessions.validate(owner).orElseThrow().sessionId();
        var context=new PointService.Context(source,1,1);
        for(int i=0;i<52;i++)employeePoints.adjust(context,a.patient(),json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"points","1","direction","ADD","reason","核对")));
        String cursor=points.entries(a.source(),null,"ALL").path("nextBeforeId").asText();
        Callable<JsonNode> write=()->employeePoints.adjust(context,a.patient(),json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"points","1","direction","ADD","reason","新增")));
        var worker=Executors.newSingleThreadExecutor();JsonNode page;
        try {
            if(readFirst)try(var first=new Held<>(()->points.entries(a.source(),cursor,"ALL"))){var later=worker.submit(write);blocked(first.pid);page=first.commit();later.get(10,TimeUnit.SECONDS);}
            else try(var first=new Held<>(write)){var later=worker.submit(()->points.entries(a.source(),cursor,"ALL"));blocked(first.pid);first.commit();page=later.get(10,TimeUnit.SECONDS);}
            assertEquals(2,page.path("items").size());assertEquals("2",page.path("items").get(0).path("id").asText());
            assertEquals("53",points.entries(a.source(),null,"ALL").path("items").get(0).path("id").asText());
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void dentistCloseDoesNotAffectOwnMemberAndOnlyRejectsNewStaffReads(boolean closeFirst) throws Exception {
        var a=member("13800006001","home-a","clinic-a");exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+a.identity()+",1,'FRONTDESK','ACTIVE')");
        String staff=sessions.issue(new SessionService.IssueSpec(a.identity(),SessionKind.TENANT,false,1L,RoleType.FRONTDESK,0L,0L,SessionChannel.MINIAPP,"home-a")).token();
        var staffContext=new PointService.Context(sessions.validate(staff).orElseThrow().sessionId(),a.identity(),1);
        var ownerContext=new PointService.Context(sessions.validate(owner).orElseThrow().sessionId(),1,1);
        employeePoints.changeSetting(ownerContext,json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"allowDentistViewPoints",true)));
        var ready=new CountDownLatch(1);var release=new CountDownLatch(1);var worker=Executors.newSingleThreadExecutor();
        try {
            if(!closeFirst) {
                var paused=new java.util.concurrent.atomic.AtomicBoolean();
                doAnswer(inv->{Object value=inv.callRealMethod();if(paused.compareAndSet(false,true)){ready.countDown();assertTrue(release.await(8,TimeUnit.SECONDS));}return value;})
                        .when(db).queryForObject(startsWith("SELECT COALESCE((SELECT allow_dentist_view_points"),eq(Boolean.class),anyLong());
                var before=worker.submit(()->employeePoints.summary(staffContext,a.patient()));assertTrue(ready.await(8,TimeUnit.SECONDS));
                employeePoints.changeSetting(ownerContext,json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"allowDentistViewPoints",false)));
                release.countDown();assertEquals("0",before.get(8,TimeUnit.SECONDS).path("balance").asText());
            } else employeePoints.changeSetting(ownerContext,json.valueToTree(Map.of("operationId",UUID.randomUUID().toString(),"allowDentistViewPoints",false)));
            assertEquals(403,assertThrows(PointService.Rejected.class,()->employeePoints.summary(staffContext,a.patient())).status());
            assertEquals("0",points.summary(a.source()).path("balance").asText());
        }finally{release.countDown();worker.shutdownNow();}
    }
}
