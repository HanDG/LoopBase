package com.loopbase.channel.member;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.loopbase.channel.wechat.LocalMemberPhoneAuthorization;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.util.*;
import java.time.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import com.loopbase.kernel.notification.*;
import org.springframework.boot.test.mock.mockito.SpyBean;
import static org.mockito.Mockito.*;
import java.util.concurrent.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.sql.DriverManager;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase",
 "loopbase.member.fake-enabled=true","loopbase.member.application-id=wp62-local","loopbase.member.scenes.clinic-a=1","loopbase.member.scenes.clinic-b=2","loopbase.notifications.mode=fake"})
class IndependentVisitPlanIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired LocalMemberPhoneAuthorization provider;
    @Autowired SessionService sessions;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired ReminderService reminders;
    @Autowired NoticeService notices;
    @SpyBean ReminderClock clock;
    @SpyBean OutboundSender sender;
    String owner,dentist;
    record Customer(String token,String patient,long identity,long source) { }
    @BeforeEach void clinic() throws Exception {reset(clock,sender);exec("INSERT INTO tenant(name,business_type,status) VALUES ('甲诊所','CLINIC','ACTIVE'),('乙诊所','CLINIC','ACTIVE')");exec("INSERT INTO identity(phone,status) VALUES ('13800006200','ACTIVE'),('13800006209','ACTIVE')");exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE')");owner=sessions.issue(new SessionService.IssueSpec(1L,SessionKind.TENANT,false,1L,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,"wp62-owner")).token();dentist=sessions.issue(new SessionService.IssueSpec(2L,SessionKind.TENANT,false,1L,RoleType.FRONTDESK,0L,0L,SessionChannel.MINIAPP,"wp62-dentist")).token();}
    ObjectNode form(Object... values){var f=json.createObjectNode();for(int i=0;i<values.length;i+=2)f.set(values[i].toString(),json.valueToTree(values[i+1]));return f;}
    String op(){return UUID.randomUUID().toString();}
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body){var h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);return rest.exchange(path,method,new HttpEntity<>(body,h),JsonNode.class);}
    JsonNode get(String path,String token){var r=call(HttpMethod.GET,path,token,null);assertEquals(200,r.getStatusCode().value(),String.valueOf(r.getBody()));return r.getBody();}
    JsonNode post(String path,String token,Object body){var r=call(HttpMethod.POST,path,token,body);assertEquals(200,r.getStatusCode().value(),String.valueOf(r.getBody()));return r.getBody();}
    Customer customer(String phone,String scene){String n=op();provider.register(new LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p",n,phone,"wp62-local"));var a=post("/api/member/authorize",null,form("operationId",n,"scene",scene,"loginCode",n+"-l","phoneAuthorizationCode",n+"-p"));var b=post("/api/member/enter-clinic",a.path("token").asText(),form("operationId",op(),"scene",scene,"name","本人客户"));String token=b.path("token").asText();var s=sessions.validate(token).orElseThrow();return new Customer(token,get("/api/member/appointment-context",token).path("patientId").asText(),s.identityId(),s.sessionId());}
    Customer customer(){return customer("13800006201","clinic-a");}
    ObjectNode schedule(String title){var f=form("operationId",op(),"title",title);var s=f.putArray("steps");for(int n:new int[]{0,7,14})s.addObject().put("title","第"+s.size()+"次来诊").put("days",Integer.toString(n)).put("durationMinutes","45");return f;}
    JsonNode plan(Customer a){return post("/api/clinic/patients/"+a.patient()+"/plans",dentist,schedule("个人安排"));}
    ObjectNode edit(JsonNode p){var f=form("operationId",op(),"expectedVersion",p.path("version").asText(),"title",p.path("title").asText(),"firstExpectedDate",p.path("firstExpectedDate"),"note","核对后调整");var s=f.putArray("steps");for(var row:p.path("steps"))s.addObject().put("id",row.path("id").asText()).put("title",row.path("title").asText()).put("days",row.path("days").asText()).put("durationMinutes",row.path("durationMinutes").asText());return f;}
    JsonNode finish(JsonNode p,String day){return post("/api/clinic/plans/"+p.path("id").asText()+"/complete-current",dentist,form("operationId",op(),"expectedVersion",p.path("version").asText(),"stepId",p.path("currentStepId").asText(),"actualCompletedDate",day,"confirmed",true));}
    void opening(){var f=form("operationId",op(),"expectedVersion",get("/api/clinic/opening",owner).path("version"),"durationMinutes","30");var w=f.putArray("weekly");for(int i=0;i<7;i++)w.addArray().addObject().put("start","00:00").put("end","23:59");f.putArray("closedDates");post("/api/clinic/opening",owner,f);}
    String day(int days){return LocalDate.parse(get("/api/clinic/appointment-context",owner).path("today").asText()).plusDays(days).toString();}
    ObjectNode booking(JsonNode p){var f=form("operationId",op(),"date",day(2),"time","10:00","expectedOpeningVersion",get("/api/clinic/opening",owner).path("version").asText());if(p!=null)f.put("planId",p.path("id").asText()).put("stepId",p.path("currentStepId").asText()).put("expectedPlanVersion",p.path("version").asText());return f;}
    JsonNode book(Customer a,JsonNode p){return post("/api/member/appointments",a.token(),booking(p));}
    void cancel(Customer a,JsonNode appointment){post("/api/member/appointments/"+appointment.path("id").asText()+"/cancel",a.token(),form("operationId",op(),"expectedVersion",appointment.path("version").asText(),"confirmed",true));}
    long count(String table){return db.queryForObject("SELECT count(*) FROM "+table,Long.class);}
    Instant due(){return db.queryForObject("SELECT due_at FROM appointment_reminder ORDER BY id DESC LIMIT 1",OffsetDateTime.class).toInstant();}
    long emit(){doReturn(due()).when(clock).now();reminders.tick();return db.queryForObject("SELECT id FROM business_notice WHERE reminder_id IS NOT NULL ORDER BY id DESC LIMIT 1",Long.class);}
    void awaitBlocked(int holder) throws Exception {for(int i=0;i<200;i++){if(db.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid))",Long.class,holder)>0)return;Thread.sleep(20);}fail("expected a real PostgreSQL lock wait");}
    int hold(java.sql.Connection c,String table,String target) throws Exception {c.setAutoCommit(false);int pid;try(var q=c.createStatement();var r=q.executeQuery("SELECT pg_backend_pid()")){r.next();pid=r.getInt(1);}try(var q=c.prepareStatement("SELECT id FROM "+table+" WHERE id=? FOR UPDATE")){q.setLong(1,Long.parseLong(target));q.executeQuery().close();}return pid;}

    void awaitTwoWaiters() throws Exception {
        for(int i=0;i<200;i++) {
            if(db.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE datname='loopbase_test' AND wait_event_type='Lock'",Long.class)>=2)return;
            Thread.sleep(20);
        }
        fail("Both HTTP/worker transactions must be observed waiting in PostgreSQL");
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void independentCompleteAndBookBothOrders(boolean completionFirst) throws Exception {
        var a=customer();opening();var p=plan(a);var b=booking(p);
        var complete=form("operationId",op(),"expectedVersion",p.path("version").asText(),"stepId",p.path("currentStepId").asText(),"actualCompletedDate","2026-10-10","confirmed",true);
        var pool=Executors.newFixedThreadPool(2);
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)) {
            int pid=hold(held,"visit_plan",p.path("id").asText());
            Callable<ResponseEntity<JsonNode>> finish=()->call(HttpMethod.POST,"/api/clinic/plans/"+p.path("id").asText()+"/complete-current",dentist,complete);
            Callable<ResponseEntity<JsonNode>> book=()->call(HttpMethod.POST,"/api/member/appointments",a.token(),b);
            var first=pool.submit(completionFirst?finish:book);awaitBlocked(pid);
            var second=pool.submit(completionFirst?book:finish);awaitTwoWaiters();held.commit();
            assertEquals(200,first.get(15,TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(completionFirst?409:200,second.get(15,TimeUnit.SECONDS).getStatusCode().value());
            var current=get("/api/member/plans/"+p.path("id").asText(),a.token());
            assertEquals("2",current.path("version").asText());
            assertEquals("2026-10-10",current.path("steps").get(0).path("actualCompletedDate").asText());
            assertEquals(completionFirst?0:1,count("clinic_appointment"));
            if(!completionFirst) {
                assertEquals(p.path("currentStepId").asText(),db.queryForObject("SELECT step_id::text FROM clinic_appointment",String.class));
                assertEquals("BOOKED",db.queryForObject("SELECT status FROM clinic_appointment",String.class));
                assertEquals(409,call(HttpMethod.POST,"/api/member/appointments",a.token(),booking(current)).getStatusCode().value());
            }
        }finally{pool.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void independentEditAndCompleteBothOrders(boolean editFirst) throws Exception {
        var a=customer();var p=plan(a);var update=edit(p);((ObjectNode)update.withArray("steps").get(1)).put("days","11");
        var complete=form("operationId",op(),"expectedVersion",p.path("version").asText(),"stepId",p.path("currentStepId").asText(),"actualCompletedDate","2026-10-10","confirmed",true);
        var pool=Executors.newFixedThreadPool(2);
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)){
            int pid=hold(held,"visit_plan",p.path("id").asText());
            Callable<ResponseEntity<JsonNode>> edit=()->call(HttpMethod.POST,"/api/clinic/plans/"+p.path("id").asText(),owner,update);
            Callable<ResponseEntity<JsonNode>> finish=()->call(HttpMethod.POST,"/api/clinic/plans/"+p.path("id").asText()+"/complete-current",dentist,complete);
            var first=pool.submit(editFirst?edit:finish);awaitBlocked(pid);
            var second=pool.submit(editFirst?finish:edit);awaitTwoWaiters();held.commit();
            assertEquals(200,first.get(15,TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(409,second.get(15,TimeUnit.SECONDS).getStatusCode().value());
            var current=get("/api/member/plans/"+p.path("id").asText(),a.token());
            assertEquals("2",current.path("version").asText());assertEquals(editFirst?"11":"7",current.path("steps").get(1).path("days").asText());
            assertEquals(editFirst,current.path("steps").get(0).path("actualCompletedDate").isNull());
            assertEquals(2,count("visit_plan_operation"));assertEquals(0,count("clinic_appointment"));
        }finally{pool.shutdownNow();}
    }
    @ParameterizedTest @org.junit.jupiter.params.provider.CsvSource({"CANCEL,true","CANCEL,false","ARRIVE,true","ARRIVE,false","RESCHEDULE,true","RESCHEDULE,false"})
    void independentQueuedReminderChangeAndClaimBothOrders(String action,boolean claimFirst) throws Exception {
        var a=customer();opening();var visit=book(a,plan(a));long notice=emit();
        var change=form("operationId",op(),"expectedVersion","1");
        if(action.equals("RESCHEDULE"))change.put("date",day(4)).put("time","11:00").put("expectedOpeningVersion",get("/api/clinic/opening",owner).path("version").asText()).put("confirmedConsent",true);
        else {change.put("confirmed",true);if(action.equals("ARRIVE"))change.put("actualDate",day(0));}
        var enteredProvider=new CountDownLatch(1);var releaseProvider=new CountDownLatch(1);
        doAnswer(i->{enteredProvider.countDown();assertTrue(releaseProvider.await(15,TimeUnit.SECONDS));return new OutboundSender.Result(OutboundSender.Outcome.UNKNOWN,"INDEPENDENT_LATE");}).when(sender).send(any());
        var pool=Executors.newFixedThreadPool(2);
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)){
            int pid=hold(held,"clinic_appointment",visit.path("id").asText());
            Callable<Integer> claim=()->{notices.dispatch(notice);return 200;};
            Callable<Integer> mutate=()->call(HttpMethod.POST,"/api/clinic/appointments/"+visit.path("id").asText()+"/"+action.toLowerCase(),dentist,change).getStatusCode().value();
            var first=pool.submit(claimFirst?claim:mutate);awaitBlocked(pid);
            var second=pool.submit(claimFirst?mutate:claim);awaitTwoWaiters();held.commit();
            if(claimFirst){assertTrue(enteredProvider.await(10,TimeUnit.SECONDS));assertEquals(200,second.get(10,TimeUnit.SECONDS));releaseProvider.countDown();assertEquals(200,first.get(10,TimeUnit.SECONDS));}
            else {assertEquals(200,first.get(10,TimeUnit.SECONDS));assertEquals(200,second.get(10,TimeUnit.SECONDS));}
            verify(sender,times(claimFirst?1:0)).send(any());assertEquals(claimFirst?1:0,count("notice_attempt"));
            assertFalse(db.queryForObject("SELECT needs_contact FROM business_notice WHERE id=?",Boolean.class,notice));
            assertEquals(claimFirst?"UNKNOWN":"SUPERSEDED",db.queryForObject("SELECT state FROM business_notice WHERE id=?",String.class,notice));
            assertEquals("SUPERSEDED",db.queryForObject("SELECT state FROM appointment_reminder ORDER BY id LIMIT 1",String.class));
            assertEquals(action.equals("RESCHEDULE")?2:1,count("appointment_reminder"));
            if(action.equals("RESCHEDULE"))assertEquals("WAITING",db.queryForObject("SELECT state FROM appointment_reminder ORDER BY id DESC LIMIT 1",String.class));
            assertTrue(get("/api/member/plans/"+visit.path("planId").asText(),a.token()).path("steps").get(0).path("actualCompletedDate").isNull());
        }finally{releaseProvider.countDown();pool.shutdownNow();}
    }
    @Test void independentTwoDueWorkersEmitOneEvent() throws Exception {
        var a=customer();opening();var visit=book(a,null);doReturn(due()).when(clock).now();var pool=Executors.newFixedThreadPool(2);
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)){
            int pid=hold(held,"clinic_appointment",visit.path("id").asText());var first=pool.submit(()->reminders.tick());awaitBlocked(pid);
            var second=pool.submit(()->reminders.tick());awaitTwoWaiters();held.commit();first.get(15,TimeUnit.SECONDS);second.get(15,TimeUnit.SECONDS);
            assertEquals(1,db.queryForObject("SELECT count(*) FROM business_notice WHERE reminder_id IS NOT NULL",Integer.class));
            assertEquals("EMITTED",db.queryForObject("SELECT state FROM appointment_reminder",String.class));assertEquals(0,count("notice_attempt"));
        }finally{pool.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(strings={"complete","book"})
    void independentSameOperationConcurrentReplay(String action) throws Exception {
        var a=customer();opening();var p=plan(a);
        var payload=action.equals("book")?booking(p):form("operationId",op(),"expectedVersion","1","stepId",p.path("currentStepId").asText(),"actualCompletedDate","2026-10-10","confirmed",true);
        String path=action.equals("book")?"/api/member/appointments":"/api/clinic/plans/"+p.path("id").asText()+"/complete-current",token=action.equals("book")?a.token():dentist;
        var pool=Executors.newFixedThreadPool(2);
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)){
            int pid=hold(held,"visit_plan",p.path("id").asText());var first=pool.submit(()->call(HttpMethod.POST,path,token,payload));awaitBlocked(pid);
            var second=pool.submit(()->call(HttpMethod.POST,path,token,payload));awaitTwoWaiters();held.commit();
            var x=first.get(15,TimeUnit.SECONDS);var y=second.get(15,TimeUnit.SECONDS);
            assertEquals(200,x.getStatusCode().value());assertEquals(200,y.getStatusCode().value());assertEquals(x.getBody(),y.getBody());
            assertEquals(action.equals("book")?1:2,count("visit_plan_operation"));assertEquals(action.equals("book")?1:0,count("clinic_appointment"));
            assertEquals(action.equals("book")?1:0,count("appointment_reminder"));
        }finally{pool.shutdownNow();}
    }
    @Test void independentTemplatePaginationAndHistory() {
        for(int i=0;i<52;i++)post("/api/clinic/visit-templates",owner,schedule("Template "+i));
        var page=get("/api/clinic/visit-templates",dentist);assertEquals(50,page.path("items").size());
        var next=get("/api/clinic/visit-templates?cursor="+page.path("nextCursor").asText(),dentist);assertEquals(2,next.path("items").size());
        var unique=new HashSet<String>();for(var t:page.path("items"))assertTrue(unique.add(t.path("id").asText()));for(var t:next.path("items"))assertTrue(unique.add(t.path("id").asText()));
        assertEquals(400,call(HttpMethod.GET,"/api/clinic/visit-templates?cursor="+page.path("nextCursor").asText(),owner,null).getStatusCode().value());
        var target=page.path("items").get(0);
        for(int i=0;i<51;i++)target=post("/api/clinic/visit-templates/"+target.path("id").asText(),owner,schedule("Revision "+i).put("expectedVersion",target.path("version").asText()));
        var detail=get("/api/clinic/visit-templates/"+target.path("id").asText(),dentist);assertEquals(50,detail.path("history").size());
        assertEquals(2,get("/api/clinic/visit-templates/"+target.path("id").asText()+"?beforeId="+detail.path("nextHistoryId").asText(),dentist).path("history").size());
        assertEquals(0,count("business_notice"));
    }

    @ParameterizedTest @org.junit.jupiter.params.provider.CsvSource({"cancel,true","cancel,false","arrive,true","arrive,false","no-show,true","no-show,false"})
    void independentTerminalAndRebookBothOrders(String action,boolean terminalFirst) throws Exception {
        var a=customer();opening();var plan=plan(a);var visit=book(a,plan);
        if(action.equals("no-show"))db.update("UPDATE clinic_appointment SET starts_at=clock_timestamp()-interval '1 hour' WHERE id=?",Long.parseLong(visit.path("id").asText()));
        var next=booking(plan);var terminal=form("operationId",op(),"expectedVersion","1","confirmed",true);
        if(action.equals("arrive"))terminal.put("actualDate",day(0));
        var pool=Executors.newFixedThreadPool(2);
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)){
            int pid=hold(held,"visit_plan",plan.path("id").asText());
            Callable<ResponseEntity<JsonNode>> end=()->call(HttpMethod.POST,"/api/clinic/appointments/"+visit.path("id").asText()+"/"+action,dentist,terminal);
            Callable<ResponseEntity<JsonNode>> book=()->call(HttpMethod.POST,"/api/member/appointments",a.token(),next);
            var first=pool.submit(terminalFirst?end:book);awaitBlocked(pid);var second=pool.submit(terminalFirst?book:end);awaitTwoWaiters();held.commit();
            assertEquals(terminalFirst?200:409,first.get(15,TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(200,second.get(15,TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(terminalFirst?2:1,count("clinic_appointment"));
            assertEquals(terminalFirst?1:0,db.queryForObject("SELECT count(*) FROM clinic_appointment WHERE status='BOOKED'",Integer.class));
            var current=get("/api/member/plans/"+plan.path("id").asText(),a.token());assertEquals("1",current.path("version").asText());assertEquals(plan.path("currentStepId"),current.path("currentStepId"));
        }finally{pool.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void independentOpeningAndPlanBookingBothOrders(boolean closingFirst) throws Exception {
        var a=customer();opening();var plan=plan(a);var next=booking(plan);var current=get("/api/clinic/opening",owner);
        var close=form("operationId",op(),"expectedVersion",current.path("version").asText(),"durationMinutes",current.path("durationMinutes").asText(),"weekly",current.path("weekly"),"closedDates",current.path("closedDates"));close.withArray("closedDates").add(day(2));
        var pool=Executors.newFixedThreadPool(2);
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)){
            int pid=holdOpening(held);
            Callable<ResponseEntity<JsonNode>> end=()->call(HttpMethod.POST,"/api/clinic/opening",owner,close);
            Callable<ResponseEntity<JsonNode>> book=()->call(HttpMethod.POST,"/api/member/appointments",a.token(),next);
            var first=pool.submit(closingFirst?end:book);awaitBlocked(pid);var second=pool.submit(closingFirst?book:end);awaitTwoWaiters();held.commit();
            assertEquals(200,first.get(15,TimeUnit.SECONDS).getStatusCode().value());assertEquals(closingFirst?409:200,second.get(15,TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(closingFirst?0:1,count("clinic_appointment"));assertEquals(closingFirst?0:1,count("appointment_reminder"));assertEquals("2",get("/api/clinic/opening",owner).path("version").asText());
            assertEquals("1",get("/api/member/plans/"+plan.path("id").asText(),a.token()).path("version").asText());
        }finally{pool.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void independentRealMemberRevocationAndClaimBothOrders(boolean revokeFirst) throws Exception {
        var a=customer();opening();book(a,null);long notice=emit();
        var revoke=form("operationId",op(),"action","REVOKE","reason","Independent current qualification check");
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        doAnswer(i->{entered.countDown();assertTrue(release.await(15,TimeUnit.SECONDS));return new OutboundSender.Result(OutboundSender.Outcome.UNKNOWN,"INDEPENDENT_LATE");}).when(sender).send(any());
        var pool=Executors.newFixedThreadPool(2);
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)){
            int pid=hold(held,"tenant","1");
            Callable<Integer> rev=()->call(HttpMethod.POST,"/api/clinic/patients/"+a.patient()+"/member-access",owner,revoke).getStatusCode().value();
            Callable<Integer> send=()->{notices.dispatch(notice);return 200;};
            var first=pool.submit(revokeFirst?rev:send);awaitBlocked(pid);var second=pool.submit(revokeFirst?send:rev);awaitTwoWaiters();held.commit();
            if(revokeFirst){assertEquals(200,first.get(15,TimeUnit.SECONDS));assertEquals(200,second.get(15,TimeUnit.SECONDS));}
            else {assertTrue(entered.await(10,TimeUnit.SECONDS));assertEquals(200,second.get(10,TimeUnit.SECONDS));release.countDown();assertEquals(200,first.get(10,TimeUnit.SECONDS));}
            verify(sender,times(revokeFirst?0:1)).send(any());assertEquals(revokeFirst?0:1,count("notice_attempt"));assertEquals(revokeFirst?"BLOCKED":"UNKNOWN",db.queryForObject("SELECT state FROM business_notice WHERE id=?",String.class,notice));
            assertEquals(401,call(HttpMethod.GET,"/api/member/plans",a.token(),null).getStatusCode().value());assertEquals(1,count("clinic_appointment"));
        }finally{release.countDown();pool.shutdownNow();}
    }

    int holdOpening(java.sql.Connection c) throws Exception {
        c.setAutoCommit(false);int pid;
        try(var q=c.createStatement();var result=q.executeQuery("SELECT pg_backend_pid()")){result.next();pid=result.getInt(1);}
        try(var q=c.createStatement();var result=q.executeQuery("SELECT tenant_id FROM clinic_opening WHERE tenant_id=1 FOR UPDATE")){assertTrue(result.next());}
        return pid;
    }
    @Test void independentMemberAuthenticationCanWaitBeforeBusinessGrant() throws Exception {
        var a=customer();opening();var p=plan(a);var payload=booking(p);var worker=Executors.newSingleThreadExecutor();
        try(var held=DriverManager.getConnection(JDBC_URL,DB_USER,DB_PASSWORD)){
            int pid=hold(held,"tenant","1");var call=worker.submit(()->call(HttpMethod.POST,"/api/member/appointments",a.token(),payload));awaitBlocked(pid);
            var locks=db.queryForList("SELECT a.query,l.locktype,l.objid,l.granted FROM pg_stat_activity a JOIN pg_locks l ON l.pid=a.pid WHERE a.datname='loopbase_test' AND (l.locktype='advisory' OR a.wait_event_type='Lock')");
            System.out.println("INDEPENDENT_AUTH_PAUSE_LOCKS="+locks);
            assertEquals(0,db.queryForObject("SELECT count(*) FROM pg_locks l JOIN pg_database d ON d.oid=l.database WHERE d.datname='loopbase_test' AND l.locktype='advisory' AND l.objid=920501 AND l.granted",Integer.class));
            held.commit();assertEquals(200,call.get(15,TimeUnit.SECONDS).getStatusCode().value());
        }finally{worker.shutdownNow();}
    }
}
