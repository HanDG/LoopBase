package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.evidence.SyntheticOrganizer;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import com.loopbase.kernel.briefing.*;
import com.loopbase.kernel.memory.BriefingService;
import com.loopbase.kernel.memory.PatientService;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.PlatformTransactionManager;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes={LoopBaseApplication.class,AiGenerationIT.Fixture.class},webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase","loopbase.ai.mode=real","loopbase.ai.provider=fixture","loopbase.ai.base-url=https://example.invalid/v1","loopbase.ai.model=test-only","loopbase.ai.api-key=synthetic-noncredential","loopbase.ai.budget.currency=CNY","loopbase.ai.budget.daily-limit=10","loopbase.ai.test.max-calls=20","loopbase.ai.test.cost-limit=3","loopbase.ai.pricing.max-input-tokens=1000000","loopbase.ai.pricing.input-per-million=2","loopbase.ai.pricing.output-per-million=8","loopbase.ai.test.run-id=isolated-test"})
class AiGenerationIT extends AbstractPostgresIT {
    @TestConfiguration public static class Fixture { @Bean @Primary SyntheticOrganizer syntheticOrganizer(){return new SyntheticOrganizer();} }
    @Autowired TestRestTemplate rest;@Autowired SessionService sessions;@Autowired ObjectMapper json;@Autowired SyntheticOrganizer provider;@Autowired JdbcTemplate db;
    @Autowired BriefingService briefing;@Autowired PatientService patients;@Autowired PlatformTransactionManager transactions;
    @Autowired SummarySource source;@Autowired AiSettings settings;
    String owner,dentist,id;
    @BeforeEach void clinic() throws Exception{
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('人工虚构诊所','CLINIC','ACTIVE'),('另一诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800004200','ACTIVE'),('13800004209','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE')");
        owner=token(1,RoleType.OWNER);dentist=token(2,RoleType.FRONTDESK);provider.calls.set(0);provider.failure=null;provider.entered=null;provider.release=null;
        id=ok(HttpMethod.POST,"patients",owner,form("operationId",op(),"name","人工虚构客户","phone","13800004201","note","先了解价格，回去考虑")).path("id").asText();
    }
    String token(long actor,RoleType role){return sessions.issue(new SessionService.IssueSpec(actor,SessionKind.TENANT,false,1L,role,0L,0L,SessionChannel.MINIAPP,"ai-gen-"+UUID.randomUUID())).token();}
    String op(){return UUID.randomUUID().toString();}
    ObjectNode form(Object... v){var n=json.createObjectNode();for(int i=0;i<v.length;i+=2)n.set(v[i].toString(),json.valueToTree(v[i+1]));return n;}
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object f){var h=new HttpHeaders();h.setBearerAuth(token);return rest.exchange("/api/clinic/"+path,method,new HttpEntity<>(f,h),JsonNode.class);}
    JsonNode ok(HttpMethod method,String path,String token,Object f){var r=call(method,path,token,f);assertEquals(200,r.getStatusCode().value(),String.valueOf(r.getBody()));return r.getBody();}
    JsonNode get(String path,String token){return ok(HttpMethod.GET,path,token,null);}
    ObjectNode request(String path,String token){return form("operationId",op(),"expectedSourceHash",get(path,token).path("sourceHash").asText());}
    void edit(String note){ok(HttpMethod.PUT,"patients/"+id+"/contact",owner,form("operationId",op(),"expectedContactVersion",get("patients/"+id,owner).path("contactVersion").asText(),"note",note));}
    @Test void generatedTextIsDerivedAndOriginalOperationReplaysWithoutAnotherCall() throws Exception{
        String path="patients/"+id+"/summary";var body=request(path,owner);var result=ok(HttpMethod.POST,path,owner,body);
        assertEquals("READY",result.path("state").asText());assertTrue(result.path("simulated").asBoolean());assertTrue(result.path("result").path("summary").asText().contains("先了解价格，回去考虑"));
        assertEquals(1,provider.calls.get());assertEquals("READY",ok(HttpMethod.POST,path,owner,body).path("state").asText());assertEquals(1,provider.calls.get());
        assertEquals("READY",get("briefing/interpretation-operations/"+body.path("operationId").asText(),owner).path("state").asText());
        assertEquals(404,call(HttpMethod.GET,"briefing/interpretation-operations/"+body.path("operationId").asText(),dentist,null).getStatusCode().value());
        assertEquals("先了解价格，回去考虑",get("patients/"+id,owner).path("note").asText());assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM patient_history"));
        edit("未接通，稍后再联系");assertEquals("STALE",get(path,owner).path("state").asText());assertFalse(get(path,owner).has("result"));
        assertEquals("STALE",ok(HttpMethod.POST,path,owner,body).path("state").asText());assertEquals(1,provider.calls.get());
    }
    @Test void noteRecoveryUsesNotePermissionWhenBriefingIsClosed(){
        String path="patients/"+id+"/summary";var body=request(path,dentist);assertEquals("READY",ok(HttpMethod.POST,path,dentist,body).path("state").asText());
        assertEquals("READY",get("briefing/interpretation-operations/"+body.path("operationId").asText(),dentist).path("state").asText());
        assertEquals(403,call(HttpMethod.GET,"briefing/interpretation",dentist,null).getStatusCode().value());
    }
    @Test void zeroNoteMakesNoRequestAndUnknownFeesRemainReserved() throws Exception{
        edit("");String path="patients/"+id+"/summary";var result=ok(HttpMethod.POST,path,owner,request(path,owner));assertEquals("EMPTY",result.path("reason").asText());assertEquals(0,provider.calls.get());
        edit("人工样例");provider.failure="PROVIDER_UNKNOWN";var body=request(path,owner);result=ok(HttpMethod.POST,path,owner,body);assertEquals("UNAVAILABLE",result.path("state").asText());
        assertEquals(List.of("true"),queryStrings("SELECT (settled_cost IS NULL AND reserved_cost>2)::text FROM clinic_ai_interpretation"));
        provider.failure=null;assertEquals("UNAVAILABLE",ok(HttpMethod.POST,path,owner,request(path,owner)).path("state").asText());assertEquals(1,provider.calls.get());
        assertEquals("UNAVAILABLE",ok(HttpMethod.POST,path,owner,body).path("state").asText());assertEquals(1,provider.calls.get());
    }
    @Test void pointPermissionsAreAppliedBeforeTheModelSeesFacts(){
        ok(HttpMethod.POST,"patients/"+id+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","173","reason","人工测试"));
        for(boolean brief:List.of(false,true))for(boolean points:List.of(false,true)){
            var setting=get("briefing-settings",owner);
            ok(HttpMethod.PUT,"briefing-settings",owner,form("operationId",op(),"expectedVersion",setting.path("version").asText(),"allowDentistViewBriefing",brief));
            ok(HttpMethod.PUT,"point-settings",owner,form("operationId",op(),"allowDentistViewPoints",points));
            if(!brief){assertEquals(403,call(HttpMethod.GET,"briefing/interpretation",dentist,null).getStatusCode().value());continue;}
            assertEquals("READY",ok(HttpMethod.POST,"briefing/interpretation",dentist,request("briefing/interpretation",dentist)).path("state").asText());
            String sent=provider.lastInput.facts().toString();assertEquals(points,sent.contains("173"));assertEquals(points,sent.contains("Point balance"));
            assertFalse(sent.contains("13800004201"));assertFalse(sent.contains("人工虚构客户"));assertFalse(sent.contains("人工虚构诊所"));assertFalse(sent.contains("先了解价格"));
        }
    }
    @Test void preparationFailureDoesNotCallAndFinalizationFailureKeepsUnknownOperation() throws Exception{
        String path="patients/"+id+"/summary";
        exec("CREATE FUNCTION wp42_fail() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RAISE EXCEPTION ''injected persistence failure''; END'");
        try{
            exec("CREATE TRIGGER wp42_fail BEFORE INSERT ON clinic_ai_interpretation FOR EACH ROW EXECUTE FUNCTION wp42_fail()");
            var body=request(path,owner);assertEquals(500,call(HttpMethod.POST,path,owner,body).getStatusCode().value());assertEquals(0,provider.calls.get());
            exec("DROP TRIGGER wp42_fail ON clinic_ai_interpretation");
            exec("CREATE TRIGGER wp42_fail BEFORE UPDATE ON clinic_ai_interpretation FOR EACH ROW EXECUTE FUNCTION wp42_fail()");
            body=request(path,owner);assertEquals(500,call(HttpMethod.POST,path,owner,body).getStatusCode().value());assertEquals(1,provider.calls.get());
            exec("DROP TRIGGER wp42_fail ON clinic_ai_interpretation");
            assertEquals("RUNNING",get("briefing/interpretation-operations/"+body.path("operationId").asText(),owner).path("state").asText());
            db.update("UPDATE clinic_ai_interpretation SET deadline=clock_timestamp()-interval '1 second'");
            assertEquals("PROVIDER_UNKNOWN",get(path,owner).path("reason").asText());
            assertEquals("UNAVAILABLE",ok(HttpMethod.POST,path,owner,body).path("state").asText());assertEquals(1,provider.calls.get());
            assertEquals("先了解价格，回去考虑",get("patients/"+id,owner).path("note").asText());
        }finally{exec("DROP TRIGGER IF EXISTS wp42_fail ON clinic_ai_interpretation");exec("DROP FUNCTION wp42_fail()");}
    }
    @Test void realHttpLargeTargetIdsAndConflictInputsRemainExact() throws Exception{
        exec("ALTER TABLE clinic_patient ALTER COLUMN id RESTART WITH 9007199254740993");
        String big=ok(HttpMethod.POST,"patients",owner,form("operationId",op(),"name","大编号虚构客户","phone","13800004207","note","未接通")).path("id").asText();
        assertEquals("9007199254740993",big);String path="patients/"+big+"/summary";var body=request(path,owner);
        var result=ok(HttpMethod.POST,path,owner,body);assertTrue(result.path("result").path("sources").get(0).path("url").asText().endsWith(big));
        body.put("expectedSourceHash","f".repeat(64));assertEquals(409,call(HttpMethod.POST,path,owner,body).getStatusCode().value());assertEquals(1,provider.calls.get());
        java.nio.file.Files.writeString(java.nio.file.Path.of("../notes/wp4-2-evidence/id-http.json"),result.toPrettyString());
    }
    @Test void differentTargetsCannotSpendTheLastReservationConcurrently() throws Exception{
        String second=ok(HttpMethod.POST,"patients",owner,form("operationId",op(),"name","虚构乙","phone","13800004202","note","未接通")).path("id").asText();
        String path="patients/"+id+"/summary",other="patients/"+second+"/summary";
        var firstBody=request(path,owner);var otherBody=request(other,dentist);
        provider.entered=new CountDownLatch(1);provider.release=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        try(var barrier=openConnection()){
            barrier.setAutoCommit(false);int blocker;
            try(var st=barrier.createStatement()){var row=st.executeQuery("SELECT pg_backend_pid()");row.next();blocker=row.getInt(1);st.executeQuery("SELECT id FROM tenant WHERE id=1 FOR UPDATE");}
            var first=pool.submit(()->call(HttpMethod.POST,path,owner,firstBody));var secondCall=pool.submit(()->call(HttpMethod.POST,other,dentist,otherBody));
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);boolean waiting=false;
            while(System.nanoTime()<until){
                waiting=db.queryForObject("SELECT count(*) FILTER(WHERE ?=ANY(pg_blocking_pids(pid)))>0 AND count(*) FILTER(WHERE wait_event_type='Lock')>=2 FROM pg_stat_activity WHERE datname='loopbase_test'",Boolean.class,blocker);
                if(waiting)break;Thread.sleep(20);
            }
            assertTrue(waiting,"two actual PG lock waiters before releasing the budget race");barrier.commit();assertTrue(provider.entered.await(5,TimeUnit.SECONDS));
            until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);while(!first.isDone()&&!secondCall.isDone()&&System.nanoTime()<until)Thread.sleep(20);
            boolean firstDenied=first.isDone();var denied=(firstDenied?first:secondCall).get(2,TimeUnit.SECONDS);assertEquals("BUDGET",denied.getBody().path("reason").asText());assertEquals(1,provider.calls.get());
            assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM clinic_ai_interpretation"));
            provider.release.countDown();var a=first.get(10,TimeUnit.SECONDS).getBody();var b=secondCall.get(10,TimeUnit.SECONDS).getBody();
            assertEquals(1,List.of(a,b).stream().filter(v->v.path("state").asText().equals("READY")).count());
            assertEquals("READY",ok(HttpMethod.POST,firstDenied?path:other,firstDenied?owner:dentist,firstDenied?firstBody:otherBody).path("state").asText());assertEquals(2,provider.calls.get());
        }finally{provider.release.countDown();pool.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(strings={"BRIEFING","POINTS"})
    void closingPermissionDuringTheProviderWaitDiscardsRestrictedText(String closed) throws Exception{
        var setting=get("briefing-settings",owner);
        ok(HttpMethod.PUT,"briefing-settings",owner,form("operationId",op(),"expectedVersion",setting.path("version").asText(),"allowDentistViewBriefing",true));
        ok(HttpMethod.PUT,"point-settings",owner,form("operationId",op(),"allowDentistViewPoints",true));
        String path="briefing/interpretation";var body=request(path,dentist);
        provider.entered=new CountDownLatch(1);provider.release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
        try{
            var first=pool.submit(()->call(HttpMethod.POST,path,dentist,body));assertTrue(provider.entered.await(5,TimeUnit.SECONDS));
            if(closed.equals("BRIEFING"))ok(HttpMethod.PUT,"briefing-settings",owner,form("operationId",op(),"expectedVersion",get("briefing-settings",owner).path("version").asText(),"allowDentistViewBriefing",false));
            else ok(HttpMethod.PUT,"point-settings",owner,form("operationId",op(),"allowDentistViewPoints",false));
            provider.release.countDown();var response=first.get(10,TimeUnit.SECONDS);
            if(closed.equals("BRIEFING"))assertEquals(403,response.getStatusCode().value());
            else {assertEquals("STALE",response.getBody().path("state").asText());assertFalse(response.getBody().has("result"));}
            assertEquals(List.of("true"),queryStrings("SELECT (result IS NULL)::text FROM clinic_ai_interpretation"));assertEquals(1,provider.calls.get());
        }finally{provider.release.countDown();pool.shutdownNow();}
    }
    AiSummaryService configured(String vendor,String currency){
        var env=new MockEnvironment();Map<String,String> values=Map.ofEntries(Map.entry("mode","real"),Map.entry("provider",vendor),Map.entry("base-url","https://example.invalid/v1"),Map.entry("model","test-only"),Map.entry("api-key","synthetic-noncredential"),Map.entry("budget.currency",currency),Map.entry("budget.daily-limit","10"),Map.entry("test.cost-limit","3"),Map.entry("test.max-calls","20"),Map.entry("test.run-id","isolated-test"),Map.entry("pricing.max-input-tokens","1000000"),Map.entry("pricing.input-per-million","2"),Map.entry("pricing.output-per-million","8"));
        values.forEach((k,v)->env.setProperty("loopbase.ai."+k,v));var settings=new AiSettings(env);
        return new AiSummaryService(db,json,new DatabaseSummarySource(briefing,patients,db,json,settings),provider,settings,briefing,transactions);
    }
    @Test void changingProviderDoesNotClearUnknownChargesOrRepriceOldOperations() throws Exception{
        String path="patients/"+id+"/summary";provider.failure="PROVIDER_UNKNOWN";var body=request(path,owner);ok(HttpMethod.POST,path,owner,body);
        long session=db.queryForObject("SELECT id FROM session WHERE identity_id=1 AND kind='TENANT' ORDER BY id DESC LIMIT 1",Long.class);
        provider.failure=null;var changed=configured("another-compatible-provider","CNY");
        assertEquals("STALE",changed.generate(session,"PATIENT_NOTE",Long.valueOf(id),body).path("state").asText());
        String hash=changed.status(session,"PATIENT_NOTE",Long.valueOf(id)).path("sourceHash").asText();
        assertEquals("BUDGET",changed.generate(session,"PATIENT_NOTE",Long.valueOf(id),form("operationId",op(),"expectedSourceHash",hash)).path("reason").asText());
        var currency=configured("another-compatible-provider","USD");hash=currency.status(session,"PATIENT_NOTE",Long.valueOf(id)).path("sourceHash").asText();
        assertEquals("BUDGET_CURRENCY",currency.generate(session,"PATIENT_NOTE",Long.valueOf(id),form("operationId",op(),"expectedSourceHash",hash)).path("reason").asText());
        assertEquals(1,provider.calls.get());assertEquals(List.of("true"),queryStrings("SELECT (provider='fixture' AND currency='CNY' AND pricing->>'inputPerMillion'='2' AND settled_cost IS NULL AND reserved_cost>2)::text FROM clinic_ai_interpretation"));
    }
    @ParameterizedTest @ValueSource(strings={"POINTS","REFERRAL","RESCHEDULE_TODAY","RESCHEDULE_FUTURE"})
    void briefingChangesDuringTheNetworkWaitCannotBecomeCurrentText(String change) throws Exception {
        String replacement=null,appointment=null;ObjectNode booking=null;
        if(change.equals("REFERRAL")){
            String parent=ok(HttpMethod.POST,"patients",owner,form("operationId",op(),"name","虚构原推荐人","phone","13800004202")).path("id").asText();
            replacement=ok(HttpMethod.POST,"patients",owner,form("operationId",op(),"name","虚构纠正推荐人","phone","13800004203")).path("id").asText();
            ok(HttpMethod.PUT,"patients/"+id+"/referrer",owner,form("operationId",op(),"referrerId",parent));
        }
        if(change.startsWith("RESCHEDULE")){
            var opening=form("operationId",op(),"expectedVersion",get("opening",owner).path("version"),"durationMinutes","30");
            var weekly=opening.putArray("weekly");for(int day=0;day<7;day++)weekly.addArray().addObject().put("start","09:00").put("end","17:00");opening.putArray("closedDates");
            var saved=ok(HttpMethod.POST,"opening",owner,opening);
            String date=java.time.LocalDate.parse(get("appointment-context",owner).path("today").asText()).plusDays(2).toString();
            booking=form("operationId",op(),"date",date,"time","10:00","expectedOpeningVersion",saved.path("version").asText());
            appointment=ok(HttpMethod.POST,"patients/"+id+"/appointments",owner,booking).path("id").asText();
            // Seed an earlier appointment on today's calendar without booking a past time through the UI.
            if(change.equals("RESCHEDULE_TODAY"))db.update("UPDATE clinic_appointment SET starts_at=((clock_timestamp() AT TIME ZONE 'Asia/Shanghai')::date+time '09:00') AT TIME ZONE 'Asia/Shanghai' WHERE id=?",Long.valueOf(appointment));
        }
        String path="briefing/interpretation";var body=request(path,owner);provider.entered=new CountDownLatch(1);provider.release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
        try {
            var pending=pool.submit(()->call(HttpMethod.POST,path,owner,body));assertTrue(provider.entered.await(5,TimeUnit.SECONDS));
            if(change.equals("POINTS"))ok(HttpMethod.POST,"patients/"+id+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","41","reason","人工测试"));
            if(change.equals("REFERRAL"))ok(HttpMethod.PUT,"patients/"+id+"/referrer",owner,form("operationId",op(),"referrerId",replacement,"reason","人工更正"));
            if(change.startsWith("RESCHEDULE"))ok(HttpMethod.POST,"appointments/"+appointment+"/reschedule",owner,booking.put("operationId",op()).put("time","11:00").put("expectedVersion","1").put("confirmedConsent",true));
            String expected=change.equals("RESCHEDULE_FUTURE")?"READY":"STALE";
            provider.release.countDown();var result=pending.get(10,TimeUnit.SECONDS).getBody();assertEquals(expected,result.path("state").asText());assertEquals(expected.equals("READY"),result.has("result"));
            assertEquals(expected,get(path,owner).path("state").asText());assertEquals(1,provider.calls.get());
        } finally { provider.release.countDown();pool.shutdownNow(); }
    }
    @Test void isolatedShanghaiDayBoundaryDiscardsTextButKeepsTheReservationDay() throws Exception {
        var day=new java.util.concurrent.atomic.AtomicReference<>("2026-10-28");
        SummarySource clockSource=new SummarySource(){
            public Snapshot capture(long session,String kind,Long target){var s=source.capture(session,kind,target);return new Snapshot(s.actor(),s.tenant(),s.role(),s.kind(),s.patientId(),s.origin(),s.facts(),s.references(),AiSettings.hash(s.sourceHash()+day.get()),s.asOf(),day.get());}
            public void finish(long session){source.finish(session);}
        };
        var service=new AiSummaryService(db,json,clockSource,provider,settings,briefing,transactions);
        long session=sessions.validate(owner).orElseThrow().sessionId();Long target=Long.valueOf(id);String hash=service.status(session,"PATIENT_NOTE",target).path("sourceHash").asText();var body=form("operationId",op(),"expectedSourceHash",hash);
        provider.entered=new CountDownLatch(1);provider.release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
        try {
            var pending=pool.submit(()->service.generate(session,"PATIENT_NOTE",target,body));assertTrue(provider.entered.await(5,TimeUnit.SECONDS));day.set("2026-10-29");provider.release.countDown();
            assertEquals("STALE",pending.get(10,TimeUnit.SECONDS).path("state").asText());assertEquals(List.of("2026-10-28"),queryStrings("SELECT budget_day::text FROM clinic_ai_interpretation"));assertEquals(1,provider.calls.get());
        } finally { provider.release.countDown();pool.shutdownNow(); }
    }
    @ParameterizedTest @ValueSource(strings={"EDIT","LOGOUT","EXPIRE","REVOKE","DISABLE_TENANT","DUPLICATE"})
    void inFlightResultCannotSurviveOwnershipChanges(String action) throws Exception{
        String path="patients/"+id+"/summary";var body=request(path,owner);provider.entered=new CountDownLatch(1);provider.release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
        try{
            var first=pool.submit(()->call(HttpMethod.POST,path,owner,body));assertTrue(provider.entered.await(5,TimeUnit.SECONDS));
            assertEquals("RUNNING",get(path,owner).path("state").asText());
            if(action.equals("EDIT"))edit("已修改当前情况");
            if(action.equals("LOGOUT"))assertEquals(200,rest.postForEntity("/api/session/logout",new HttpEntity<>(null,bearer(owner)),JsonNode.class).getStatusCode().value());
            if(action.equals("EXPIRE"))db.update("UPDATE session SET expires_at=clock_timestamp()-interval '1 second' WHERE token_hash IS NOT NULL AND identity_id=1");
            if(action.equals("REVOKE"))db.update("UPDATE role SET status='DISABLED',version=version+1 WHERE identity_id=1 AND role_type='OWNER'");
            if(action.equals("DISABLE_TENANT"))db.update("UPDATE tenant SET status='DISABLED',version=version+1 WHERE id=1");
            if(action.equals("DUPLICATE")){assertEquals("RUNNING",ok(HttpMethod.POST,path,owner,body).path("state").asText());assertEquals(409,call(HttpMethod.POST,path,owner,request(path,owner)).getStatusCode().value());}
            provider.release.countDown();var response=first.get(10,TimeUnit.SECONDS);assertEquals(1,provider.calls.get());
            if(action.equals("DUPLICATE"))assertEquals("READY",response.getBody().path("state").asText());
            else if(action.equals("EDIT")){assertEquals("STALE",response.getBody().path("state").asText());assertFalse(response.getBody().has("result"));}
            else assertTrue(response.getStatusCode().is4xxClientError());
            assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM clinic_ai_interpretation"));
        }finally{provider.release.countDown();pool.shutdownNow();}
    }
    HttpHeaders bearer(String token){var h=new HttpHeaders();h.setBearerAuth(token);return h;}
}
