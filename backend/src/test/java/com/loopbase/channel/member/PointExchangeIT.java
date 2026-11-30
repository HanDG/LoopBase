package com.loopbase.channel.member;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.platform.LoopBaseApplication;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.channel.wechat.LocalMemberPhoneAuthorization;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.ledger.*;
import com.loopbase.kernel.identity.service.*;
import com.loopbase.kernel.memory.MemberEntryService;
import com.loopbase.kernel.identity.mapper.SessionMapper;
import java.util.concurrent.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.flywaydb.core.Flyway;
import static org.mockito.Mockito.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase",
 "loopbase.member.fake-enabled=true","loopbase.member.application-id=wp52-local","loopbase.member.scenes.clinic-a=1","loopbase.member.scenes.clinic-b=2"})
class PointExchangeIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired LocalMemberPhoneAuthorization provider;
    @Autowired SessionService sessions;
    @Autowired ObjectMapper json;
    @Autowired PointExchangeService exchanges;
    @Autowired PointService ledger;
    @Autowired SessionMapper sessionRows;
    @SpyBean JdbcTemplate db;
    @Autowired PlatformTransactionManager manager;
    @Autowired MemberEntryService members;
    @Autowired TenantService tenants;
    @Autowired IdentityService identities;
    @Autowired CredentialUnbindService credentials;
    @Autowired MemberProofService proofs;
    @Autowired RoleService roles;
    @Autowired MemberPointService memberPoints;
    @Autowired MergeService merges;
    @SpyBean com.loopbase.kernel.memory.PatientMergeGuard mergeGuard;
    String owner;
    record Customer(String token,long patient,long identity,long source) { }
    @BeforeEach void clinic() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('甲诊所','CLINIC','ACTIVE'),('乙诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800009000','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE')");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        owner=sessions.issue(new SessionService.IssueSpec(1L,SessionKind.TENANT,false,1L,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,"wp52-owner")).token();
    }
    ObjectNode form(Object... fields) {var f=json.createObjectNode();for(int n=0;n<fields.length;n+=2)f.set(fields[n].toString(),json.valueToTree(fields[n+1]));return f;}
    String op(){return UUID.randomUUID().toString();}
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body) {
        var h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);
        return rest.exchange(path,method,new HttpEntity<>(body,h),JsonNode.class);
    }
    JsonNode get(String path,String token){var r=call(HttpMethod.GET,path,token,null);assertEquals(200,r.getStatusCode().value(),r.getBody().toString());return r.getBody();}
    JsonNode post(String path,String token,Object body){var r=call(HttpMethod.POST,path,token,body);assertEquals(200,r.getStatusCode().value(),r.getBody().toString());return r.getBody();}
    Customer customer(String phone,String openid,String scene) {
        String n=op();provider.register(new LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p",openid,phone,"wp52-local"));
        var a=post("/api/member/authorize",null,form("operationId",n,"scene",scene,"loginCode",n+"-l","phoneAuthorizationCode",n+"-p"));
        var b=post("/api/member/enter-clinic",a.path("token").asText(),form("operationId",op(),"scene",scene,"name",openid));
        String token=b.path("token").asText();var s=sessions.validate(token).orElseThrow();
        long patient=get("/api/member/exchange-summary",token).path("scope").path("patientId").asLong();return new Customer(token,patient,s.identityId(),s.sessionId());
    }
    Customer customer(){return customer("13800009001","张三","clinic-a");}
    Customer funded(){var a=customer();adjust(a,"100","ADD");return a;}
    @Test void dayFlowKeepsEndedCorrectionSeparateFromNewRequestAndNotifications() throws Exception {
        var a=funded();var old=apply(a,"60");
        amount(balance(a),"100","0","60");
        var redemption=redeem(a,old,"20");amount(balance(a),"80","20","40");
        cancel(a,request(a,old.path("id").asText()));
        assertEquals("80",balance(a).path("balance").asText());
        var next=apply(a,"30");var body=correctionForm(redemption,"10");
        String path="/api/clinic/redemptions/"+redemption.path("id").asText()+"/corrections";
        post(path,owner,body);post(path,owner,body);
        amount(balance(a),"90","0","30");
        assertEquals(next.path("id"),balance(a).path("activeRequest").path("id"));
        var ended=request(a,old.path("id").asText());
        assertEquals("ENDED",ended.path("state").asText());
        assertEquals("10",ended.path("redeemed").asText());
        assertEquals("0",ended.path("pending").asText());
        assertEquals("1",get("/api/clinic/exchange-context",owner).path("openCount").asText());
        var messages=get("/api/member/notices",a.token()).path("items");
        assertEquals(4,messages.size());
        assertEquals(6,get("/api/clinic/notices",owner).path("items").size());
        String before=facts();get("/api/clinic/notices",owner);request(a,old.path("id").asText());
        assertEquals(before,facts());
        assertFalse(messages.toString().contains("13911112222"));
    }
    JsonNode adjust(Customer a,String amount,String direction){return post("/api/clinic/patients/"+a.patient()+"/point-adjustments",owner,form("operationId",op(),"direction",direction,"points",amount,"reason","内部李四13911112222消费888元"));}
    JsonNode apply(Customer a,String points){return post("/api/member/exchange-requests",a.token(),form("operationId",op(),"points",points,"preferredMethod","WECHAT"));}
    JsonNode request(Customer a,String id){return get("/api/member/exchange-requests/"+id,a.token());}
    JsonNode balance(Customer a){return get("/api/member/exchange-summary",a.token());}
    ObjectNode redeemForm(Customer a,JsonNode request,String amount) {
        var active=get("/api/clinic/patients/"+a.patient()+"/exchange-context",owner).path("activeRequest");
        return form("operationId",op(),"points",amount,"method","CASH","confirmedActual",true,"requestId",request==null?null:request.path("id").asText(),
                "expectedRequestVersion",request==null?null:request.path("version").asText(),"expectedActiveRequestId",active.isNull()?null:active.path("id").asText(),"unlinkedConfirmed",request==null);
    }
    JsonNode redeem(Customer a,JsonNode request,String amount){return post("/api/clinic/patients/"+a.patient()+"/redemptions",owner,redeemForm(a,request,amount));}
    ObjectNode correctionForm(JsonNode record,String actual) {
        var current=get("/api/clinic/redemptions/"+record.path("id").asText(),owner);
        return form("operationId",op(),"actualPoints",actual,"expectedVersion",current.path("version").asText(),"expectedRequestVersion",current.path("request").isNull()?null:current.path("request").path("version").asText(),"reason","内部李四13911112222消费888元，核实数量");
    }
    JsonNode correct(JsonNode record,String actual){return post("/api/clinic/redemptions/"+record.path("id").asText()+"/corrections",owner,correctionForm(record,actual));}
    JsonNode cancel(Customer a,JsonNode request){return post("/api/member/exchange-requests/"+request.path("id").asText()+"/cancel",a.token(),form("operationId",op(),"expectedVersion",request.path("version").asText()));}
    void amount(JsonNode r,String b,String a,String p){assertEquals(b,r.path("balance").asText());assertEquals(a,r.path("activeRequest").path("redeemed").asText());assertEquals(p,r.path("activeRequest").path("pending").asText());}
    String facts() throws Exception {
        var result=new ArrayList<String>();for(String t:List.of("point_account","point_exchange_request","point_redemption","point_operation","point_entry"))result.addAll(queryStrings("SELECT to_jsonb(t)::text FROM "+t+" t ORDER BY to_jsonb(t)::text"));return result.toString();
    }
    @Test void applicationDoesNotFreezeOrDeductBalance() throws Exception {
        var a=customer();String token=a.token();long patient=a.patient();
        exec("INSERT INTO point_account(tenant_id,patient_id,balance) VALUES (1,"+patient+",100)");
        var response=call(HttpMethod.POST,"/api/member/exchange-requests",token,Map.of("operationId","request-1","points","60","preferredMethod","WECHAT"));
        assertEquals(200,response.getStatusCode().value());assertEquals("60",response.getBody().path("pending").asText());
        assertEquals(java.util.List.of("100"),queryStrings("SELECT balance FROM point_account"));
    }
    @Test void unauthenticatedRequestCannotCreateBusinessFacts() {
        assertEquals(401,rest.postForEntity("/api/member/exchange-requests",Map.of("operationId","first","points","60","preferredMethod","WECHAT"),JsonNode.class).getStatusCode().value());
    }
    @Test void partialThenFullAndBothHistoriesAgree() {
        var a=funded();var r=apply(a,"60");redeem(a,r,"30");amount(balance(a),"70","30","30");
        redeem(a,request(a,r.path("id").asText()),"30");assertTrue(balance(a).path("activeRequest").isNull());
        var ended=request(a,r.path("id").asText());assertEquals("ENDED",ended.path("state").asText());assertEquals("60",ended.path("redeemed").asText());assertEquals("0",ended.path("pending").asText());
        assertEquals(2,ended.path("redemptions").path("items").size());assertEquals("40",balance(a).path("balance").asText());assertEquals("0",get("/api/clinic/exchange-context",owner).path("openCount").asText());
    }
    @Test void partialCancellationOnlyEndsRemainderAndOldRetryCannotCancelNew() {
        var a=funded();var r=apply(a,"60");redeem(a,r,"30");var current=request(a,r.path("id").asText());
        var f=form("operationId",op(),"expectedVersion",current.path("version").asText());String path="/api/member/exchange-requests/"+r.path("id").asText()+"/cancel";
        var ended=post(path,a.token(),f);assertEquals("30",ended.path("redeemed").asText());assertEquals("0",ended.path("pending").asText());
        var next=apply(a,"40");post(path,a.token(),f);assertEquals(next.path("id"),balance(a).path("activeRequest").path("id"));assertEquals("70",balance(a).path("balance").asText());
    }
    @Test void correctionAddsDifferenceInsteadOfNewRewardOrRedemption() {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"50");correct(d,"30");amount(balance(a),"70","30","30");
        var records=get("/api/member/redemptions",a.token()).path("items");assertEquals(1,records.size());assertEquals("50",records.get(0).path("originalPoints").asText());assertEquals("30",records.get(0).path("actualPoints").asText());
        var entry=get("/api/member/point-entries",a.token()).path("items").get(0);assertEquals("REDEEM_CORRECT",entry.path("kind").asText());assertEquals("20",entry.path("delta").asText());assertEquals("兑现数量更正",entry.path("label").asText());
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void endedRequestNeverReopensOrAltersNewRequest(boolean fulfilled) {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,fulfilled?"60":"50");if(!fulfilled)cancel(a,request(a,r.path("id").asText()));
        var next=apply(a,"40");var old=request(a,r.path("id").asText());correct(d,"30");var after=request(a,r.path("id").asText());
        assertEquals("ENDED",after.path("state").asText());assertEquals("0",after.path("pending").asText());assertEquals(old.path("endedAt"),after.path("endedAt"));
        assertEquals(next.path("id"),balance(a).path("activeRequest").path("id"));assertEquals("40",balance(a).path("activeRequest").path("points").asText());assertEquals("70",balance(a).path("balance").asText());
    }
    @Test void directRedemptionRequiresUnlinkedConfirmationAndCurrentContext() throws Exception {
        var a=funded();var stale=redeemForm(a,null,"20");var r=apply(a,"60");String before=facts();String path="/api/clinic/patients/"+a.patient()+"/redemptions";
        assertEquals(409,call(HttpMethod.POST,path,owner,stale).getStatusCode().value());assertEquals(before,facts());
        var f=redeemForm(a,null,"20");f.put("unlinkedConfirmed",false);assertEquals(400,call(HttpMethod.POST,path,owner,f).getStatusCode().value());
        redeem(a,null,"50");amount(balance(a),"50","0","60");assertTrue(balance(a).path("activeRequest").path("insufficient").asBoolean());assertEquals(r.path("id"),balance(a).path("activeRequest").path("id"));
    }
    @Test void adjustmentsAndUnlinkedCorrectionsOnlyChangeInsufficiency() {
        var a=funded();var d=redeem(a,null,"10");var r=apply(a,"60");adjust(a,"40","DEDUCT");amount(balance(a),"50","0","60");
        correct(d,"20");amount(balance(a),"40","0","60");adjust(a,"30","ADD");assertFalse(balance(a).path("activeRequest").path("insufficient").asBoolean());assertEquals(r.path("id"),balance(a).path("activeRequest").path("id"));
    }
    @Test void duplicateOperationsReplayButIndependentCashPaymentsDoNotMerge() throws Exception {
        var a=funded();var f=form("operationId",op(),"points","60","preferredMethod","CASH");var r=post("/api/member/exchange-requests",a.token(),f);assertEquals(r,post("/api/member/exchange-requests",a.token(),f));
        assertEquals(409,call(HttpMethod.POST,"/api/member/exchange-requests",a.token(),form("operationId",op(),"points","60","preferredMethod","CASH")).getStatusCode().value());
        var payment=redeemForm(a,r,"20");String path="/api/clinic/patients/"+a.patient()+"/redemptions";var d=post(path,owner,payment);String before=facts();post(path,owner,payment);assertEquals(before,facts());
        redeem(a,request(a,r.path("id").asText()),"20");amount(balance(a),"60","40","20");var correction=correctionForm(d,"10");String cp="/api/clinic/redemptions/"+d.path("id").asText()+"/corrections";
        post(cp,owner,correction);before=facts();post(cp,owner,correction);assertEquals(before,facts());amount(balance(a),"70","30","30");
    }
    @ParameterizedTest @ValueSource(strings={"0","-1","1.5","1e2","","9223372036854775808","01"}) void malformedQuantitiesNeverWrite(String amount) throws Exception {
        var a=funded();String before=facts();assertEquals(400,call(HttpMethod.POST,"/api/member/exchange-requests",a.token(),form("operationId",op(),"points",amount,"preferredMethod","WECHAT")).getStatusCode().value());assertEquals(before,facts());
    }
    @Test void failedCorrectionsRollBackEveryBusinessRecord() throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"30");var f=correctionForm(d,"80");String path="/api/clinic/redemptions/"+d.path("id").asText()+"/corrections";
        String before=facts();assertEquals(409,call(HttpMethod.POST,path,owner,f).getStatusCode().value());assertEquals(before,facts());
        cancel(a,request(a,r.path("id").asText()));var next=apply(a,"60");redeem(a,next,"60");f=correctionForm(d,"50");before=facts();assertEquals(409,call(HttpMethod.POST,path,owner,f).getStatusCode().value());assertEquals(before,facts());
        f=correctionForm(d,"20");f.put("reason","");assertEquals(400,call(HttpMethod.POST,path,owner,f).getStatusCode().value());assertEquals(before,facts());
    }
    @Test void zeroBalanceDoesNotOpenAccountAndStaleVersionIsRejected() throws Exception {
        var a=customer();assertEquals(409,call(HttpMethod.POST,"/api/member/exchange-requests",a.token(),form("operationId",op(),"points","1","preferredMethod","CASH")).getStatusCode().value());assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM point_account"));
        adjust(a,"100","ADD");var r=apply(a,"60");redeem(a,r,"20");assertEquals(409,call(HttpMethod.POST,"/api/member/exchange-requests/"+r.path("id").asText()+"/cancel",a.token(),form("operationId",op(),"expectedVersion",r.path("version").asText())).getStatusCode().value());
    }
    @Test void anotherCustomerAndClinicCannotReadOrCancel() {
        var a=funded();var b=customer("13800009002","李四","clinic-a");var other=customer("13800009001","张三","clinic-b");var r=apply(a,"60");var d=redeem(a,r,"20");
        for(var outsider:List.of(b,other))for(String path:List.of("/api/member/exchange-requests/"+r.path("id").asText(),"/api/member/redemptions/"+d.path("id").asText()))assertEquals(404,call(HttpMethod.GET,path,outsider.token(),null).getStatusCode().value());
        assertEquals(404,call(HttpMethod.POST,"/api/member/exchange-requests/"+r.path("id").asText()+"/cancel",b.token(),form("operationId",op(),"expectedVersion","2")).getStatusCode().value());assertTrue(balance(other).path("activeRequest").isNull());
    }
    @Test void customerProjectionHasNoInternalReasonsOrThirdPartyFacts() {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"50");correct(d,"30");
        for(String path:List.of("/api/member/exchange-summary","/api/member/exchange-requests","/api/member/exchange-requests/"+r.path("id").asText(),"/api/member/redemptions","/api/member/redemptions/"+d.path("id").asText())) {
            var response=call(HttpMethod.GET,path,a.token(),null);assertEquals(200,response.getStatusCode().value());assertTrue(response.getHeaders().getCacheControl().contains("no-store"));
            for(String sentinel:List.of("内部","李四","13911112222","888元","reason","source_snapshot","actorId","payload"))assertFalse(response.getBody().toString().contains(sentinel),sentinel);
        }
        assertTrue(get("/api/clinic/redemptions/"+d.path("id").asText(),owner).toString().contains("核实数量"));for(var entry:get("/api/member/point-entries",a.token()).path("items"))assertEquals(8,entry.size());
    }
    @ParameterizedTest @CsvSource({"PLATFORM,MINIAPP,false","PLATFORM_ADMIN,MINIAPP,false","PLATFORM,MINIAPP,true","PLATFORM,PC,false","TENANT,MINIAPP,false"})
    void nonMemberSourcesCannotUseAnyCustomerExchangeEndpoint(SessionKind kind,SessionChannel channel,boolean restricted) {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");
        String token=kind==SessionKind.TENANT?owner:sessions.issue(new SessionService.IssueSpec(1L,kind,restricted,null,null,null,null,channel,"wp52-owner")).token();
        for(String path:List.of("/api/member/exchange-summary","/api/member/exchange-requests","/api/member/redemptions","/api/member/exchange-requests/"+r.path("id").asText(),"/api/member/redemptions/"+d.path("id").asText()))
            assertTrue(call(HttpMethod.GET,path,token,null).getStatusCode().is4xxClientError());
        assertTrue(call(HttpMethod.POST,"/api/member/exchange-requests",token,form("operationId",op(),"points","1","preferredMethod","CASH")).getStatusCode().is4xxClientError());
    }
    @ParameterizedTest @ValueSource(strings={"proof-status","proof-version","link","credential-status","credential-owner","credential-app","phone","role","role-version","tenant","tenant-version","logout","expiry"})
    void everyExchangeEndpointRechecksCurrentQualification(String change) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");String before=facts();
        switch(change) {
            case "proof-status"->exec("UPDATE member_authorization SET status='INVALID' WHERE identity_id="+a.identity());
            case "proof-version"->exec("UPDATE member_authorization SET version=version+1 WHERE identity_id="+a.identity());
            case "link"->exec("DELETE FROM member_patient_link WHERE patient_id="+a.patient());
            case "credential-status"->exec("UPDATE wechat_credential SET status='UNBOUND' WHERE identity_id="+a.identity());
            case "credential-owner"->exec("UPDATE wechat_credential SET identity_id=1 WHERE identity_id="+a.identity());
            case "credential-app"->exec("UPDATE wechat_credential SET application='OFFICE_ACCOUNT' WHERE identity_id="+a.identity());
            case "phone"->exec("UPDATE identity SET phone='13800009999' WHERE id="+a.identity());
            case "role"->exec("UPDATE role SET status='DISABLED' WHERE identity_id="+a.identity());
            case "role-version"->exec("UPDATE role SET version=version+1 WHERE identity_id="+a.identity());
            case "tenant"->exec("UPDATE tenant SET status='DISABLED' WHERE id=1");
            case "tenant-version"->exec("UPDATE tenant SET version=version+1 WHERE id=1");
            case "logout"->sessions.revoke(a.source());
            case "expiry"->exec("UPDATE session SET expires_at=clock_timestamp()-interval '1 second' WHERE id="+a.source());
        }
        for(String path:List.of("/api/member/exchange-summary","/api/member/exchange-requests","/api/member/redemptions","/api/member/exchange-requests/"+r.path("id").asText(),"/api/member/redemptions/"+d.path("id").asText()))assertEquals(401,call(HttpMethod.GET,path,a.token(),null).getStatusCode().value());
        assertEquals(401,call(HttpMethod.POST,"/api/member/exchange-requests/"+r.path("id").asText()+"/cancel",a.token(),form("operationId",op(),"expectedVersion","2")).getStatusCode().value());assertEquals(before,facts());
    }
    @Test void employeeVisibilityIsReadOnlyAndIndependentOfOwnMembership() throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+a.identity()+",1,'FRONTDESK','ACTIVE')");
        String employee=sessions.issue(new SessionService.IssueSpec(a.identity(),SessionKind.TENANT,false,1L,RoleType.FRONTDESK,0L,0L,SessionChannel.MINIAPP,"张三")).token();
        for(boolean allow:List.of(false,true,false)) {
            var f=form("operationId",op(),"allowDentistViewPoints",allow);assertEquals(200,call(HttpMethod.PUT,"/api/clinic/point-settings",owner,f).getStatusCode().value());
            for(String path:List.of("/api/clinic/exchange-context","/api/clinic/exchange-requests","/api/clinic/exchange-requests/"+r.path("id").asText(),"/api/clinic/redemptions/"+d.path("id").asText()))assertEquals(allow?200:403,call(HttpMethod.GET,path,employee,null).getStatusCode().value());
            assertEquals(403,call(HttpMethod.POST,"/api/clinic/exchange-requests/"+r.path("id").asText()+"/cancel",employee,form("operationId",op(),"expectedVersion","2","communicated",true)).getStatusCode().value());
            assertEquals(403,call(HttpMethod.POST,"/api/clinic/patients/"+a.patient()+"/redemptions",employee,redeemForm(a,request(a,r.path("id").asText()),"1")).getStatusCode().value());
            assertEquals(403,call(HttpMethod.POST,"/api/clinic/redemptions/"+d.path("id").asText()+"/corrections",employee,correctionForm(d,"10")).getStatusCode().value());amount(balance(a),"80","20","40");
        }
    }
    @ParameterizedTest @ValueSource(strings={"patientId=1","tenantId=2","actorId=1","beforeId=0","beforeId=1&beforeId=2","state=BAD"})
    void accountSelectorsAndInvalidQueriesAreRejected(String query) {
        var a=funded();assertEquals(400,call(HttpMethod.GET,"/api/member/exchange-requests?"+query,a.token(),null).getStatusCode().value());
    }
    final class Held implements AutoCloseable {
        final ExecutorService worker=Executors.newSingleThreadExecutor();final CountDownLatch release=new CountDownLatch(1);final Future<JsonNode> result;final int pid;
        Held(Callable<JsonNode> action) throws Exception {
            var ready=new CompletableFuture<Integer>();
            result=worker.submit(()->new TransactionTemplate(manager).execute(tx->{try {
                var value=action.call();ready.complete(db.queryForObject("SELECT pg_backend_pid()",Integer.class));
                if(!release.await(15,TimeUnit.SECONDS))throw new IllegalStateException("barrier timeout");return value;
            }catch(Exception e){ready.completeExceptionally(e);throw new RuntimeException(e);}}));pid=ready.get(10,TimeUnit.SECONDS);
        }
        JsonNode commit() throws Exception{release.countDown();return result.get(10,TimeUnit.SECONDS);}
        public void close() throws Exception{try{commit();}finally{worker.shutdownNow();}}
    }
    void blocked(int pid) throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
        while(System.nanoTime()<end){if(db.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid))",Integer.class,pid)>0)return;Thread.sleep(10);}
        fail("No actual PostgreSQL wait on "+pid);
    }
    JsonNode ordered(Callable<JsonNode> first,Callable<JsonNode> second) throws Exception {
        var worker=Executors.newSingleThreadExecutor();
        try(var held=new Held(first)) {
            var later=worker.submit(()->{try{return second.call();}catch(PointService.Rejected e){return json.createObjectNode().put("rejected",e.status());}});
            blocked(held.pid);held.commit();return later.get(10,TimeUnit.SECONDS);
        }finally{worker.shutdownNow();}
    }
    long ownerSource(){return sessions.validate(owner).orElseThrow().sessionId();}
    @ParameterizedTest @ValueSource(booleans={true,false}) void simultaneousApplicationsHaveOneLiveRequest(boolean sameOperation) throws Exception {
        var a=funded();var f=form("operationId",op(),"points","60","preferredMethod","CASH");var g=f.deepCopy();if(!sameOperation)g.put("operationId",op());
        var second=ordered(()->exchanges.apply(a.source(),f),()->exchanges.apply(a.source(),g));
        if(sameOperation)assertEquals("60",second.path("pending").asText());else assertEquals(409,second.path("rejected").asInt());
        assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM point_exchange_request"));amount(balance(a),"100","0","60");
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void cancellationAndRedemptionSerializeWithoutDoubleProcessing(boolean cancelFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var payment=redeemForm(a,r,"30");var cancel=form("operationId",op(),"expectedVersion",r.path("version").asText());long ownerSource=ownerSource();
        Callable<JsonNode> c=()->exchanges.cancel(a.source(),true,r.path("id").asText(),cancel),p=()->exchanges.redeem(ownerSource,Long.toString(a.patient()),payment);
        var loser=ordered(cancelFirst?c:p,cancelFirst?p:c);assertEquals(409,loser.path("rejected").asInt());
        assertEquals(cancelFirst?"100":"70",balance(a).path("balance").asText());
        if(!cancelFirst)cancel(a,request(a,r.path("id").asText()));assertEquals("0",request(a,r.path("id").asText()).path("pending").asText());
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void oldCorrectionAndNewApplicationOnlyShareBalance(boolean correctionFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"50");cancel(a,request(a,r.path("id").asText()));
        var f=correctionForm(d,"60");var next=form("operationId",op(),"points","50","preferredMethod","CASH");long ownerSource=ownerSource();
        Callable<JsonNode> c=()->exchanges.correct(ownerSource,d.path("id").asText(),f),n=()->exchanges.apply(a.source(),next);
        var second=ordered(correctionFirst?c:n,correctionFirst?n:c);
        assertEquals("40",balance(a).path("balance").asText());assertEquals("ENDED",request(a,r.path("id").asText()).path("state").asText());
        if(correctionFirst){assertEquals(409,second.path("rejected").asInt());assertTrue(balance(a).path("activeRequest").isNull());}
        else {assertEquals("50",balance(a).path("activeRequest").path("points").asText());assertTrue(balance(a).path("activeRequest").path("insufficient").asBoolean());}
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void directPaymentCannotSilentlyIgnoreANewApplication(boolean paymentFirst) throws Exception {
        var a=funded();var f=redeemForm(a,null,"20");var request=form("operationId",op(),"points","60","preferredMethod","CASH");long source=ownerSource();
        Callable<JsonNode> p=()->exchanges.redeem(source,Long.toString(a.patient()),f),n=()->exchanges.apply(a.source(),request);
        var second=ordered(paymentFirst?p:n,paymentFirst?n:p);
        if(paymentFirst)assertEquals("60",second.path("points").asText());else assertEquals(409,second.path("rejected").asInt());
        amount(balance(a),paymentFirst?"80":"100","0","60");
    }
    @Test void exactIdsSurviveRealJsonFromServerToCustomerAndStaffConsumers() throws Exception {
        exec("ALTER SEQUENCE clinic_patient_id_seq RESTART WITH 9007199254740992");
        exec("ALTER SEQUENCE identity_id_seq RESTART WITH 9007199254740992");
        exec("ALTER SEQUENCE point_entry_id_seq RESTART WITH 9007199254740992");
        var a=funded();var b=customer("13800009002","李四","clinic-a");adjust(b,"100","ADD");
        var fixture=json.createObjectNode();fixture.set("memberMeA",get("/api/member/me",a.token()));fixture.set("memberMeB",get("/api/member/me",b.token()));
        fixture.set("memberSummaryA",balance(a));fixture.set("memberSummaryB",balance(b));
        fixture.set("patients",get("/api/clinic/patients?query=",owner));
        fixture.set("staffMe",get("/api/me",owner));fixture.set("capability",get("/api/clinic/point-settings",owner));
        fixture.set("patientA",get("/api/clinic/patients/"+a.patient(),owner));
        for(int n=0;n<51;n++)adjust(a,"1","ADD");
        fixture.set("entriesA",get("/api/clinic/patients/"+a.patient()+"/point-entries",owner));
        fixture.set("memberSummaryA",balance(a));
        assertTrue(fixture.path("entriesA").path("hasMore").asBoolean());assertTrue(fixture.path("entriesA").path("nextBeforeId").isTextual());
        assertEquals("9007199254740992",fixture.path("memberSummaryA").path("scope").path("patientId").asText());
        assertEquals("9007199254740993",fixture.path("memberSummaryB").path("scope").path("patientId").asText());
        assertTrue(fixture.path("patients").path("patients").get(0).path("id").isTextual());assertTrue(fixture.path("entriesA").path("items").get(0).path("id").isTextual());
        for(int n=0;n<2;n++) {
            var customer=n==0?a:b;long tenant=9007199254740992L+n;
            exec("INSERT INTO tenant(id,name,business_type,status) VALUES ("+tenant+",'大ID诊所','CLINIC','ACTIVE')");
            exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+customer.identity()+","+tenant+",'OWNER','ACTIVE')");
            String token=sessions.issue(new SessionService.IssueSpec(customer.identity(),SessionKind.TENANT,false,tenant,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,n==0?"张三":"李四")).token();
            fixture.set("ownerMe"+n,get("/api/me",token));fixture.set("ownerScope"+n,get("/api/clinic/exchange-context",token));
            assertEquals(Long.toString(tenant),fixture.path("ownerScope"+n).path("scope").path("tenantId").asText());
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of("/tmp/wp52-id-http.json"),fixture.toPrettyString());
    }
    @Test void legacyNumericIdPayloadAndCanonicalStringPayloadReplayTheSameOperation() {
        var a=funded();var f=form("operationId",op(),"direction","DEDUCT","points","1","originalRewardEntryId",1,"reason","核对");
        // Only an original REWARD is a legal link; create one through the existing API.
        var b=customer("13800009002","李四","clinic-a");
        var referral=call(HttpMethod.PUT,"/api/clinic/patients/"+b.patient()+"/referrer",owner,form("operationId",op(),"referrerId",a.patient(),"historical",true));
        assertEquals(200,referral.getStatusCode().value());
        var rewardForm=form("operationId",op(),"consumerPatientId",b.patient(),"expectedDirectPatientId",a.patient(),"expectedIndirectPatientId",null,"directPoints","5","note","");
        var first=post("/api/clinic/rewards",owner,rewardForm);rewardForm.put("consumerPatientId",Long.toString(b.patient())).put("expectedDirectPatientId",Long.toString(a.patient()));
        assertEquals(first,post("/api/clinic/rewards",owner,rewardForm));
        f.put("originalRewardEntryId",first.path("entries").get(0).path("id").asLong());
        var adjusted=post("/api/clinic/patients/"+a.patient()+"/point-adjustments",owner,f);f.put("originalRewardEntryId",f.path("originalRewardEntryId").asText());assertEquals(adjusted,post("/api/clinic/patients/"+a.patient()+"/point-adjustments",owner,f));
    }
    @Test void historyAndRequestRedemptionListsHaveIndependentExactCursors() {
        var a=funded();var r=apply(a,"60");
        for(int n=0;n<55;n++)redeem(a,request(a,r.path("id").asText()),"1");
        var path="/api/member/redemptions?requestId="+r.path("id").asText();var first=get(path,a.token());assertEquals(50,first.path("items").size());assertTrue(first.path("hasMore").asBoolean());
        var second=get(path+"&beforeId="+first.path("nextBeforeId").asText(),a.token());assertEquals(5,second.path("items").size());assertTrue(second.path("nextBeforeId").isNull());
        var ids=new HashSet<String>();for(var row:first.path("items"))assertTrue(ids.add(row.path("id").asText()));for(var row:second.path("items"))assertTrue(ids.add(row.path("id").asText()));
        var history=request(a,r.path("id").asText()).path("history");assertEquals(50,history.path("items").size());assertEquals(6,get("/api/member/exchange-requests/"+r.path("id").asText()+"?beforeId="+history.path("nextBeforeId").asText(),a.token()).path("history").path("items").size());
        var b=customer("13800009002","李四","clinic-a");assertEquals(404,call(HttpMethod.GET,path,b.token(),null).getStatusCode().value());amount(balance(a),"45","55","5");
    }
    @ParameterizedTest @CsvSource({"point_redemption,INSERT","point_exchange_request,UPDATE","point_operation,INSERT","point_entry,INSERT","point_account,UPDATE","point_operation,UPDATE"})
    void failureAtEveryWriteStepRollsBackTheWholeExchange(String table,String event) throws Exception {
        var a=funded();var r=apply(a,"60");var f=redeemForm(a,r,"30");String before=facts();
        exec("CREATE FUNCTION wp52_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'wp52 injected failure'; END $$");
        exec("CREATE TRIGGER wp52_failure BEFORE "+event+" ON "+table+" FOR EACH ROW EXECUTE FUNCTION wp52_failure()");
        try {assertTrue(call(HttpMethod.POST,"/api/clinic/patients/"+a.patient()+"/redemptions",owner,f).getStatusCode().is5xxServerError());assertEquals(before,facts());}
        finally {exec("DROP TRIGGER wp52_failure ON "+table);exec("DROP FUNCTION wp52_failure()");}
    }
    void expired(long source) throws Exception {
        long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
        while(System.nanoTime()<limit) {if(Boolean.TRUE.equals(db.queryForObject("SELECT expires_at<=clock_timestamp() FROM session WHERE id=?",Boolean.class,source)))return;Thread.sleep(10);}
        fail("Database clock did not reach source expiry");
    }
    @ParameterizedTest @ValueSource(strings={"summary","list","request","redemption","apply","cancel","redeem","correct"})
    void finalDatabaseClockRejectsRealExpiryWithoutPartialBusinessData(String kind) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");var payment=redeemForm(a,request(a,r.path("id").asText()),"10");var correction=correctionForm(d,"10");
        if(kind.equals("apply"))cancel(a,request(a,r.path("id").asText()));
        long source=Set.of("redeem","correct").contains(kind)?ownerSource():a.source();String before=facts();
        exec("UPDATE session SET expires_at=clock_timestamp()+interval '1 second' WHERE id="+source);
        var once=new AtomicBoolean();
        doAnswer(inv->{if(once.compareAndSet(false,true))expired(source);return inv.callRealMethod();}).when(db).queryForObject(startsWith("SELECT count(*) FROM session WHERE id=? AND revoked=false AND expires_at>clock_timestamp()"),eq(Long.class),anyLong());
        try {
            var error=assertThrows(PointService.Rejected.class,()->{
                switch(kind) {
                    case "summary"->exchanges.summary(source,true,null);
                    case "list"->exchanges.list(source,true,true,null,"ALL",null,null);
                    case "request"->exchanges.detail(source,true,true,r.path("id").asText(),null);
                    case "redemption"->exchanges.detail(source,true,false,d.path("id").asText(),null);
                    case "apply"->exchanges.apply(source,form("operationId",op(),"points","10","preferredMethod","CASH"));
                    case "cancel"->exchanges.cancel(source,true,r.path("id").asText(),form("operationId",op(),"expectedVersion","2"));
                    case "redeem"->exchanges.redeem(source,Long.toString(a.patient()),payment);
                    case "correct"->exchanges.correct(source,d.path("id").asText(),correction);
                }
            });assertEquals(401,error.status());assertTrue(once.get());assertEquals(before,facts());
        }finally{reset(db);}
    }
    @ParameterizedTest @CsvSource({"stop,true","stop,false","disable,true","disable,false","phone,true","phone,false","unbind,true","unbind,false","logout,true","logout,false","proof,true","proof,false"})
    void memberWritesSerializeWithAccessAndSessionInvalidation(String change,boolean writeFirst) throws Exception {
        var a=funded();long ownerSource=ownerSource();long credential=db.queryForObject("SELECT id FROM wechat_credential WHERE identity_id=?",Long.class,a.identity());
        Callable<JsonNode> lifecycle=()->{
            switch(change) {
                case "stop"->members.manage(ownerSource,a.patient(),form("operationId",op(),"action","REVOKE","reason","本人要求"));
                case "disable"->tenants.disableTenant(1L,1L);
                case "phone"->identities.changePhoneOwn(a.identity(),"13800009999");
                case "unbind"->credentials.unbind(credential,"IN_PERSON_VERIFICATION","现场核对",1L);
                case "logout"->sessions.revoke(a.source());
                case "proof"->{db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",a.identity());proofs.invalidate(a.identity());}
            }return json.createObjectNode().put("done",true);
        };
        Callable<JsonNode> write=()->exchanges.apply(a.source(),form("operationId",op(),"points","60","preferredMethod","CASH"));
        var second=ordered(writeFirst?write:lifecycle,writeFirst?lifecycle:write);
        if(!writeFirst)assertEquals(401,second.path("rejected").asInt());
        assertEquals(List.of(writeFirst?"1":"0"),queryStrings("SELECT count(*) FROM point_exchange_request"));assertEquals(List.of("100"),queryStrings("SELECT balance FROM point_account"));
        assertEquals(401,call(HttpMethod.GET,"/api/member/exchange-summary",a.token(),null).getStatusCode().value());
    }
    @ParameterizedTest @CsvSource({"ADD,true","ADD,false","DEDUCT,true","DEDUCT,false"})
    void existingPointWritesAndNewApplicationsShareOneAccountProtocol(String direction,boolean oldFirst) throws Exception {
        var a=funded();long source=ownerSource();
        Callable<JsonNode> old=()->ledger.adjust(new PointService.Context(source,1,1),a.patient(),form("operationId",op(),"direction",direction,"points","50","reason","核对"));
        Callable<JsonNode> next=()->exchanges.apply(a.source(),form("operationId",op(),"points","60","preferredMethod","CASH"));
        var second=ordered(oldFirst?old:next,oldFirst?next:old);
        assertEquals(direction.equals("ADD")?"150":"50",balance(a).path("balance").asText());
        if(direction.equals("DEDUCT") && oldFirst){assertEquals(409,second.path("rejected").asInt());assertTrue(balance(a).path("activeRequest").isNull());}
        else {assertEquals("60",balance(a).path("activeRequest").path("pending").asText());assertEquals(direction.equals("DEDUCT"),balance(a).path("activeRequest").path("insufficient").asBoolean());}
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void simultaneousCorrectionsUseBothRecordAndRequestVersions(boolean sameRecord) throws Exception {
        var a=funded();var r=apply(a,"60");var first=redeem(a,r,"20");var second=redeem(a,request(a,r.path("id").asText()),"20");
        ObjectNode f=correctionForm(first,"10"),g=correctionForm(sameRecord?first:second,"15");long source=ownerSource();
        var loser=ordered(()->exchanges.correct(source,first.path("id").asText(),f),()->exchanges.correct(source,(sameRecord?first:second).path("id").asText(),g));
        assertEquals(409,loser.path("rejected").asInt());amount(balance(a),"70","30","30");
    }
    @ParameterizedTest @CsvSource({"summary,true","summary,false","list,true","list,false","request,true","request,false","redemption,true","redemption,false"})
    void newReadViewsNeverObserveHalfOfARecordedPayment(String kind,boolean readFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"10");var f=redeemForm(a,request(a,r.path("id").asText()),"20");long source=ownerSource();
        Callable<JsonNode> reading=()->switch(kind) {
            case "summary"->exchanges.summary(a.source(),true,null);
            case "list"->exchanges.list(a.source(),true,true,null,"ALL",null,null);
            case "request"->exchanges.detail(a.source(),true,true,r.path("id").asText(),null);
            default->exchanges.detail(a.source(),true,false,d.path("id").asText(),null);
        };
        Callable<JsonNode> write=()->exchanges.redeem(source,Long.toString(a.patient()),f);
        ordered(readFirst?reading:write,readFirst?write:reading);amount(balance(a),"70","30","30");
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void memberWriteDoesNotReverseTheAdminEnableAuditLocks(boolean writeFirst) throws Exception {
        var admin=customer("13800009000","管理员本人","clinic-a");adjust(admin,"100","ADD");
        Callable<JsonNode> write=()->exchanges.apply(admin.source(),form("operationId",op(),"points","60","preferredMethod","CASH"));
        Callable<JsonNode> enable=()->{tenants.enableTenant(1L,1L);return json.createObjectNode().put("done",true);};
        ordered(writeFirst?write:enable,writeFirst?enable:write);amount(balance(admin),"100","0","60");
    }
    @Test void ownerCancellationRequiresCommunicationAndOpenCorrectionCanCompleteRequest() {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"50");String path="/api/clinic/exchange-requests/"+r.path("id").asText()+"/cancel";
        assertEquals(400,call(HttpMethod.POST,path,owner,form("operationId",op(),"expectedVersion","2","communicated",false)).getStatusCode().value());
        correct(d,"60");assertEquals("ENDED",request(a,r.path("id").asText()).path("state").asText());assertTrue(balance(a).path("activeRequest").isNull());
        var next=apply(a,"20");var ended=post("/api/clinic/exchange-requests/"+next.path("id").asText()+"/cancel",owner,form("operationId",op(),"expectedVersion","1","communicated",true));
        assertEquals("OWNER",ended.path("endedByRole").asText());assertEquals("40",balance(a).path("balance").asText());
    }
    @ParameterizedTest @CsvSource({"redeem,TRANSFER,true","redeem,TRANSFER,false","redeem,DISABLE,true","redeem,DISABLE,false","redeem,LOGOUT,true","redeem,LOGOUT,false","correct,TRANSFER,true","correct,TRANSFER,false","correct,DISABLE,true","correct,DISABLE,false","correct,LOGOUT,true","correct,LOGOUT,false"})
    void ownerExchangeWritesAndOwnerLifecycleHaveOnlyLegalOrders(String kind,String action,boolean writeFirst) throws Exception {
        var a=funded();customer("13800009002","新老板","clinic-a");var r=apply(a,"60");var d=redeem(a,r,"20");
        var payment=redeemForm(a,request(a,r.path("id").asText()),"30");var correction=correctionForm(d,"10");long source=ownerSource();
        Callable<JsonNode> write=()->kind.equals("redeem")?exchanges.redeem(source,Long.toString(a.patient()),payment):exchanges.correct(source,d.path("id").asText(),correction);
        Callable<JsonNode> lifecycle=()->{switch(action){case "TRANSFER"->roles.transferOwner(1L,"13800009002",1L);case "DISABLE"->tenants.disableTenant(1L,1L);default->sessions.revoke(source);}return json.createObjectNode().put("done",true);};
        var second=ordered(writeFirst?write:lifecycle,writeFirst?lifecycle:write);
        if(!writeFirst)assertEquals(401,second.path("rejected").asInt());
        assertEquals(List.of(writeFirst?(kind.equals("redeem")?"50":"90"):"80"),queryStrings("SELECT balance FROM point_account"));
    }
    @ParameterizedTest @CsvSource({"summary,true","summary,false","list,true","list,false","request,true","request,false","redemption,true","redemption,false"})
    void closingDentistReadPermissionDoesNotAffectOwnMembership(String kind,boolean closeFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+a.identity()+",1,'FRONTDESK','ACTIVE')");
        long staff=sessions.validate(sessions.issue(new SessionService.IssueSpec(a.identity(),SessionKind.TENANT,false,1L,RoleType.FRONTDESK,0L,0L,SessionChannel.MINIAPP,"张三")).token()).orElseThrow().sessionId();
        var c=new PointService.Context(ownerSource(),1,1);ledger.changeSetting(c,form("operationId",op(),"allowDentistViewPoints",true));
        Callable<JsonNode> read=()->switch(kind){case "summary"->exchanges.summary(staff,false,Long.toString(a.patient()));case "list"->exchanges.list(staff,false,true,null,"ALL",null,null);case "request"->exchanges.detail(staff,false,true,r.path("id").asText(),null);default->exchanges.detail(staff,false,false,d.path("id").asText(),null);};
        Callable<JsonNode> close=()->ledger.changeSetting(c,form("operationId",op(),"allowDentistViewPoints",false));
        var second=ordered(closeFirst?close:read,closeFirst?read:close);if(closeFirst)assertEquals(403,second.path("rejected").asInt());
        assertEquals(403,assertThrows(PointService.Rejected.class,read::call).status());amount(balance(a),"80","20","40");
    }
    @ParameterizedTest @CsvSource({"cancel,true","cancel,false","last,true","last,false"})
    void correctionsAndRequestEndingHaveOnlyVersionedLegalOrders(String ending,boolean correctFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"40");var current=request(a,r.path("id").asText());
        var correction=correctionForm(d,"30");var payment=redeemForm(a,current,"20");
        var cancel=form("operationId",op(),"expectedVersion",current.path("version").asText());long source=ownerSource();
        Callable<JsonNode> c=()->exchanges.correct(source,d.path("id").asText(),correction);
        Callable<JsonNode> e=()->ending.equals("cancel")?exchanges.cancel(a.source(),true,r.path("id").asText(),cancel):exchanges.redeem(source,Long.toString(a.patient()),payment);
        var loser=ordered(correctFirst?c:e,correctFirst?e:c);assertEquals(409,loser.path("rejected").asInt());
        assertEquals(correctFirst?"70":ending.equals("cancel")?"60":"40",balance(a).path("balance").asText());
        assertEquals(correctFirst?"OPEN":"ENDED",request(a,r.path("id").asText()).path("state").asText());
        if(!correctFirst){var closed=request(a,r.path("id").asText());correct(d,"30");var after=request(a,r.path("id").asText());assertEquals("ENDED",after.path("state").asText());assertEquals(closed.path("endedAt"),after.path("endedAt"));}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void simultaneousPaymentsNeverDoubleDebitAnOperationOrOverrunTheRequest(boolean sameOperation) throws Exception {
        var a=funded();var r=apply(a,"60");var first=redeemForm(a,r,"40");var second=first.deepCopy();if(!sameOperation)second.put("operationId",op());long source=ownerSource();
        var result=ordered(()->exchanges.redeem(source,Long.toString(a.patient()),first),()->exchanges.redeem(source,Long.toString(a.patient()),second));
        if(sameOperation)assertEquals("40",result.path("actualPoints").asText());else assertEquals(409,result.path("rejected").asInt());
        amount(balance(a),"60","40","20");assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM point_redemption"));
    }
    @ParameterizedTest @CsvSource({"summary,true","summary,false","entries,true","entries,false","detail,true","detail,false"})
    void existingMemberReadsAndNewWritesKeepTheSameLockOrder(String kind,boolean oldFirst) throws Exception {
        var a=funded();String entry=get("/api/member/point-entries",a.token()).path("items").get(0).path("id").asText();
        Callable<JsonNode> old=()->switch(kind){case "summary"->memberPoints.summary(a.source());case "entries"->memberPoints.entries(a.source(),null,"ALL");default->memberPoints.detail(a.source(),entry);};
        Callable<JsonNode> write=()->exchanges.apply(a.source(),form("operationId",op(),"points","60","preferredMethod","CASH"));
        ordered(oldFirst?old:write,oldFirst?write:old);amount(balance(a),"100","0","60");
    }
    @ParameterizedTest @ValueSource(strings={"summary","list","request","redemption","apply","cancel","redeem","correct"})
    void queuedSourceExpiresBeforeObtainingBusinessLocks(String kind) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");var payment=redeemForm(a,request(a,r.path("id").asText()),"10");var correction=correctionForm(d,"10");
        long source=Set.of("redeem","correct").contains(kind)?ownerSource():a.source();String before=facts();var worker=Executors.newSingleThreadExecutor();
        try(var held=new Held(()->{db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",a.identity());return json.createObjectNode();})) {
            exec("UPDATE session SET expires_at=clock_timestamp()+interval '1 second' WHERE id="+source);
            var waiting=worker.submit(()->assertThrows(PointService.Rejected.class,()->{
                switch(kind){case "summary"->exchanges.summary(source,true,null);case "list"->exchanges.list(source,true,true,null,"ALL",null,null);case "request"->exchanges.detail(source,true,true,r.path("id").asText(),null);case "redemption"->exchanges.detail(source,true,false,d.path("id").asText(),null);case "apply"->exchanges.apply(source,form("operationId",op(),"points","10","preferredMethod","CASH"));case "cancel"->exchanges.cancel(source,true,r.path("id").asText(),form("operationId",op(),"expectedVersion","2"));case "redeem"->exchanges.redeem(source,Long.toString(a.patient()),payment);default->exchanges.correct(source,d.path("id").asText(),correction);}
            }));blocked(held.pid);expired(source);held.commit();assertEquals(401,waiting.get(10,TimeUnit.SECONDS).status());assertEquals(before,facts());
        }finally{worker.shutdownNow();}
    }
    @ParameterizedTest @CsvSource({"apply,true","apply,false","linked,true","linked,false","unlinked,true","unlinked,false"})
    void twoRecipientRewardAndExchangeUseOneAccountProtocol(String kind,boolean rewardFirst) throws Exception {
        var a=funded();var indirect=customer("13800009002","上一级","clinic-a");adjust(indirect,"100","ADD");var consumer=customer("13800009003","消费者","clinic-a");
        for(long[] pair:List.of(new long[]{a.patient(),indirect.patient()},new long[]{consumer.patient(),a.patient()}))assertEquals(200,call(HttpMethod.PUT,"/api/clinic/patients/"+pair[0]+"/referrer",owner,form("operationId",op(),"referrerId",pair[1],"historical",true)).getStatusCode().value());
        var request=kind.equals("apply")?null:apply(a,"60");var payment=redeemForm(a,kind.equals("linked")?request:null,"20");long source=ownerSource();
        var reward=form("operationId",op(),"consumerPatientId",consumer.patient(),"expectedDirectPatientId",a.patient(),"expectedIndirectPatientId",indirect.patient(),"directPoints","10","indirectPoints","5","note","");
        Callable<JsonNode> r=()->ledger.reward(new PointService.Context(source,1,1),reward);
        Callable<JsonNode> next=()->kind.equals("apply")?exchanges.apply(a.source(),form("operationId",op(),"points","60","preferredMethod","CASH")):exchanges.redeem(source,Long.toString(a.patient()),payment);
        ordered(rewardFirst?r:next,rewardFirst?next:r);assertEquals(kind.equals("apply")?"110":"90",balance(a).path("balance").asText());assertEquals("105",balance(indirect).path("balance").asText());
        assertEquals(kind.equals("linked")?"40":"60",balance(a).path("activeRequest").path("pending").asText());assertEquals(List.of("2"),queryStrings("SELECT count(*) FROM point_entry WHERE kind='REWARD'"));
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void mergeAndMemberWriteHaveNoReverseLockOrPartialBusinessMove(boolean writeFirst) throws Exception {
        var a=funded();var b=customer("13800009002","保留身份","clinic-a");var f=form("operationId",op(),"points","60","preferredMethod","CASH");
        Callable<JsonNode> write=()->exchanges.apply(a.source(),f);var worker=Executors.newSingleThreadExecutor();
        try {
            if(writeFirst)try(var held=new Held(write)){
                var merging=worker.submit(()->assertThrows(MergeException.class,()->merges.merge("13800009001","13800009002",1L)));
                blocked(held.pid);held.commit();assertTrue(merging.get(10,TimeUnit.SECONDS).getMessage().contains("业务资料"));
            }else{
                var atGuard=new CompletableFuture<Integer>();var release=new CountDownLatch(1);
                doAnswer(inv->{atGuard.complete(db.queryForObject("SELECT pg_backend_pid()",Integer.class));if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException("merge barrier timeout");return inv.callRealMethod();}).when(mergeGuard).hasBusinessData(anyLong());
                var mergeWorker=Executors.newSingleThreadExecutor();
                try{
                    var merging=mergeWorker.submit(()->assertThrows(MergeException.class,()->merges.merge("13800009001","13800009002",1L)));
                    int pid=atGuard.get(10,TimeUnit.SECONDS);var waiting=worker.submit(write);blocked(pid);release.countDown();assertTrue(merging.get(10,TimeUnit.SECONDS).getMessage().contains("业务资料"));assertEquals("60",waiting.get(10,TimeUnit.SECONDS).path("pending").asText());
                }finally{release.countDown();mergeWorker.shutdownNow();reset(mergeGuard);}
            }
            amount(balance(a),"100","0","60");assertTrue(balance(b).path("activeRequest").isNull());assertEquals(List.of("ACTIVE","ACTIVE"),queryStrings("SELECT status FROM identity WHERE id IN ("+a.identity()+","+b.identity()+") ORDER BY id"));
        }finally{worker.shutdownNow();reset(mergeGuard);}
    }
    static java.util.stream.Stream<Arguments> readLifecycleMatrix() {
        return java.util.stream.Stream.of("stop","disable","phone","unbind","proof","role").flatMap(change->java.util.stream.Stream.of("summary","list","request","redemption").flatMap(kind->java.util.stream.Stream.of(true,false).map(first->Arguments.of(change,kind,first))));
    }
    @ParameterizedTest @MethodSource("readLifecycleMatrix")
    void eachNewReadSerializesWithEachQualificationBoundary(String change,String kind,boolean readFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");long os=ownerSource();long credential=db.queryForObject("SELECT id FROM wechat_credential WHERE identity_id=?",Long.class,a.identity());
        Callable<JsonNode> lifecycle=()->{switch(change){
            case "stop"->members.manage(os,a.patient(),form("operationId",op(),"action","REVOKE","reason","本人要求"));
            case "disable"->tenants.disableTenant(1L,1L);
            case "phone"->identities.changePhoneOwn(a.identity(),"13800009999");
            case "unbind"->credentials.unbind(credential,"IN_PERSON_VERIFICATION","现场核对",1L);
            case "proof"->{db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",a.identity());proofs.invalidate(a.identity());}
            default->{db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",a.identity());db.update("UPDATE role SET version=version+1 WHERE identity_id=? AND role_type='MEMBER'",a.identity());}
        }return json.createObjectNode();};
        Callable<JsonNode> read=()->switch(kind){case "summary"->exchanges.summary(a.source(),true,null);case "list"->exchanges.list(a.source(),true,true,null,"ALL",null,null);case "request"->exchanges.detail(a.source(),true,true,r.path("id").asText(),null);default->exchanges.detail(a.source(),true,false,d.path("id").asText(),null);};
        String before=facts();var result=ordered(readFirst?read:lifecycle,readFirst?lifecycle:read);if(!readFirst)assertEquals(401,result.path("rejected").asInt());assertEquals(before,facts());assertEquals(401,assertThrows(PointService.Rejected.class,read::call).status());
    }
    static java.util.stream.Stream<Arguments> existingReadExchangeMatrix() {
        return java.util.stream.Stream.of("summary","entries","detail").flatMap(kind->java.util.stream.Stream.of("redeem","correct").flatMap(write->java.util.stream.Stream.of(true,false).map(first->Arguments.of(kind,write,first))));
    }
    @ParameterizedTest @MethodSource("existingReadExchangeMatrix")
    void allExistingMemberReadsSerializeWithPaymentsAndCorrections(String kind,String action,boolean readFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");String entry=get("/api/member/point-entries",a.token()).path("items").get(0).path("id").asText();var payment=redeemForm(a,request(a,r.path("id").asText()),"10");var correction=correctionForm(d,"10");long os=ownerSource();
        Callable<JsonNode> read=()->switch(kind){case "summary"->memberPoints.summary(a.source());case "entries"->memberPoints.entries(a.source(),null,"ALL");default->memberPoints.detail(a.source(),entry);};
        Callable<JsonNode> write=()->action.equals("redeem")?exchanges.redeem(os,Long.toString(a.patient()),payment):exchanges.correct(os,d.path("id").asText(),correction);
        ordered(readFirst?read:write,readFirst?write:read);amount(balance(a),action.equals("redeem")?"70":"90",action.equals("redeem")?"30":"10",action.equals("redeem")?"30":"50");
    }
    @ParameterizedTest @CsvSource({"summary,true","summary,false","list,true","list,false","request,true","request,false","redemption,true","redemption,false"})
    void eachNewViewReadsOneCommittedCorrection(String kind,boolean readFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");var correction=correctionForm(d,"10");long os=ownerSource();
        Callable<JsonNode> read=()->switch(kind){case "summary"->exchanges.summary(a.source(),true,null);case "list"->exchanges.list(a.source(),true,true,null,"ALL",null,null);case "request"->exchanges.detail(a.source(),true,true,r.path("id").asText(),null);default->exchanges.detail(a.source(),true,false,d.path("id").asText(),null);};
        Callable<JsonNode> write=()->exchanges.correct(os,d.path("id").asText(),correction);
        ordered(readFirst?read:write,readFirst?write:read);amount(balance(a),"90","10","50");
    }
    @ParameterizedTest @CsvSource({"MEMBER,60,true","MEMBER,60,false","OWNER,30,true","OWNER,30,false","OWNER,60,true","OWNER,60,false"})
    void bothCancellationRolesAndFullPaymentEndOnlyOnce(String who,String points,boolean cancelFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var payment=redeemForm(a,r,points);long os=ownerSource();
        boolean member=who.equals("MEMBER");var cancel=form("operationId",op(),"expectedVersion","1");if(!member)cancel.put("communicated",true);
        Callable<JsonNode> c=()->exchanges.cancel(member?a.source():os,member,r.path("id").asText(),cancel),p=()->exchanges.redeem(os,Long.toString(a.patient()),payment);
        assertEquals(409,ordered(cancelFirst?c:p,cancelFirst?p:c).path("rejected").asInt());
        assertEquals(cancelFirst?"100":points.equals("60")?"40":"70",balance(a).path("balance").asText());
        if(!cancelFirst && points.equals("30")){var latest=request(a,r.path("id").asText());post("/api/clinic/exchange-requests/"+r.path("id").asText()+"/cancel",owner,form("operationId",op(),"expectedVersion",latest.path("version").asText(),"communicated",true));}
        assertEquals("ENDED",request(a,r.path("id").asText()).path("state").asText());
    }
    @ParameterizedTest @CsvSource({"ADD,linked,true","ADD,linked,false","ADD,unlinked,true","ADD,unlinked,false","DEDUCT,linked,true","DEDUCT,linked,false","DEDUCT,unlinked,true","DEDUCT,unlinked,false"})
    void oldAdjustmentsAndBothPaymentFormsShareTheAccount(String direction,String kind,boolean oldFirst) throws Exception {
        var a=funded();var r=apply(a,"60");var f=redeemForm(a,kind.equals("linked")?r:null,"20");long os=ownerSource();
        Callable<JsonNode> old=()->ledger.adjust(new PointService.Context(os,1,1),a.patient(),form("operationId",op(),"direction",direction,"points","50","reason","核对"));
        Callable<JsonNode> next=()->exchanges.redeem(os,Long.toString(a.patient()),f);
        ordered(oldFirst?old:next,oldFirst?next:old);amount(balance(a),direction.equals("ADD")?"130":"30",kind.equals("linked")?"20":"0",kind.equals("linked")?"40":"60");
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void independentlyScopedClinicsKeepTheirOwnActiveRequest(boolean otherFirst) throws Exception {
        var a=funded();var b=customer("13800009001","张三","clinic-b");exec("INSERT INTO point_account(tenant_id,patient_id,balance) VALUES (2,"+b.patient()+",100)");
        Callable<JsonNode> first=()->exchanges.apply(a.source(),form("operationId",op(),"points","60","preferredMethod","CASH")),second=()->exchanges.apply(b.source(),form("operationId",op(),"points","40","preferredMethod","OFFSET"));
        ordered(otherFirst?second:first,otherFirst?first:second);amount(balance(a),"100","0","60");amount(balance(b),"100","0","40");assertEquals(List.of("2"),queryStrings("SELECT count(*) FROM point_exchange_request"));
    }
    @Test void simultaneousZeroAccountApplicationsNeverCreateResidualAccounts() throws Exception {
        var a=customer();var workers=Executors.newFixedThreadPool(2);
        try(var held=new Held(()->{db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",a.identity());return json.createObjectNode();})){
            Callable<Integer> write=()->assertThrows(PointService.Rejected.class,()->exchanges.apply(a.source(),form("operationId",op(),"points","1","preferredMethod","CASH"))).status();
            var first=workers.submit(write);var second=workers.submit(write);long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
            // PostgreSQL may queue waiter 2 behind waiter 1, rather than directly behind the holder.
            while(db.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND cardinality(pg_blocking_pids(pid))>0",Integer.class)<2){if(System.nanoTime()>until)fail("both zero-account requests must really wait");Thread.sleep(10);}
            held.commit();assertEquals(409,first.get(10,TimeUnit.SECONDS));assertEquals(409,second.get(10,TimeUnit.SECONDS));
            for(String table:List.of("point_account","point_exchange_request","point_operation","point_entry"))assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM "+table));
        }finally{workers.shutdownNow();}
    }
    @Test void endedApplicationListsPaginateForBothRolesWithoutChangingFacts() throws Exception {
        var a=funded();for(int n=0;n<55;n++)cancel(a,apply(a,"1"));var current=apply(a,"60");String before=facts();
        for(String token:List.of(a.token(),owner)){
            String prefix=token.equals(owner)?"/api/clinic":"/api/member";var first=get(prefix+"/exchange-requests?state=ENDED",token);assertEquals(50,first.path("items").size());assertTrue(first.path("hasMore").asBoolean());
            var second=get(prefix+"/exchange-requests?state=ENDED&beforeId="+first.path("nextBeforeId").asText(),token);assertEquals(5,second.path("items").size());assertFalse(second.path("hasMore").asBoolean());
            var ids=new HashSet<String>();for(var row:first.path("items"))assertTrue(ids.add(row.path("id").asText()));for(var row:second.path("items"))assertTrue(ids.add(row.path("id").asText()));assertEquals(55,ids.size());
            var open=get(prefix+"/exchange-requests?state=OPEN",token);assertEquals(1,open.path("items").size());assertEquals(current.path("id"),open.path("items").get(0).path("id"));
        }assertEquals(before,facts());
    }
    @Test void customerDtosUseExactFieldWhitelists() {
        var a=funded();var r=apply(a,"60");var d=redeem(a,r,"20");correct(d,"10");
        java.util.function.Function<JsonNode,Set<String>> keys=n->{var names=new HashSet<String>();n.fieldNames().forEachRemaining(names::add);return names;};
        assertEquals(Set.of("scope","balance","asOf","activeRequest"),keys.apply(balance(a)));assertEquals(Set.of("role","patientId"),keys.apply(balance(a).path("scope")));
        var request=request(a,r.path("id").asText());assertEquals(Set.of("id","points","preferredMethod","redeemed","pending","state","version","createdAt","endedAt","endKind","endedByRole","insufficient","history","redemptions"),keys.apply(request));
        var redemption=get("/api/member/redemptions/"+d.path("id").asText(),a.token());assertEquals(Set.of("id","requestId","originalPoints","actualPoints","method","version","recordedAt","history","request"),keys.apply(redemption));
        for(var node:List.of(request,redemption)){
            assertEquals(Set.of("items","hasMore","nextBeforeId"),keys.apply(node.path("history")));
            for(var h:node.path("history").path("items"))assertEquals(Set.of("id","action","pointsBefore","pointsAfter","delta","actorRole","recordedAt","entryId"),keys.apply(h));
        }
    }
    @Test void databaseConstraintsProtectAccountLinksOneOpenRequestAndOneEntryPerPaymentOperation() throws Exception {
        var a=funded();var b=customer("13800009002","李四","clinic-a");adjust(b,"20","ADD");var r=apply(a,"60");redeem(a,r,"20");String before=facts();
        long account=Long.parseLong(queryStrings("SELECT id FROM point_account WHERE patient_id="+a.patient()).get(0));
        assertThrows(java.sql.SQLException.class,()->exec("INSERT INTO point_exchange_request(tenant_id,patient_id,account_id,requested_points,preferred_method) VALUES (1,"+a.patient()+","+account+",1,'CASH')"));
        long bAccount=Long.parseLong(queryStrings("SELECT id FROM point_account WHERE patient_id="+b.patient()).get(0));
        assertThrows(java.sql.SQLException.class,()->exec("INSERT INTO point_redemption(tenant_id,patient_id,account_id,request_id,original_points,actual_points,actual_method,recorded_by) VALUES (1,"+b.patient()+","+bAccount+","+r.path("id").asText()+",1,1,'CASH',1)"));
        long payment=Long.parseLong(queryStrings("SELECT id FROM point_operation WHERE kind='REDEEM'").get(0));
        String entry="INSERT INTO point_entry(tenant_id,patient_id,account_id,operation_id,kind,delta,balance_before,balance_after) VALUES (1,"+a.patient()+","+account+",";
        assertThrows(java.sql.SQLException.class,()->exec(entry+payment+",'REDEEM',-1,80,79)"));
        long application=Long.parseLong(queryStrings("SELECT id FROM point_operation WHERE kind='REQUEST'").get(0));
        assertThrows(java.sql.SQLException.class,()->exec(entry+application+",'REDEEM',-1,80,79)"));
        assertEquals(List.of("16","16"),queryStrings("SELECT character_maximum_length FROM information_schema.columns WHERE table_schema='public' AND table_name IN ('point_operation','point_entry') AND column_name='kind' ORDER BY table_name"));
        assertEquals(before,facts());
    }
    @Test void upgradingPopulatedV6PreservesOriginalLedgerAndLegacyReplayBytes() throws Exception {
        assertEquals("jdbc:postgresql://localhost:55432/loopbase_test",JDBC_URL);
        var old=Flyway.configure().dataSource(JDBC_URL,DB_USER,DB_PASSWORD).target("6").cleanDisabled(false).load();old.clean();old.migrate();
        try {
            exec("INSERT INTO tenant(name,business_type,status) VALUES ('旧诊所','CLINIC','ACTIVE')");
            exec("INSERT INTO identity(phone,status) VALUES ('13800009000','ACTIVE'),('13800009001','ACTIVE')");
            exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE')");
            exec("INSERT INTO clinic_patient(tenant_id,identity_id,name,registered_phone,created_by,created_role) VALUES (1,2,'旧客户','13800009001',1,'OWNER')");
            exec("INSERT INTO point_account(tenant_id,patient_id,balance) VALUES (1,1,100)");
            var f=form("operationId","pre-v7","direction","ADD","points","100","reason","历史","historicalOutstanding",true);
            var payload=form("kind","ADD","patientId",1,"form",f);
            String result="{\"id\":1,\"kind\":\"ADD\",\"entries\":[{\"id\":1,\"patientId\":1,\"delta\":\"100\",\"balanceAfter\":\"100\"}]}";
            exec("INSERT INTO point_operation(tenant_id,actor_id,actor_role,operation_id,kind,payload,source_snapshot,result) VALUES (1,1,'OWNER','pre-v7','ADD','"+payload+"','{}','"+result+"')");
            exec("INSERT INTO point_entry(tenant_id,patient_id,account_id,operation_id,kind,delta,balance_before,balance_after) VALUES (1,1,1,1,'ADD',100,0,100)");
            var snapshot=queryStrings("SELECT to_jsonb(t)::text FROM point_operation t");var entries=queryStrings("SELECT to_jsonb(t)::text FROM point_entry t");
            assertEquals(migrationCount()-6,FLYWAY.migrate().migrationsExecuted);
            assertEquals(snapshot,queryStrings("SELECT (to_jsonb(t)-'exchange_patient_id'-'request_id'-'redemption_id')::text FROM point_operation t"));assertEquals(entries,queryStrings("SELECT to_jsonb(t)::text FROM point_entry t"));
            owner=sessions.issue(new SessionService.IssueSpec(1L,SessionKind.TENANT,false,1L,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,"old-owner")).token();
            var replay=post("/api/clinic/patients/1/point-adjustments",owner,f);assertTrue(replay.path("id").isTextual());assertEquals("1",replay.path("entries").get(0).path("id").asText());
            assertEquals(List.of("100"),queryStrings("SELECT balance FROM point_account"));assertEquals(snapshot,queryStrings("SELECT (to_jsonb(t)-'exchange_patient_id'-'request_id'-'redemption_id')::text FROM point_operation t"));
        } finally {FLYWAY.migrate();}
    }
}
