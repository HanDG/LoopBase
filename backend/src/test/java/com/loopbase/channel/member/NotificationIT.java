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
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import com.loopbase.kernel.notification.*;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.util.concurrent.*;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase",
 "loopbase.member.fake-enabled=true","loopbase.member.application-id=wp53-local","loopbase.member.scenes.clinic-a=1","loopbase.member.scenes.clinic-b=2",
 "loopbase.notifications.mode=fake","loopbase.notifications.scheduled=false"})
class NotificationIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired LocalMemberPhoneAuthorization provider;
    @Autowired SessionService sessions;
    @Autowired ObjectMapper json;
    @Autowired NoticeService notices;
    @SpyBean OutboundSender sender;
    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager manager;
    @Autowired com.loopbase.kernel.ledger.PointService ledger;
    @Autowired org.springframework.context.ApplicationContext beans;
    String owner;
    record Customer(String token,long patient,long identity,long source) { }
    @BeforeEach void clinic() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('甲诊所','CLINIC','ACTIVE'),('乙诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800009000','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE')");
        owner=sessions.issue(new SessionService.IssueSpec(1L,SessionKind.TENANT,false,1L,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,"wp53-owner")).token();
    }
    ObjectNode form(Object... fields) {var f=json.createObjectNode();for(int n=0;n<fields.length;n+=2)f.set(fields[n].toString(),json.valueToTree(fields[n+1]));return f;}
    String op(){return UUID.randomUUID().toString();}
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body) {
        var h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);
        return rest.exchange(path,method,new HttpEntity<>(body,h),JsonNode.class);
    }
    JsonNode get(String path,String token){var r=call(HttpMethod.GET,path,token,null);assertEquals(200,r.getStatusCode().value(),String.valueOf(r.getBody()));return r.getBody();}
    JsonNode post(String path,String token,Object body){var r=call(HttpMethod.POST,path,token,body);assertEquals(200,r.getStatusCode().value(),String.valueOf(r.getBody()));return r.getBody();}
    Customer customer(String phone,String name,String scene) {
        String n=op();provider.register(new LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p",name,phone,"wp53-local"));
        var a=post("/api/member/authorize",null,form("operationId",n,"scene",scene,"loginCode",n+"-l","phoneAuthorizationCode",n+"-p"));
        var b=post("/api/member/enter-clinic",a.path("token").asText(),form("operationId",op(),"scene",scene,"name",name));
        String token=b.path("token").asText();var s=sessions.validate(token).orElseThrow();
        return new Customer(token,get("/api/member/exchange-summary",token).path("scope").path("patientId").asLong(),s.identityId(),s.sessionId());
    }
    Customer customer(){return customer("13800009001","张三","clinic-a");}
    JsonNode adjust(Customer a,String amount,String direction){return post("/api/clinic/patients/"+a.patient()+"/point-adjustments",owner,form("operationId",op(),"direction",direction,"points",amount,"reason","内部李四13911112222消费888元"));}
    @Test void savedAdjustmentCreatesExactlyOnePrivateNoticeAndReplaysWithoutDuplicates() {
        var a=customer();String path="/api/clinic/patients/"+a.patient()+"/point-adjustments";
        var f=form("operationId",op(),"direction","ADD","points","100","reason","内部李四13911112222消费888元");
        post(path,owner,f);post(path,owner,f);
        var list=get("/api/member/notices",a.token());assertEquals(1,list.path("items").size());
        String body=list.toString();assertFalse(body.contains("13911112222"));assertFalse(body.contains("李四"));assertFalse(body.contains("888"));
        assertEquals("100",list.path("items").get(0).path("content").path("balance").asText());
    }
    @Test void customerCannotReadAnotherCustomersNoticeOrOwnerManagement() {
        var a=customer();adjust(a,"100","ADD");var b=customer("13800009002","王五","clinic-a");
        var item=get("/api/member/notices",a.token()).path("items").get(0);
        assertEquals(404,call(HttpMethod.GET,"/api/member/notices/"+item.path("id").asText(),b.token(),null).getStatusCode().value());
        assertEquals(403,call(HttpMethod.GET,"/api/clinic/notices",a.token(),null).getStatusCode().value());
    }
    JsonNode notice(Customer a){return get("/api/member/notices",a.token()).path("items").get(0);}
    JsonNode ownerDetail(String id){return get("/api/clinic/notices/"+id,owner);}
    JsonNode apply(Customer a,String points){return post("/api/member/exchange-requests",a.token(),form("operationId",op(),"points",points,"preferredMethod","WECHAT"));}
    JsonNode redeem(Customer a,JsonNode request,String amount){return post("/api/clinic/patients/"+a.patient()+"/redemptions",owner,form("operationId",op(),"points",amount,"method","CASH","confirmedActual",true,"requestId",request==null?null:request.path("id").asText(),"expectedRequestVersion",request==null?null:request.path("version").asText(),"expectedActiveRequestId",request==null?null:request.path("id").asText(),"unlinkedConfirmed",request==null));}
    JsonNode cancel(Customer a,JsonNode request,boolean member){return post("/api/"+(member?"member":"clinic")+"/exchange-requests/"+request.path("id").asText()+"/cancel",member?a.token():owner,
            member?form("operationId",op(),"expectedVersion",request.path("version").asText()):form("operationId",op(),"expectedVersion",request.path("version").asText(),"communicated",true));}
    JsonNode correct(JsonNode record,String amount){return post("/api/clinic/redemptions/"+record.path("id").asText()+"/corrections",owner,form("operationId",op(),"actualPoints",amount,"expectedVersion",record.path("version").asText(),"expectedRequestVersion",record.path("request").isNull()?null:record.path("request").path("version").asText(),"reason","内部核对张三13911112222消费888元"));}
    String snapshot(){return db.queryForList("SELECT to_jsonb(t)::text FROM point_operation t ORDER BY id").toString()+db.queryForList("SELECT to_jsonb(t)::text FROM point_entry t ORDER BY id")+db.queryForList("SELECT to_jsonb(t)::text FROM point_exchange_request t ORDER BY id");}
    @Test void dualRewardsFreezeTwoPrivateMessagesWithDifferentLabelsAndNoSource() throws Exception {
        var a=customer();var b=customer("13800009002","李四","clinic-a");var c=customer("13800009003","王五","clinic-a");
        exec("UPDATE clinic_patient SET referrer_id="+a.patient()+" WHERE id="+b.patient());exec("UPDATE clinic_patient SET referrer_id="+b.patient()+" WHERE id="+c.patient());
        var f=form("operationId",op(),"consumerPatientId",Long.toString(c.patient()),"expectedDirectPatientId",Long.toString(b.patient()),"expectedIndirectPatientId",Long.toString(a.patient()),"directPoints","100","indirectPoints","50","note","不应出现的王五消费888元");
        post("/api/clinic/rewards",owner,f);post("/api/clinic/rewards",owner,f);
        assertEquals("推荐带来的额外奖励",notice(a).path("content").path("title").asText());assertEquals("推荐奖励",notice(b).path("content").path("title").asText());
        assertEquals(2,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));assertEquals(0,get("/api/member/notices",c.token()).path("items").size());
        String body=notice(a).toString()+notice(b);assertFalse(body.contains("王五"));assertFalse(body.contains("888"));
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void cancelOnlyRemainderNotifiesCustomerOnce(boolean member) {
        var a=customer();adjust(a,"100","ADD");var r=apply(a,"60");var d=redeem(a,r,"30");
        cancel(a,d.path("request"),member);var n=notice(a).path("content");assertEquals("70",n.path("balance").asText());assertEquals("30",n.path("redeemed").asText());assertEquals("0",n.path("pending").asText());
        assertEquals(4,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));
    }
    @Test void partialFullUnlinkedAndCorrectionsEachProduceOneMergedNotice() {
        var a=customer();adjust(a,"100","ADD");var r=apply(a,"60");var d=redeem(a,r,"50");var c=correct(d,"30");
        var n=notice(a).path("content");assertEquals("20",n.path("delta").asText());assertEquals("70",n.path("balance").asText());assertEquals("30",n.path("pending").asText());
        assertEquals(4,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));
        redeem(a,c.path("request"),"30");assertEquals("ENDED",notice(a).path("content").path("requestState").asText());
        redeem(a,null,"10");assertFalse(notice(a).path("content").has("requestId"));assertEquals("30",notice(a).path("content").path("balance").asText());
    }
    @Test void delayedHistoryIsFrozenAndReadDoesNotChangeBusinessOrCreateTasks() {
        var a=customer();adjust(a,"100","ADD");var original=notice(a);String before=original.toString();adjust(a,"20","DEDUCT");
        assertEquals(original.path("content"),get("/api/member/notices/"+original.path("id").asText(),a.token()).path("content"));String facts=snapshot();
        for(int i=0;i<3;i++){get("/api/member/notices",a.token());ownerDetail(original.path("id").asText());}
        assertEquals(facts,snapshot());assertEquals("100",original.path("content").path("balance").asText());assertFalse(before.contains("内部"));
    }
    @ParameterizedTest @ValueSource(strings={"ACCEPTED","REJECTED","UNKNOWN","THROW"}) void providerRunsOnlyAfterCommitAndDoesNotChangeLedger(String outcome) {
        var a=customer();adjust(a,"100","ADD");String facts=snapshot();long id=notice(a).path("id").asLong();
        doAnswer(inv->{assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            assertEquals(1,db.queryForObject("SELECT count(*) FROM point_entry",Integer.class));
            if(outcome.equals("THROW"))throw new IllegalStateException("provider secret 13911112222");
            return new OutboundSender.Result(OutboundSender.Outcome.valueOf(outcome),"provider secret 13911112222");}).when(sender).send(any());
        notices.dispatch(id);notices.tick();assertEquals(facts,snapshot());verify(sender,times(1)).send(any());
        String expected=outcome.equals("ACCEPTED")?"ACCEPTED":outcome.equals("REJECTED")?"FAILED":"UNKNOWN";
        var detail=ownerDetail(Long.toString(id));assertEquals(expected,detail.path("state").asText());assertFalse(detail.toString().contains("provider secret"));
    }
    @Test void notificationInsertFailureRollsBackBusinessAndAllEvents() throws Exception {
        var a=customer();String path="/api/clinic/patients/"+a.patient()+"/point-adjustments";
        exec("CREATE FUNCTION reject_notice() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'notification unavailable'; END $$");
        exec("CREATE TRIGGER fail_notice BEFORE INSERT ON business_notice FOR EACH ROW EXECUTE FUNCTION reject_notice()");
        try {assertEquals(500,call(HttpMethod.POST,path,owner,form("operationId",op(),"direction","ADD","points","100","reason","核对")).getStatusCode().value());
            assertEquals(0,db.queryForObject("SELECT count(*) FROM point_operation",Integer.class));assertEquals(0,db.queryForObject("SELECT count(*) FROM point_account",Integer.class));verify(sender,never()).send(any());
        } finally {exec("DROP TRIGGER fail_notice ON business_notice");exec("DROP FUNCTION reject_notice()");}
    }
    @Test void unknownNeedsExplicitVerificationAndManualRetryKeepsOriginalNotice() {
        var a=customer();adjust(a,"100","ADD");var id=notice(a).path("id").asText();
        doReturn(new OutboundSender.Result(OutboundSender.Outcome.UNKNOWN,"TIMEOUT")).when(sender).send(any());notices.dispatch(Long.parseLong(id));
        var d=ownerDetail(id);String path="/api/clinic/notices/"+id+"/retry";
        assertEquals(400,call(HttpMethod.POST,path,owner,form("operationId",op(),"expectedVersion",d.path("version").asText())).getStatusCode().value());
        var f=form("operationId",op(),"expectedVersion",d.path("version").asText(),"confirmedNotReceived",true,"note","电话核实未收到");
        post(path,owner,f);post(path,owner,f);doReturn(new OutboundSender.Result(OutboundSender.Outcome.ACCEPTED,"OK")).when(sender).send(any());notices.tick();
        assertEquals(1,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));assertEquals(2,db.queryForObject("SELECT count(*) FROM notice_attempt",Integer.class));assertEquals(1,db.queryForObject("SELECT count(*) FROM notice_action",Integer.class));
        assertEquals("ACCEPTED",ownerDetail(id).path("state").asText());assertEquals("100",notice(a).path("content").path("balance").asText());
    }
    @Test void contactEndsFollowupWithoutRewritingFailureOrBusinessAndIsIdempotent() {
        var a=customer();adjust(a,"100","ADD");String facts=snapshot(),id=notice(a).path("id").asText();
        doReturn(new OutboundSender.Result(OutboundSender.Outcome.REJECTED,"FAIL")).when(sender).send(any());notices.tick();var d=ownerDetail(id);
        var f=form("operationId",op(),"expectedVersion",d.path("version").asText(),"confirmedContact",true,"note","已微信联系，内部说明");String path="/api/clinic/notices/"+id+"/contact";
        post(path,owner,f);post(path,owner,f);var after=ownerDetail(id);assertEquals("FAILED",after.path("state").asText());assertFalse(after.path("needsContact").asBoolean());assertEquals(1,after.path("actions").size());
        assertFalse(get("/api/member/notices/"+id,a.token()).toString().contains("内部说明"));assertEquals(facts,snapshot());
        assertEquals(409,call(HttpMethod.POST,path,owner,f.deepCopy().put("note","不同内容")).getStatusCode().value());
    }
    @Test void twoWorkersInvokeSenderOnceAndCannotResendSendingTask() throws Exception {
        var a=customer();adjust(a,"100","ADD");long id=notice(a).path("id").asLong();var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        doAnswer(inv->{entered.countDown();assertTrue(release.await(10,TimeUnit.SECONDS));return new OutboundSender.Result(OutboundSender.Outcome.ACCEPTED,"OK");}).when(sender).send(any());
        var pool=Executors.newFixedThreadPool(2);try {var one=pool.submit(()->notices.dispatch(id));assertTrue(entered.await(10,TimeUnit.SECONDS));var two=pool.submit(()->notices.dispatch(id));two.get(5,TimeUnit.SECONDS);
            var d=ownerDetail(Long.toString(id));assertEquals("SENDING",d.path("state").asText());assertEquals(409,call(HttpMethod.POST,"/api/clinic/notices/"+id+"/retry",owner,form("operationId",op(),"expectedVersion",d.path("version").asText())).getStatusCode().value());release.countDown();one.get(5,TimeUnit.SECONDS);verify(sender,times(1)).send(any());
        }finally{release.countDown();pool.shutdownNow();}
    }
    @Test void interruptedAttemptDoesNotAutoResendAndLateResultCannotOverwriteNewAttempt() throws Exception {
        var a=customer();adjust(a,"100","ADD");long id=notice(a).path("id").asLong();var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        doAnswer(inv->{entered.countDown();assertTrue(release.await(10,TimeUnit.SECONDS));return new OutboundSender.Result(OutboundSender.Outcome.ACCEPTED,"OLD");}).when(sender).send(any());
        var pool=Executors.newSingleThreadExecutor();try{var old=pool.submit(()->notices.dispatch(id));assertTrue(entered.await(10,TimeUnit.SECONDS));
            exec("UPDATE notice_attempt SET started_at=clock_timestamp()-interval '2 minutes'");notices.tick();assertEquals("UNKNOWN",ownerDetail(Long.toString(id)).path("state").asText());verify(sender,times(1)).send(any());
            var d=ownerDetail(Long.toString(id));post("/api/clinic/notices/"+id+"/retry",owner,form("operationId",op(),"expectedVersion",d.path("version").asText(),"confirmedNotReceived",true,"note","电话确认未收到"));
            doReturn(new OutboundSender.Result(OutboundSender.Outcome.REJECTED,"NEW")).when(sender).send(any());notices.dispatch(id);release.countDown();old.get(5,TimeUnit.SECONDS);
            assertEquals("FAILED",ownerDetail(Long.toString(id)).path("state").asText());assertEquals(2,ownerDetail(Long.toString(id)).path("attempts").size());
        }finally{release.countDown();pool.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(strings={"identity","tenant","proof","credential","link","phone"}) void lostQualificationBlocksPendingRatherThanChangingRecipient(String target) throws Exception {
        var a=customer();adjust(a,"100","ADD");long id=notice(a).path("id").asLong();
        switch(target){case "identity"->exec("UPDATE identity SET status='MERGED' WHERE id="+a.identity());case "tenant"->exec("UPDATE tenant SET status='DISABLED' WHERE id=1");
            case "proof"->exec("UPDATE member_authorization SET status='INVALID',version=version+1");case "credential"->exec("UPDATE wechat_credential SET status='UNBOUND' WHERE identity_id="+a.identity());
            case "link"->exec("DELETE FROM member_patient_link WHERE identity_id="+a.identity());case "phone"->exec("UPDATE identity SET phone='13800009999' WHERE id="+a.identity());}
        notices.dispatch(id);assertEquals("BLOCKED",db.queryForObject("SELECT state FROM business_notice WHERE id=?",String.class,id));verify(sender,never()).send(any());
    }
    @Test void ownerApplicationUsesCurrentOwnerAtDispatchWithoutCreatorSession() throws Exception {
        var a=customer();adjust(a,"100","ADD");apply(a,"60");long id=db.queryForObject("SELECT id FROM business_notice WHERE audience='OWNER'",Long.class);
        exec("INSERT INTO identity(phone,status) VALUES ('13800009009','ACTIVE')");long next=db.queryForObject("SELECT max(id) FROM identity",Long.class);
        exec("UPDATE role SET status='DISABLED' WHERE role_type='OWNER'");exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+next+",1,'OWNER','ACTIVE')");
        exec("UPDATE session SET revoked=true");notices.dispatch(id);assertEquals(next,db.queryForObject("SELECT recipient_identity_id FROM notice_attempt WHERE notice_id=?",Long.class,id));verify(sender,times(1)).send(any());
    }
    @Test void strictFieldsPrivateCachingAndDentistEvenWithPointPermission() throws Exception {
        var a=customer();adjust(a,"100","ADD");String id=notice(a).path("id").asText();
        assertTrue(call(HttpMethod.GET,"/api/member/notices",a.token(),null).getHeaders().getCacheControl().contains("no-store"));
        assertEquals(400,call(HttpMethod.GET,"/api/member/notices?patientId="+a.patient(),a.token(),null).getStatusCode().value());
        assertEquals(400,call(HttpMethod.POST,"/api/clinic/notices/"+id+"/retry",owner,form("operationId",op(),"expectedVersion","1","recipient","evil")).getStatusCode().value());
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+a.identity()+",1,'FRONTDESK','ACTIVE')");exec("INSERT INTO clinic_point_setting(tenant_id,allow_dentist_view_points) VALUES (1,true)");
        String d=sessions.issue(new SessionService.IssueSpec(a.identity(),SessionKind.TENANT,false,1L,RoleType.FRONTDESK,0L,0L,SessionChannel.MINIAPP,"张三")).token();
        assertEquals(403,call(HttpMethod.GET,"/api/clinic/notices",d,null).getStatusCode().value());
        assertEquals(403,call(HttpMethod.POST,"/api/clinic/notices/"+id+"/contact",d,form("operationId",op(),"expectedVersion","1","confirmedContact",true)).getStatusCode().value());
    }
    @Test void paginationAndLargeIdsAreStringsBeforeAnyPageConsumesThem() throws Exception {
        exec("ALTER SEQUENCE business_notice_id_seq RESTART WITH 9007199254740992");var a=customer();
        for(int i=0;i<52;i++)adjust(a,"1","ADD");var first=get("/api/member/notices",a.token());assertEquals(50,first.path("items").size());assertTrue(first.path("nextCursor").isTextual());
        var tail=get("/api/member/notices?cursor="+first.path("nextCursor").asText(),a.token());assertEquals(2,tail.path("items").size());assertEquals("9007199254740992",tail.path("items").get(1).path("id").asText());
        assertTrue(get("/api/clinic/notice-context",owner).path("actorId").isTextual());
        exec("INSERT INTO tenant(id,name,business_type,status) VALUES (9007199254740992,'大诊所甲','CLINIC','ACTIVE'),(9007199254740993,'大诊所乙','CLINIC','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,9007199254740992,'OWNER','ACTIVE'),(1,9007199254740993,'OWNER','ACTIVE')");
        String platform=sessions.issue(new SessionService.IssueSpec(1L,SessionKind.PLATFORM,false,null,null,0L,0L,SessionChannel.MINIAPP,"wp53-owner")).token();
        var roles=get("/api/me/tenants",platform);assertEquals("9007199254740993",roles.get(2).path("tenantId").asText());assertTrue(roles.get(2).path("tenantId").isTextual());
        var issued=post("/api/session/select-tenant",platform,form("tenantId","9007199254740993"));assertEquals("9007199254740993",issued.path("tenantId").asText());assertTrue(issued.path("tenantId").isTextual());
        var fixture=json.createObjectNode();fixture.set("roles",roles);fixture.set("scope",get("/api/clinic/notice-context",issued.path("token").asText()));
        fixture.set("issued",form("tenantId",issued.path("tenantId").asText(),"kind",issued.path("kind").asText()));
        java.nio.file.Files.writeString(java.nio.file.Path.of("../notes/wp5-3-evidence/id-http.json"),fixture.toPrettyString());
    }
    @Test void finalSourceExpiryRollsBackNoticeAndBusinessTogether() throws Exception {
        var a=customer();
        exec("CREATE FUNCTION expire_notice_source() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN UPDATE session SET expires_at=clock_timestamp()-interval '1 second'; RETURN NEW; END $$");
        exec("CREATE TRIGGER expire_source AFTER INSERT ON business_notice FOR EACH ROW EXECUTE FUNCTION expire_notice_source()");
        try{assertEquals(401,call(HttpMethod.POST,"/api/clinic/patients/"+a.patient()+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","100","reason","核对")).getStatusCode().value());
            for(String table:List.of("business_notice","point_operation","point_entry","point_account"))assertEquals(0,db.queryForObject("SELECT count(*) FROM "+table,Integer.class));verify(sender,never()).send(any());
        }finally{exec("DROP TRIGGER expire_source ON business_notice");exec("DROP FUNCTION expire_notice_source()");}
    }
    @Test void secondRecipientNoticeFailureCannotLeaveFirstRewardCommitted() throws Exception {
        var a=customer();var b=customer("13800009002","李四","clinic-a");var c=customer("13800009003","王五","clinic-a");
        exec("UPDATE clinic_patient SET referrer_id="+a.patient()+" WHERE id="+b.patient());exec("UPDATE clinic_patient SET referrer_id="+b.patient()+" WHERE id="+c.patient());
        exec("CREATE FUNCTION reject_second_notice() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.patient_id="+a.patient()+" THEN RAISE EXCEPTION 'second recipient unavailable'; END IF; RETURN NEW; END $$");
        exec("CREATE TRIGGER reject_second BEFORE INSERT ON business_notice FOR EACH ROW EXECUTE FUNCTION reject_second_notice()");
        try{assertEquals(500,call(HttpMethod.POST,"/api/clinic/rewards",owner,form("operationId",op(),"consumerPatientId",Long.toString(c.patient()),"expectedDirectPatientId",Long.toString(b.patient()),"expectedIndirectPatientId",Long.toString(a.patient()),"directPoints","100","indirectPoints","50")).getStatusCode().value());
            for(String table:List.of("business_notice","point_operation","point_entry","point_account"))assertEquals(0,db.queryForObject("SELECT count(*) FROM "+table,Integer.class));
        }finally{exec("DROP TRIGGER reject_second ON business_notice");exec("DROP FUNCTION reject_second_notice()");}
    }
    @Test void finalContactSourceExpiryRollsBackActionAndFollowup() throws Exception {
        var a=customer();adjust(a,"100","ADD");String id=notice(a).path("id").asText();doReturn(new OutboundSender.Result(OutboundSender.Outcome.REJECTED,"FAIL")).when(sender).send(any());notices.tick();var d=ownerDetail(id);
        exec("CREATE FUNCTION expire_action_source() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN UPDATE session SET expires_at=clock_timestamp()-interval '1 second'; RETURN NEW; END $$");
        exec("CREATE TRIGGER expire_action AFTER INSERT ON notice_action FOR EACH ROW EXECUTE FUNCTION expire_action_source()");
        try{assertEquals(401,call(HttpMethod.POST,"/api/clinic/notices/"+id+"/contact",owner,form("operationId",op(),"expectedVersion",d.path("version").asText(),"confirmedContact",true)).getStatusCode().value());
            assertTrue(ownerDetail(id).path("needsContact").asBoolean());assertEquals(0,db.queryForObject("SELECT count(*) FROM notice_action",Integer.class));
        }finally{exec("DROP TRIGGER expire_action ON notice_action");exec("DROP FUNCTION expire_action_source()");}
    }
    @Test void upgradingV7PreservesHistoricalOperationAndDoesNotBackfillNotifications() throws Exception {
        var before=db.queryForList("SELECT to_jsonb(t)::text FROM tenant t ORDER BY id");
        org.flywaydb.core.Flyway old=org.flywaydb.core.Flyway.configure().dataSource(JDBC_URL,DB_USER,DB_PASSWORD).target("7").cleanDisabled(false).load();old.clean();old.migrate();
        try{exec("INSERT INTO tenant(name,business_type,status) VALUES ('旧诊所','CLINIC','ACTIVE')");exec("INSERT INTO identity(phone,status) VALUES ('13800009000','ACTIVE')");
            exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE')");
            exec("INSERT INTO point_operation(tenant_id,actor_id,actor_role,operation_id,kind,payload,source_snapshot,result) VALUES (1,1,'OWNER','pre-v8','SETTING','{}','{}','{}')");
            var historical=db.queryForList("SELECT to_jsonb(t)::text FROM point_operation t");assertEquals(migrationCount()-7,FLYWAY.migrate().migrationsExecuted);assertEquals(historical,db.queryForList("SELECT to_jsonb(t)::text FROM point_operation t"));assertEquals(0,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));
        }finally{FLYWAY.migrate();}
    }
    @Test void concurrentContactVersionConflictAndOriginalOperationReplay() throws Exception {
        var a=customer();adjust(a,"100","ADD");String id=notice(a).path("id").asText();doReturn(new OutboundSender.Result(OutboundSender.Outcome.REJECTED,"FAIL")).when(sender).send(any());notices.tick();var d=ownerDetail(id);
        var f=form("operationId",op(),"expectedVersion",d.path("version").asText(),"confirmedContact",true);String path="/api/clinic/notices/"+id+"/contact";
        var pool=Executors.newFixedThreadPool(2);try{var start=new CountDownLatch(1);Callable<Integer> task=()->{assertTrue(start.await(5,TimeUnit.SECONDS));return call(HttpMethod.POST,path,owner,f).getStatusCode().value();};var one=pool.submit(task);var two=pool.submit(task);start.countDown();assertEquals(200,one.get(10,TimeUnit.SECONDS));assertEquals(200,two.get(10,TimeUnit.SECONDS));assertEquals(1,db.queryForObject("SELECT count(*) FROM notice_action",Integer.class));
            assertEquals(409,call(HttpMethod.POST,path,owner,form("operationId",op(),"expectedVersion",d.path("version").asText(),"confirmedContact",true)).getStatusCode().value());
        }finally{pool.shutdownNow();}
    }
    @Test void pendingEventIsInvisibleBeforeCommitAndRollbackLeavesNoQueue() throws Exception {
        var a=customer();var actor=sessions.validate(owner).orElseThrow();var pool=Executors.newSingleThreadExecutor();
        try{new TransactionTemplate(manager).executeWithoutResult(s->{
            ledger.adjust(new com.loopbase.kernel.ledger.PointService.Context(actor.sessionId(),actor.identityId(),actor.tenantId()),a.patient(),form("operationId",op(),"direction","ADD","points","100","reason","事务提交探针"));
            try{pool.submit(notices::tick).get(5,TimeUnit.SECONDS);}catch(Exception e){throw new RuntimeException(e);}
            verify(sender,never()).send(any());assertEquals(1,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));s.setRollbackOnly();
        });assertEquals(0,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));assertEquals(0,db.queryForObject("SELECT count(*) FROM point_entry",Integer.class));
        }finally{pool.shutdownNow();}
    }
    @Test void crashAfterClaimButBeforeInvocationIsUnknownAndNeverAutomaticallyResent() throws Exception {
        var a=customer();adjust(a,"100","ADD");long id=notice(a).path("id").asLong();
        Object target=org.springframework.test.util.AopTestUtils.getUltimateTargetObject(notices);
        new TransactionTemplate(manager).executeWithoutResult(s->org.springframework.test.util.ReflectionTestUtils.invokeMethod(target,"claim",id));
        assertEquals("SENDING",ownerDetail(Long.toString(id)).path("state").asText());verify(sender,never()).send(any());
        exec("UPDATE notice_attempt SET started_at=clock_timestamp()-interval '2 minutes'");notices.tick();notices.tick();
        assertEquals("UNKNOWN",ownerDetail(Long.toString(id)).path("state").asText());verify(sender,never()).send(any());
    }
    @Test void acceptedProviderResultCommitFailureLeavesBusinessAndClaimForUnknownRecovery() throws Exception {
        var a=customer();adjust(a,"100","ADD");long id=notice(a).path("id").asLong();String facts=snapshot();
        exec("CREATE FUNCTION reject_notice_result() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.state='ACCEPTED' THEN RAISE EXCEPTION 'result commit unavailable'; END IF; RETURN NEW; END $$");
        exec("CREATE TRIGGER reject_result BEFORE UPDATE ON notice_attempt FOR EACH ROW EXECUTE FUNCTION reject_notice_result()");
        try{assertThrows(org.springframework.dao.DataAccessException.class,()->notices.dispatch(id));assertEquals("SENDING",ownerDetail(Long.toString(id)).path("state").asText());assertEquals(facts,snapshot());
        }finally{exec("DROP TRIGGER reject_result ON notice_attempt");exec("DROP FUNCTION reject_notice_result()");}
        exec("UPDATE notice_attempt SET started_at=clock_timestamp()-interval '2 minutes'");notices.tick();verify(sender,times(1)).send(any());assertEquals("UNKNOWN",ownerDetail(Long.toString(id)).path("state").asText());
    }
    @Test void configuredDisabledChannelBlocksEvenAnOtherwiseValidLocalRecipient() {
        var a=customer();adjust(a,"100","ADD");long id=notice(a).path("id").asLong();
        var disabled=new NoticeService(db,json,sessions,beans.getBean(com.loopbase.kernel.identity.mapper.SessionMapper.class),beans.getBean(com.loopbase.kernel.identity.mapper.IdentityMapper.class),
            beans.getBean(com.loopbase.kernel.identity.service.MemberProofService.class),beans.getBean(com.loopbase.kernel.identity.service.PlatformAdminGrantService.class),beans.getBean(com.loopbase.kernel.identity.service.MemberSettings.class),sender,beans.getBean(ReminderService.class),manager,"disabled",false);
        disabled.dispatch(id);assertEquals("BLOCKED",ownerDetail(Long.toString(id)).path("state").asText());assertEquals(0,ownerDetail(Long.toString(id)).path("attempts").size());verify(sender,never()).send(any());
    }
    void awaitBlocked(int holder) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
        while(System.nanoTime()<deadline){
            if(db.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND ?=ANY(pg_blocking_pids(pid))",Long.class,holder)>0)return;
            Thread.sleep(10);
        }
        fail("expected a real database lock wait behind holder "+holder);
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void actualOwnerTransferAndDispatchBothOrdersHaveOneCorrectRecipient(boolean transferFirst) throws Exception {
        var a=customer();adjust(a,"100","ADD");apply(a,"60");long id=db.queryForObject("SELECT id FROM business_notice WHERE audience='OWNER'",Long.class);
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800009009','ACTIVE')");long next=db.queryForObject("SELECT id FROM identity WHERE phone='13800009009'",Long.class);
        exec("INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES ("+next+",'MINIAPP','next-owner','ACTIVE')");
        var roles=beans.getBean(com.loopbase.kernel.identity.service.RoleService.class);var pool=Executors.newSingleThreadExecutor();
        try{
            if(transferFirst){
                var pending=new java.util.concurrent.atomic.AtomicReference<Future<?>>();
                new TransactionTemplate(manager).executeWithoutResult(s->{
                    roles.transferOwner(1L,"13800009009",1L);int pid=db.queryForObject("SELECT pg_backend_pid()",Integer.class);
                    pending.set(pool.submit(()->notices.dispatch(id)));try{awaitBlocked(pid);}catch(Exception e){throw new RuntimeException(e);}
                });pending.get().get(10,TimeUnit.SECONDS);
            }else{
                var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
                doAnswer(inv->{assertEquals(1L,((OutboundSender.Message)inv.getArgument(0)).identityId());entered.countDown();assertTrue(release.await(10,TimeUnit.SECONDS));return new OutboundSender.Result(OutboundSender.Outcome.ACCEPTED,"OK");}).when(sender).send(any());
                Future<?> pending=pool.submit(()->notices.dispatch(id));
                try{assertTrue(entered.await(10,TimeUnit.SECONDS));roles.transferOwner(1L,"13800009009",1L);}finally{release.countDown();}
                pending.get(10,TimeUnit.SECONDS);
            }
            assertEquals(transferFirst?next:1L,db.queryForObject("SELECT recipient_identity_id FROM notice_attempt WHERE notice_id=?",Long.class,id));
            assertEquals("ACCEPTED",db.queryForObject("SELECT state FROM business_notice WHERE id=?",String.class,id));verify(sender,times(1)).send(any());
        }finally{pool.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(strings={"identity","phone","credential","proof","link","tenant"}) void qualificationChangeAfterCandidateReadBlocksClaim(String target) throws Exception {
        var a=customer();adjust(a,"100","ADD");long id=notice(a).path("id").asLong();var pool=Executors.newSingleThreadExecutor();
        var pending=new java.util.concurrent.atomic.AtomicReference<Future<?>>();
        try{
            new TransactionTemplate(manager).executeWithoutResult(s->{
                db.queryForList("SELECT id FROM identity WHERE id=? FOR UPDATE",a.identity());
                switch(target){case "identity"->db.update("UPDATE identity SET status='MERGED' WHERE id=?",a.identity());case "phone"->db.update("UPDATE identity SET phone='13800009998' WHERE id=?",a.identity());
                    case "credential"->db.update("UPDATE wechat_credential SET status='UNBOUND' WHERE identity_id=?",a.identity());case "proof"->db.update("UPDATE member_authorization SET status='INVALID',version=version+1 WHERE identity_id=?",a.identity());case "link"->db.update("DELETE FROM member_patient_link WHERE identity_id=?",a.identity());case "tenant"->db.update("UPDATE tenant SET status='DISABLED' WHERE id=1");}
                int pid=db.queryForObject("SELECT pg_backend_pid()",Integer.class);pending.set(pool.submit(()->notices.dispatch(id)));
                try{awaitBlocked(pid);}catch(Exception e){throw new RuntimeException(e);}
            });pending.get().get(10,TimeUnit.SECONDS);
            assertEquals("BLOCKED",db.queryForObject("SELECT state FROM business_notice WHERE id=?",String.class,id));verify(sender,never()).send(any());
        }finally{pool.shutdownNow();}
    }
    @Test void revokedMemberBlocksPendingUntilRestoredAndExplicitlyRetried() {
        var a=customer();adjust(a,"100","ADD");String id=notice(a).path("id").asText();
        String access="/api/clinic/patients/"+a.patient()+"/member-access";
        post(access,owner,form("operationId",op(),"action","REVOKE","reason","停止本人访问"));
        assertEquals(401,call(HttpMethod.GET,"/api/member/notices",a.token(),null).getStatusCode().value());
        assertEquals(0,db.queryForObject("SELECT count(*) FROM role WHERE identity_id=? AND tenant_id=1 AND role_type='MEMBER' AND status='ACTIVE'",Integer.class,a.identity()));
        notices.dispatch(Long.parseLong(id));var blocked=ownerDetail(id);
        assertEquals("BLOCKED",blocked.path("state").asText());assertTrue(blocked.path("needsContact").asBoolean());assertEquals(0,blocked.path("attempts").size());verify(sender,never()).send(any());
        post(access,owner,form("operationId",op(),"action","RESTORE","reason","恢复本人访问"));
        notices.tick();assertEquals("BLOCKED",ownerDetail(id).path("state").asText());verify(sender,never()).send(any());
        post("/api/clinic/notices/"+id+"/retry",owner,form("operationId",op(),"expectedVersion",blocked.path("version").asText(),"note","已恢复本人访问"));
        notices.tick();var sent=ownerDetail(id);assertEquals("ACCEPTED",sent.path("state").asText());assertEquals(1,sent.path("attempts").size());assertEquals(blocked.path("content"),sent.path("content"));verify(sender,times(1)).send(any());
        assertEquals(401,call(HttpMethod.GET,"/api/member/notices",a.token(),null).getStatusCode().value());
    }
    @ParameterizedTest @ValueSource(booleans={true,false}) void actualMemberRevocationAndDispatchBothOrders(boolean revokeFirst) throws Exception {
        var a=customer();adjust(a,"100","ADD");long id=notice(a).path("id").asLong();var actor=sessions.validate(owner).orElseThrow();
        var access=beans.getBean(com.loopbase.kernel.memory.MemberEntryService.class);var pool=Executors.newSingleThreadExecutor();
        var form=form("operationId",op(),"action","REVOKE","reason","撤权与领取交错");
        try{
            if(revokeFirst){
                var pending=new java.util.concurrent.atomic.AtomicReference<Future<?>>();
                new TransactionTemplate(manager).executeWithoutResult(s->{
                    access.manage(actor.sessionId(),a.patient(),form);int pid=db.queryForObject("SELECT pg_backend_pid()",Integer.class);
                    pending.set(pool.submit(()->notices.dispatch(id)));try{awaitBlocked(pid);}catch(Exception e){throw new RuntimeException(e);}
                });pending.get().get(10,TimeUnit.SECONDS);
                assertEquals("BLOCKED",ownerDetail(Long.toString(id)).path("state").asText());assertEquals(0,ownerDetail(Long.toString(id)).path("attempts").size());verify(sender,never()).send(any());
            }else{
                var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
                doAnswer(inv->{assertEquals(a.identity(),((OutboundSender.Message)inv.getArgument(0)).identityId());entered.countDown();assertTrue(release.await(10,TimeUnit.SECONDS));return new OutboundSender.Result(OutboundSender.Outcome.ACCEPTED,"OK");}).when(sender).send(any());
                Future<?> pending=pool.submit(()->notices.dispatch(id));
                try{assertTrue(entered.await(10,TimeUnit.SECONDS));access.manage(actor.sessionId(),a.patient(),form);assertEquals(401,call(HttpMethod.GET,"/api/member/notices",a.token(),null).getStatusCode().value());}
                finally{release.countDown();}pending.get(10,TimeUnit.SECONDS);
                assertEquals("ACCEPTED",ownerDetail(Long.toString(id)).path("state").asText());assertEquals(1,ownerDetail(Long.toString(id)).path("attempts").size());verify(sender,times(1)).send(any());
            }
        }finally{pool.shutdownNow();}
        assertEquals("100",db.queryForObject("SELECT balance::text FROM point_account WHERE patient_id=?",String.class,a.patient()));
    }
    @Test void concurrentLedgerWritesAndDispatchCompleteWithoutReverseLockOrLostEvent() throws Exception {
        var a=customer();var b=customer("13800009002","李四","clinic-a");var actor=sessions.validate(owner).orElseThrow();var start=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(3);
        try{
            var futures=new ArrayList<Future<?>>();
            for(var patient:List.of(a,b))futures.add(pool.submit(()->{assertTrue(start.await(5,TimeUnit.SECONDS));for(int i=0;i<5;i++)ledger.adjust(new com.loopbase.kernel.ledger.PointService.Context(actor.sessionId(),actor.identityId(),actor.tenantId()),patient.patient(),form("operationId",op(),"direction","ADD","points","1","reason","并发保存"));return null;}));
            futures.add(pool.submit(()->{assertTrue(start.await(5,TimeUnit.SECONDS));for(int i=0;i<20;i++){notices.tick();Thread.sleep(10);}return null;}));start.countDown();for(var future:futures)future.get(20,TimeUnit.SECONDS);notices.tick();
            assertEquals(List.of("5","5"),queryStrings("SELECT balance FROM point_account ORDER BY patient_id"));assertEquals(10,db.queryForObject("SELECT count(*) FROM business_notice WHERE state='ACCEPTED'",Integer.class));assertEquals(10,db.queryForObject("SELECT count(*) FROM notice_attempt",Integer.class));verify(sender,times(10)).send(any());
        }finally{pool.shutdownNow();}
    }
}
