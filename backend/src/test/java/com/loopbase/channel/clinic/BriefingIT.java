package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.util.*;
import java.util.concurrent.*;
import java.time.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase"})
class BriefingIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired SessionService sessions;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    String owner,dentist;
    @BeforeEach void clinic() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('甲诊所','CLINIC','ACTIVE'),('乙诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800004100','ACTIVE'),('13800004109','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE')");
        owner=token(1,1,RoleType.OWNER);dentist=token(2,1,RoleType.FRONTDESK);
    }
    String token(long actor,long tenant,RoleType role){return sessions.issue(new SessionService.IssueSpec(actor,SessionKind.TENANT,false,tenant,role,0L,0L,SessionChannel.MINIAPP,"wp41-"+UUID.randomUUID())).token();}
    ObjectNode form(Object... values){var f=json.createObjectNode();for(int i=0;i<values.length;i+=2)f.set(values[i].toString(),json.valueToTree(values[i+1]));return f;}
    String op(){return UUID.randomUUID().toString();}
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body){var h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);return rest.exchange("/api/clinic/"+path,method,new HttpEntity<>(body,h),JsonNode.class);}
    JsonNode ok(HttpMethod method,String path,String token,Object body){var r=call(method,path,token,body);assertEquals(200,r.getStatusCode().value(),String.valueOf(r.getBody()));assertTrue(r.getHeaders().getCacheControl().contains("no-store"));return r.getBody();}
    JsonNode get(String path,String token){return ok(HttpMethod.GET,path,token,null);}
    @Test void briefingPermissionIsIndependentFromPointPermissionAndVersioned() {
        var c=get("briefing-context",dentist);assertEquals("2",c.path("actorId").asText());assertEquals("1",c.path("tenantId").asText());assertFalse(c.path("allowBriefing").asBoolean());
        assertEquals(403,call(HttpMethod.GET,"briefing",dentist,null).getStatusCode().value());
        var f=form("operationId",op(),"expectedVersion","0","allowDentistViewBriefing",true);
        var s=ok(HttpMethod.PUT,"briefing-settings",owner,f);assertEquals("1",s.path("version").asText());assertEquals(s,ok(HttpMethod.PUT,"briefing-settings",owner,f));
        c=get("briefing-context",dentist);assertTrue(c.path("allowBriefing").asBoolean());assertFalse(c.path("allowPoints").asBoolean());
        assertEquals(403,call(HttpMethod.PUT,"briefing-settings",dentist,form("operationId",op(),"expectedVersion","1","allowDentistViewBriefing",false)).getStatusCode().value());
        assertEquals(409,call(HttpMethod.PUT,"briefing-settings",owner,form("operationId",op(),"expectedVersion","0","allowDentistViewBriefing",false)).getStatusCode().value());
        assertEquals(1,get("briefing-settings/history",owner).path("items").size());
    }
    JsonNode patient(String name,String phone,String ref,String date){var f=form("operationId",op(),"name",name,"phone",phone,"historical",true);if(ref!=null)f.put("referrerId",ref);if(date!=null)f.put("referralDate",date);return ok(HttpMethod.POST,"patients",owner,f);}
    @Test void correctedGraphHasDistinctPeopleAndPeriodUsesTheLastReferralDate(){
        var a=patient("甲","13800004101",null,null);var b=patient("乙","13800004102",a.path("id").asText(),"2026-01-01");var c=patient("丙","13800004103",b.path("id").asText(),"2026-02-01");patient("丁","13800004104",a.path("id").asText(),null);
        var r=get("referral-statistics",owner);assertEquals("1",r.path("missingReferralDates").asText());var top=r.path("items").get(0);assertEquals(a.path("id").asText(),top.path("id").asText());assertEquals("2",top.path("directCount").asText());assertEquals("1",top.path("indirectCount").asText());
        r=get("referral-statistics?start=2026-02-01&end=2026-02-01&level=indirect",owner);assertEquals("1",r.path("items").get(0).path("indirectCount").asText());assertEquals("0",r.path("items").get(0).path("directCount").asText());
        var sources=get("referral-statistics/"+a.path("id").asText()+"/sources?level=indirect",owner);assertEquals(c.path("id").asText(),sources.path("items").get(0).path("id").asText());
        ok(HttpMethod.PUT,"patients/"+c.path("id").asText()+"/referrer",owner,form("operationId",op(),"referrerId",a.path("id").asText(),"reason","核对后纠正"));
        r=get("referral-statistics",owner);assertEquals("3",r.path("items").get(0).path("directCount").asText());assertEquals("0",r.path("items").get(0).path("indirectCount").asText());
        var brief=get("briefing",owner);assertEquals("事实摘要",brief.path("title").asText());assertEquals("0",brief.path("points").path("balance").asText());
    }
    @ParameterizedTest @CsvSource({"true,true", "true,false", "false,true", "false,false"})
    void registeredContactDetailsAreReportedWithoutInventingContactHistory(boolean hasNote,boolean hasDate){
        String today=get("briefing",owner).path("today").asText();
        String ref=patient("推荐人","13800004178",null,null).path("id").asText();
        var f=form("operationId",op(),"name","登记联系情况","phone","13800004177","referrerId",ref);
        if(hasNote)f.put("note","客户约定当天晚饭后再联系");
        if(hasDate)f.put("contactDate",today);
        String id=ok(HttpMethod.POST,"patients",owner,f).path("id").asText();
        var detail=get("patients/"+id,owner);
        if(hasNote)assertEquals("客户约定当天晚饭后再联系",detail.path("note").asText());
        var row=get("referral-statistics/"+ref+"/sources",owner).path("items").get(0);
        assertEquals(hasDate?"下次联系 "+today:hasNote?"已有情况备注，当前无待处理约定":"尚未记录联系情况",row.path("contactText").asText());
        var brief=get("briefing",owner);
        assertEquals(hasDate?"1":"0",brief.path("contactsCount").asText());
        if(hasDate)assertEquals("下次联系 "+today,brief.path("contacts").get(0).path("contactText").asText());
        var history=get("patients/"+id+"/history",owner);
        assertEquals(1,history.size());assertEquals("REGISTER",history.get(0).path("action").asText());
        if(hasDate){
            var saved=ok(HttpMethod.POST,"patients/"+id+"/contact-process",owner,form("operationId",op(),"expectedContactVersion","1","expectedContactDate",today,"confirmed",true,"note","未接通"));
            assertTrue(saved.path("contactDate").isNull());assertEquals(detail.path("note"),saved.path("note"));
            row=get("referral-statistics/"+ref+"/sources",owner).path("items").get(0);
            assertEquals("已有联系记录，当前无待处理约定",row.path("contactText").asText());
        }
    }
    @Test void contactProcessingEndsOnlyTheVersionTheUserConfirmed(){
        var p=patient("联系客户","13800004101",null,null);String id=p.path("id").asText();
        var edit=form("operationId",op(),"expectedContactVersion","1","contactDate","2026-01-01","note","请下午联络");
        var saved=ok(HttpMethod.PUT,"patients/"+id+"/contact",owner,edit);assertEquals("2",saved.path("contactVersion").asText());assertEquals(saved,ok(HttpMethod.PUT,"patients/"+id+"/contact",owner,edit));
        assertEquals("1",get("briefing",owner).path("contactsCount").asText());
        var process=form("operationId",op(),"expectedContactVersion","2","expectedContactDate","2026-01-01","confirmed",true,"note","电话未接，稍后另约");
        saved=ok(HttpMethod.POST,"patients/"+id+"/contact-process",dentist,process);assertEquals("3",saved.path("contactVersion").asText());assertTrue(saved.path("contactDate").isNull());assertEquals("请下午联络",saved.path("note").asText());
        assertEquals(saved,ok(HttpMethod.POST,"patients/"+id+"/contact-process",dentist,process));assertEquals("0",get("briefing",owner).path("contactsCount").asText());
        assertEquals(409,call(HttpMethod.PUT,"patients/"+id+"/contact",owner,form("operationId",op(),"expectedContactVersion","2","contactDate","2026-01-01")).getStatusCode().value());
        assertEquals(400,call(HttpMethod.PUT,"patients/"+id+"/contact",owner,form("operationId",op(),"note","旧未完成提交")).getStatusCode().value());
        var history=get("patients/"+id+"/history",owner);assertEquals("CONTACT_PROCESS",history.get(0).path("action").asText());assertEquals("FRONTDESK",history.get(0).path("actorRole").asText());assertEquals("电话未接，稍后另约",history.get(0).path("form").path("note").asText());
    }
    @Test void hiddenPointFieldsAreOmittedInAllFourPermissionCombinations() {
        for(boolean briefing:List.of(false,true))for(boolean point:List.of(false,true)){
            var s=get("briefing-settings",owner);ok(HttpMethod.PUT,"briefing-settings",owner,form("operationId",op(),"expectedVersion",s.path("version").asText(),"allowDentistViewBriefing",briefing));
            // Existing Point seam remains separate and must not overwrite the new columns.
            var r=call(HttpMethod.PUT,"point-settings",owner,form("operationId",op(),"allowDentistViewPoints",point));assertEquals(200,r.getStatusCode().value());
            var context=get("briefing-context",dentist);assertEquals(briefing,context.path("allowBriefing").asBoolean());assertEquals(point,context.path("allowPoints").asBoolean());
            r=call(HttpMethod.GET,"briefing",dentist,null);assertEquals(briefing?200:403,r.getStatusCode().value());
            if(briefing){assertEquals(point,r.getBody().has("points"));assertEquals(point,r.getBody().has("requests"));assertEquals(point,r.getBody().has("requestsCount"));}
            assertEquals(briefing?200:403,call(HttpMethod.GET,"referral-statistics",dentist,null).getStatusCode().value());
            assertEquals(200,call(HttpMethod.GET,"patients",dentist,null).getStatusCode().value());
        }
    }
    @Test void strictQueriesAndReadOnlyPermissionsDoNotCreateFacts() throws Exception {
        for(String path:List.of("briefing?tenant=2","briefing?section=unknown","briefing?page=-1","briefing-context?a=1","referral-statistics?level=x","referral-statistics?start=2026-02-30&end=2026-03-01","referral-statistics?start=2026-02-01","referral-statistics?start=2026-03-01&end=2026-02-01","referral-statistics?level=direct&level=indirect","referral-statistics/01/sources")){
            var r=call(HttpMethod.GET,path,owner,null);assertEquals(400,r.getStatusCode().value(),path);assertTrue(r.getHeaders().getCacheControl().contains("no-store"));
        }
        assertEquals(401,call(HttpMethod.GET,"briefing",null,null).getStatusCode().value());
        var member=token(1,1,RoleType.MEMBER);assertTrue(call(HttpMethod.GET,"briefing",member,null).getStatusCode().is4xxClientError());
        assertEquals(404,call(HttpMethod.GET,"referral-statistics/99/sources",owner,null).getStatusCode().value());
        get("briefing",owner);get("referral-statistics",owner);assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM patient_history"));assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM point_operation"));
    }
    @Test void pointAggregatesUseCurrentActualRedemptionWithoutJoinFanout() {
        String a=patient("甲","13800004101",null,null).path("id").asText();String b=patient("乙","13800004102",a,"2026-01-01").path("id").asText();
        for(int i=0;i<2;i++)ok(HttpMethod.POST,"patients/"+a+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","100","reason","补加"));
        ok(HttpMethod.POST,"patients/"+a+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","30","reason","历史未兑现","historicalOutstanding",true));
        ok(HttpMethod.POST,"patients/"+a+"/point-adjustments",owner,form("operationId",op(),"direction","DEDUCT","points","10","reason","扣减"));
        var redeemed=ok(HttpMethod.POST,"patients/"+a+"/redemptions",owner,form("operationId",op(),"points","20","method","CASH","confirmedActual",true,"unlinkedConfirmed",true,"expectedActiveRequestId",null));
        ok(HttpMethod.POST,"redemptions/"+redeemed.path("id").asText()+"/corrections",owner,form("operationId",op(),"expectedVersion","1","actualPoints","15","reason","核对实付"));
        var p=get("briefing",owner).path("points");assertEquals("200",p.path("added").asText());assertEquals("30",p.path("historicalOutstanding").asText());assertEquals("10",p.path("deducted").asText());assertEquals("15",p.path("redeemed").asText());assertEquals("205",p.path("balance").asText());
        assertEquals("1",get("referral-statistics",owner).path("items").get(0).path("directCount").asText());
    }
    @Test void totalsCanExceedBigintAndHttpIdsRemainExact() throws Exception {
        exec("ALTER TABLE clinic_patient ALTER COLUMN id RESTART WITH 9007199254740993");
        var a=patient("大编号甲","13800004101",null,null);var b=patient("大编号乙","13800004102",a.path("id").asText(),"2026-01-01");
        for(var p:List.of(a,b))ok(HttpMethod.POST,"patients/"+p.path("id").asText()+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","9223372036854775807","reason","上限数量"));
        assertEquals("18446744073709551614",get("briefing",owner).path("points").path("balance").asText());
        var stats=get("referral-statistics",owner);assertEquals("9007199254740993",stats.path("items").get(0).path("id").asText());
        assertTrue(get("patients/"+a.path("id").asText(),owner).path("createdBy").isTextual());
        var history=get("patients/"+a.path("id").asText()+"/history",owner);assertTrue(history.get(0).path("id").isTextual());assertTrue(history.get(0).path("actorId").isTextual());
        java.nio.file.Path out=java.nio.file.Path.of("../notes/wp4-1-evidence/id-http.json");java.nio.file.Files.writeString(out,stats.toPrettyString());
    }
    @Test void paginationRejectsChangedFactsOrChangedScope() throws Exception {
        // Set-based fixture only for the 50-row boundary, not fake browser evidence.
        exec("INSERT INTO identity(phone,status) SELECT '1390000'||lpad(n::text,4,'0'),'ACTIVE' FROM generate_series(1,104)n");
        exec("INSERT INTO clinic_patient(tenant_id,identity_id,name,registered_phone,created_by,created_role) SELECT 1,id,'客户'||id,phone,1,'OWNER' FROM identity WHERE id>=3");
        exec("UPDATE clinic_patient SET referrer_id=id-52,referral_date='2026-01-01' WHERE id>52");
        var first=get("referral-statistics",owner);assertEquals(50,first.path("items").size());assertTrue(first.path("itemsHasMore").asBoolean());String cursor=first.path("nextCursor").asText();
        var second=get("referral-statistics?cursor="+cursor,owner);assertEquals(2,second.path("items").size());assertFalse(second.path("itemsHasMore").asBoolean());
        assertEquals(409,call(HttpMethod.GET,"referral-statistics?level=indirect&cursor="+cursor,owner,null).getStatusCode().value());
        exec("UPDATE clinic_patient SET referral_date='2026-01-02' WHERE id=104");assertEquals(409,call(HttpMethod.GET,"referral-statistics?cursor="+cursor,owner,null).getStatusCode().value());
    }
    @Test void oldSavedContactCanReplayButUnverifiedLegacyCannotBeResubmitted() throws Exception {
        String id=patient("旧联系","13800004101",null,null).path("id").asText();var f=form("operationId",op(),"note","旧原话","contactDate","2026-01-01");
        var old=form("action","CONTACT","patientId",Long.parseLong(id),"form",f);var result=form("id",Long.parseLong(id),"identityId",3,"note","旧原话","contactDate","2026-01-01");
        db.update("INSERT INTO patient_history(tenant_id,patient_id,actor_id,actor_role,action,form,after_data) VALUES (1,?,1,'OWNER','CONTACT',?::jsonb,?::jsonb)",Long.parseLong(id),f.toString(),result.toString());
        db.update("INSERT INTO patient_operation(tenant_id,actor_id,operation_id,payload,result) VALUES (1,1,?,?::jsonb,?::jsonb)",f.path("operationId").asText(),old.toString(),result.toString());
        var recover=form("mode","contact","patientId",id,"payload",f);
        assertTrue(ok(HttpMethod.POST,"patients/operation-recovery",owner,recover).path("matched").asBoolean());
        assertFalse(ok(HttpMethod.POST,"patients/operation-recovery",dentist,recover).path("matched").asBoolean());
        assertEquals("旧原话",ok(HttpMethod.PUT,"patients/"+id+"/contact",owner,f).path("note").asText());
        f.put("operationId",op());assertFalse(ok(HttpMethod.POST,"patients/operation-recovery",owner,form("mode","contact","patientId",id,"payload",f)).path("matched").asBoolean());
        assertEquals(400,call(HttpMethod.PUT,"patients/"+id+"/contact",owner,f).getStatusCode().value());assertEquals(List.of("2"),queryStrings("SELECT count(*) FROM patient_history"));
    }
    @Test void v10UpgradePreservesOldRowsAndAppliesCurrentMigrations() throws Exception {
        var old=org.flywaydb.core.Flyway.configure().dataSource(JDBC_URL,DB_USER,DB_PASSWORD).target("10").cleanDisabled(false).load();old.clean();old.migrate();
        try{
            clinic();exec("INSERT INTO clinic_patient(tenant_id,identity_id,name,registered_phone,created_by,created_role,note,contact_date) VALUES (1,1,'旧客户','13800004100',1,'OWNER','保留原话','2026-01-01')");exec("INSERT INTO clinic_point_setting(tenant_id,allow_dentist_view_points) VALUES (1,true)");
            var before=queryStrings("SELECT row(id,tenant_id,identity_id,name,note,contact_date,created_at)::text FROM clinic_patient");assertEquals(migrationCount()-10,FLYWAY.migrate().migrationsExecuted);assertEquals(before,queryStrings("SELECT row(id,tenant_id,identity_id,name,note,contact_date,created_at)::text FROM clinic_patient"));
            assertEquals(List.of("1"),queryStrings("SELECT contact_version FROM clinic_patient"));assertEquals(List.of("false:true:0"),queryStrings("SELECT allow_dentist_view_briefing||':'||allow_dentist_view_points||':'||briefing_version FROM clinic_point_setting"));assertEquals(List.of("39"),queryStrings("SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history'"));assertEquals(0,FLYWAY.migrate().migrationsExecuted);
        }finally{FLYWAY.migrate();}
    }
    @Test void auditFailureRollsBackContactAndSettingAtomically() throws Exception {
        String id=patient("回滚客户","13800004101",null,null).path("id").asText();
        for(String table:List.of("patient_operation","briefing_setting_operation")){
            exec("CREATE FUNCTION wp41_fail() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RAISE EXCEPTION ''op failure''; END'");exec("CREATE TRIGGER wp41_fail BEFORE INSERT ON "+table+" FOR EACH ROW EXECUTE FUNCTION wp41_fail()");
            try{var r=table.equals("patient_operation")?call(HttpMethod.PUT,"patients/"+id+"/contact",owner,form("operationId",op(),"expectedContactVersion","1","note","不应保存")):call(HttpMethod.PUT,"briefing-settings",owner,form("operationId",op(),"expectedVersion","0","allowDentistViewBriefing",true));assertTrue(r.getStatusCode().value()>=400);assertEquals("1",get("patients/"+id,owner).path("contactVersion").asText());assertFalse(get("briefing-settings",owner).path("allowDentistViewBriefing").asBoolean());}
            finally{exec("DROP TRIGGER wp41_fail ON "+table);exec("DROP FUNCTION wp41_fail()");}
        }
    }
    void waitBlocked(int blocker) throws Exception {long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);while(System.nanoTime()<until){if(db.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid))",Long.class,blocker)>0)return;Thread.sleep(20);}fail("request did not reach real DB lock");}
    @ParameterizedTest @CsvSource({"briefing,EXPIRE","setting,EXPIRE","contact,EXPIRE","briefing,LOGOUT","setting,LOGOUT","contact,LOGOUT","briefing,REVOKE","setting,REVOKE","contact,REVOKE"})
    void finalSourceInvalidationRollsBackAfterTheActualLockWait(String kind,String change) throws Exception {
        String id=patient("锁等待","13800004101",null,null).path("id").asText();long source=sessions.validate(owner).orElseThrow().sessionId();var pool=Executors.newSingleThreadExecutor();
        try(var c=openConnection()){c.setAutoCommit(false);int blocker;try(var st=c.createStatement()){var r=st.executeQuery("SELECT pg_backend_pid()");r.next();blocker=r.getInt(1);st.executeQuery("SELECT id FROM session WHERE id="+source+" FOR UPDATE");}
            var pending=pool.submit(()->kind.equals("briefing")?call(HttpMethod.GET,"briefing",owner,null):kind.equals("setting")?call(HttpMethod.PUT,"briefing-settings",owner,form("operationId",op(),"expectedVersion","0","allowDentistViewBriefing",true)):call(HttpMethod.PUT,"patients/"+id+"/contact",owner,form("operationId",op(),"expectedContactVersion","1","note","不能提交")));
            waitBlocked(blocker);try(var st=c.createStatement()){
                if(change.equals("EXPIRE"))st.executeUpdate("UPDATE session SET expires_at=clock_timestamp()-interval '1 second' WHERE id="+source);
                else if(change.equals("LOGOUT"))st.executeUpdate("UPDATE session SET revoked=true,revoked_at=clock_timestamp() WHERE id="+source);
                else st.executeUpdate("UPDATE role SET status='DISABLED',version=version+1 WHERE identity_id=1 AND tenant_id=1 AND role_type='OWNER'");
            }c.commit();assertEquals(401,pending.get(15,TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(List.of("1"),queryStrings("SELECT contact_version FROM clinic_patient"));assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM briefing_setting_operation"));
        }finally{pool.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(booleans={true,false})
    void processAndNewContactCannotSilentlyOverwriteEachOther(boolean processFirst) throws Exception {
        String id=patient("并发联系","13800004101",null,null).path("id").asText();
        ok(HttpMethod.PUT,"patients/"+id+"/contact",owner,form("operationId",op(),"expectedContactVersion","1","contactDate","2026-01-01","note","原话"));
        var process=form("operationId",op(),"expectedContactVersion","2","expectedContactDate","2026-01-01","confirmed",true);
        var edit=form("operationId",op(),"expectedContactVersion","2","contactDate","2026-01-01","note","新约定");
        long source=sessions.validate(owner).orElseThrow().sessionId();var pool=Executors.newFixedThreadPool(2);
        try(var c=openConnection()){c.setAutoCommit(false);int blocker;try(var st=c.createStatement()){var r=st.executeQuery("SELECT pg_backend_pid()");r.next();blocker=r.getInt(1);st.executeQuery("SELECT id FROM session WHERE id="+source+" FOR UPDATE");}
            var first=pool.submit(()->call(processFirst?HttpMethod.POST:HttpMethod.PUT,"patients/"+id+(processFirst?"/contact-process":"/contact"),owner,processFirst?process:edit));waitBlocked(blocker);
            var second=pool.submit(()->call(processFirst?HttpMethod.PUT:HttpMethod.POST,"patients/"+id+(processFirst?"/contact":"/contact-process"),dentist,processFirst?edit:process));
            c.commit();assertEquals(200,first.get(15,TimeUnit.SECONDS).getStatusCode().value());assertEquals(409,second.get(15,TimeUnit.SECONDS).getStatusCode().value());
            var saved=get("patients/"+id,owner);assertEquals("3",saved.path("contactVersion").asText());assertEquals(processFirst?null:"2026-01-01",saved.path("contactDate").isNull()?null:saved.path("contactDate").asText());
        }finally{pool.shutdownNow();}
    }
    @Test void aggregateNeverCombinesDifferentPointInstants() throws Exception {
        String id=patient("一致事实","13800004101",null,null).path("id").asText();var pool=Executors.newSingleThreadExecutor();
        try{var writer=pool.submit(()->{for(int i=0;i<8;i++)ok(HttpMethod.POST,"patients/"+id+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","1","reason","本次补加"));});
            for(int i=0;i<8;i++){var p=get("briefing",owner).path("points");assertEquals(p.path("added").asText(),p.path("balance").asText());}writer.get(20,TimeUnit.SECONDS);
            assertEquals("8",get("briefing",owner).path("points").path("balance").asText());
        }finally{pool.shutdownNow();}
    }
    @Test void unknownDatesBackfillOnlyChangesPeriodAttributionAndOtherTenantIsInvisible() throws Exception {
        String a=patient("甲","13800004101",null,null).path("id").asText();String b=patient("乙","13800004102",a,null).path("id").asText();
        assertEquals(0,get("referral-statistics?start=2026-01-01&end=2026-01-01",owner).path("items").size());
        ok(HttpMethod.PUT,"patients/"+b+"/referrer",owner,form("operationId",op(),"referrerId",a,"referralDate","2026-01-01","historical",true));
        assertEquals("1",get("referral-statistics?start=2026-01-01&end=2026-01-01",owner).path("items").get(0).path("directCount").asText());assertEquals("1",get("referral-statistics",owner).path("items").get(0).path("directCount").asText());
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,2,'OWNER','ACTIVE')");String other=token(1,2,RoleType.OWNER);
        assertEquals(404,call(HttpMethod.GET,"referral-statistics/"+a+"/sources",other,null).getStatusCode().value());assertEquals(0,get("referral-statistics",other).path("items").size());
    }
    @Test void todayShowsCurrentBookingsSeparatelyFromChangesAndNeverAdvancesPlans() throws Exception {
        String p=patient("今日客户","13800004101",null,null).path("id").asText();String today=get("briefing",owner).path("today").asText();
        // Boundary fixtures include an overdue BOOKED row, which is intentionally still current.
        db.update("INSERT INTO clinic_appointment(tenant_id,patient_id,identity_id,starts_at,duration_minutes) VALUES (1,?,3,(?::date+time '00:01') AT TIME ZONE 'Asia/Shanghai',30)",Long.parseLong(p),today);
        db.update("INSERT INTO clinic_appointment(tenant_id,patient_id,identity_id,starts_at,duration_minutes,status) VALUES (1,?,3,(?::date+time '11:00') AT TIME ZONE 'Asia/Shanghai',30,'NO_SHOW')",Long.parseLong(p),today);
        var f=get("briefing",owner);assertEquals("2",f.path("appointmentsCount").asText());assertEquals("BOOKED",f.path("appointments").get(0).path("state").asText(),f.toPrettyString());assertEquals("NO_SHOW",f.path("appointments").get(1).path("state").asText());
        var before=form("id","1","patientId",p,"date",today,"time","00:01");var after=form("id","1","patientId",p,"date",LocalDate.parse(today).plusDays(1).toString(),"time","10:00");
        db.update("UPDATE clinic_appointment SET starts_at=starts_at+interval '1 day' WHERE id=1");
        db.update("INSERT INTO appointment_operation(tenant_id,actor_id,actor_role,operation_id,action,appointment_id,patient_id,payload,result,before_data) VALUES (1,1,'OWNER',?,'RESCHEDULE',1,?,'{}',?::jsonb,?::jsonb)",op(),Long.parseLong(p),after.toString(),before.toString());
        f=get("briefing",owner);assertEquals("1",f.path("appointmentsCount").asText());assertEquals("1",f.path("changesCount").asText());assertEquals("1",f.path("changes").get(0).path("appointmentId").asText());assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM visit_plan"));
    }
    @Test void committedRegisterReferralAndAccessRecoveryRequireOriginalPayloadAndRole() throws Exception {
        var f=form("operationId",op(),"name","旧登记","phone","13800004101");String id=ok(HttpMethod.POST,"patients",owner,f).path("id").asText();
        assertTrue(ok(HttpMethod.POST,"patients/operation-recovery",owner,form("mode","create","patientId",null,"payload",f)).path("matched").asBoolean());
        String ref=patient("推荐人","13800004102",null,null).path("id").asText();var change=form("operationId",op(),"referrerId",ref,"reason","核对");
        ok(HttpMethod.PUT,"patients/"+id+"/referrer",owner,change);assertTrue(ok(HttpMethod.POST,"patients/operation-recovery",owner,form("mode","referral","patientId",id,"payload",change)).path("matched").asBoolean());
        var access=form("operationId",op(),"action","REVOKE","reason","本人暂不使用");ok(HttpMethod.POST,"patients/"+id+"/member-access",owner,access);
        assertTrue(ok(HttpMethod.POST,"patients/operation-recovery",owner,form("mode","access","patientId",id,"payload",access)).path("matched").asBoolean());
        access.put("reason","篡改原因");assertFalse(ok(HttpMethod.POST,"patients/operation-recovery",owner,form("mode","access","patientId",id,"payload",access)).path("matched").asBoolean());
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'FRONTDESK','ACTIVE')");String differentRole=token(1,1,RoleType.FRONTDESK);
        assertFalse(ok(HttpMethod.POST,"patients/operation-recovery",differentRole,form("mode","create","patientId",null,"payload",f)).path("matched").asBoolean());
    }
    @Test void openRequestRemainderIsTheSameReadOnlyTaskEvenWhenBalanceFallsBelowIt(){
        String id=patient("申请客户","13800004101",null,null).path("id").asText();
        ok(HttpMethod.POST,"patients/"+id+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","30","reason","已登记余额"));
        db.update("INSERT INTO point_exchange_request(tenant_id,patient_id,account_id,requested_points,redeemed_points,preferred_method) SELECT 1,?,id,60,20,'WECHAT' FROM point_account WHERE patient_id=?",Long.parseLong(id),Long.parseLong(id));
        var before=db.queryForList("SELECT to_jsonb(t)::text FROM point_exchange_request t");
        var item=get("briefing",owner).path("requests").get(0);assertEquals("1",item.path("id").asText());assertEquals("40",item.path("remaining").asText());assertEquals("30",item.path("balance").asText());assertTrue(item.path("insufficient").asBoolean());
        get("briefing?section=requests",owner);assertEquals(before,db.queryForList("SELECT to_jsonb(t)::text FROM point_exchange_request t"));assertEquals("30",get("briefing",owner).path("points").path("balance").asText());
    }
}
