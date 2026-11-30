package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.http.HttpMethod;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
class FollowupIT extends SmallClinicFixture {
    JsonNode task(String patient,String title){return ok(HttpMethod.POST,"/api/clinic/followups",owner,form("operationId",op(),"patientId",patient,"title",title,"dueDate","2026-11-01"));}
    JsonNode act(String id,String version,String result,Object... fields){var f=form("operationId",op(),"expectedVersion",version,"result",result,"note","本次人工测试记录");for(int i=0;i<fields.length;i+=2)f.set(fields[i].toString(),json.valueToTree(fields[i+1]));return ok(HttpMethod.POST,"/api/clinic/followups/"+id+"/actions",owner,f);}
    @Test void noAnswerAndPostponeKeepOneTaskOtherTasksStayIndependent(){
        var patient=child("测试孩子");String pid=patient.path("id").asText();var a=task(pid,"问候情况");var b=task(pid,"安排下次来诊");String id=a.path("id").asText();
        var saved=act(id,"1","NO_ANSWER");assertEquals("OPEN",saved.path("state").asText());
        saved=act(id,"2","RECONTACT","nextDate","2026-12-20","nextPeriod","AFTERNOON");
        assertEquals("OPEN",saved.path("state").asText());assertEquals("2026-12-20",saved.path("dueDate").asText());assertTrue(saved.path("dueTime").isNull());
        act(id,"3","COMPLETED","close",true);
        assertEquals("OPEN",ok(HttpMethod.GET,"/api/clinic/followups/"+b.path("id").asText(),owner,null).path("state").asText());
        assertEquals(2,db.queryForObject("SELECT count(*) FROM clinic_followup_task",Integer.class));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_appointment",Integer.class));
    }
    @Test void resultReplayAndStaleVersionCannotOverwrite(){
        var a=task(child("测试孩子").path("id").asText(),"测试事项");String path="/api/clinic/followups/"+a.path("id").asText()+"/actions";
        var f=form("operationId",op(),"expectedVersion","1","result","NO_ANSWER","note","电话未接通");var result=ok(HttpMethod.POST,path,owner,f);
        assertEquals(result,ok(HttpMethod.POST,path,owner,f));f.put("operationId",op());assertEquals(409,call(HttpMethod.POST,path,owner,f).getStatusCode().value());
        assertEquals(1,db.queryForObject("SELECT count(*) FROM clinic_followup_action WHERE result_type='NO_ANSWER'",Integer.class));
        assertEquals(404,call(HttpMethod.GET,path.replace("/actions",""),other,null).getStatusCode().value());
        assertTrue(ok(HttpMethod.GET,"/api/clinic/followups?filter=DUE",owner,null).path("items").get(0).path("overdue").asBoolean());
    }
    @Test void failedBookingRollsBackResultAndVersion(){
        var a=task(child("测试孩子").path("id").asText(),"来诊安排");String id=a.path("id").asText();
        var f=form("operationId",op(),"expectedVersion","1","result","BOOKED","close",true);
        f.set("appointment",form("date","2026-12-20","time","10:00","expectedOpeningVersion","1"));
        assertEquals(409,call(HttpMethod.POST,"/api/clinic/followups/"+id+"/actions",owner,f).getStatusCode().value());
        var unchanged=ok(HttpMethod.GET,"/api/clinic/followups/"+id,owner,null);assertEquals("1",unchanged.path("version").asText());assertEquals("OPEN",unchanged.path("state").asText());
        assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_followup_action WHERE result_type='BOOKED'",Integer.class));
    }
    @Test void legacyContactAdapterDoesNotCloseAnotherTask(){
        String pid=child("测试孩子").path("id").asText();var custom=task(pid,"独立事项");
        ok(HttpMethod.PUT,"/api/clinic/patients/"+pid+"/contact",owner,form("operationId",op(),"expectedContactVersion","1","note","保留一般情况","contactDate","2026-11-01"));
        assertEquals(1,db.queryForObject("SELECT count(*) FROM clinic_followup_task WHERE source='LEGACY_CONTACT'",Integer.class));
        ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/contact-process",owner,form("operationId",op(),"expectedContactVersion","2","expectedContactDate","2026-11-01","confirmed",true,"note","仅结束旧约定"));
        assertEquals("OPEN",ok(HttpMethod.GET,"/api/clinic/followups/"+custom.path("id").asText(),owner,null).path("state").asText());
        assertEquals("保留一般情况",ok(HttpMethod.GET,"/api/clinic/patients/"+pid,owner,null).path("note").asText());
    }
    @Test void bookingAndResultCommitTogetherAndReplayCreatesOneAppointment(){
        var a=task(child("测试孩子").path("id").asText(),"安排来诊");
        var opening=form("operationId",op(),"expectedVersion",ok(HttpMethod.GET,"/api/clinic/opening",owner,null).path("version"),"durationMinutes","30");
        var weekly=opening.putArray("weekly");for(int i=0;i<7;i++)weekly.addArray().addObject().put("start","09:00").put("end","18:00");opening.putArray("closedDates");var hours=ok(HttpMethod.POST,"/api/clinic/opening",owner,opening);
        var f=form("operationId",op(),"expectedVersion","1","result","BOOKED","close",true);f.set("appointment",form("date",java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).plusDays(3).toString(),"time","10:00","expectedOpeningVersion",hours.path("version").asText()));
        String path="/api/clinic/followups/"+a.path("id").asText()+"/actions";var saved=ok(HttpMethod.POST,path,owner,f);assertEquals("DONE",saved.path("state").asText());assertTrue(saved.path("appointmentId").isTextual());assertEquals(saved,ok(HttpMethod.POST,path,owner,f));
        assertEquals(1,db.queryForObject("SELECT count(*) FROM clinic_appointment",Integer.class));assertEquals(1,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));
    }
    @Test void twoDoctorsCannotSilentlyOverwriteEachOther() throws Exception {
        exec("INSERT INTO identity(phone,status) VALUES ('13800009102','ACTIVE')");exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (3,1,'FRONTDESK','ACTIVE')");
        String doctor=sessions.issue(new com.loopbase.kernel.identity.service.SessionService.IssueSpec(3L,com.loopbase.kernel.identity.domain.SessionKind.TENANT,false,1L,com.loopbase.kernel.identity.domain.RoleType.FRONTDESK,0L,0L,com.loopbase.kernel.identity.domain.SessionChannel.MINIAPP,"followup-doctor")).token();
        var a=task(child("测试孩子").path("id").asText(),"并发结果");String path="/api/clinic/followups/"+a.path("id").asText()+"/actions";var pool=java.util.concurrent.Executors.newFixedThreadPool(2);var gate=new java.util.concurrent.CountDownLatch(1);
        try{var first=pool.submit(()->{gate.await();return call(HttpMethod.POST,path,owner,form("operationId",op(),"expectedVersion","1","result","NO_ANSWER")).getStatusCode().value();});var second=pool.submit(()->{gate.await();return call(HttpMethod.POST,path,doctor,form("operationId",op(),"expectedVersion","1","result","COMMUNICATED")).getStatusCode().value();});gate.countDown();assertEquals(java.util.Set.of(200,409),new java.util.HashSet<>(java.util.List.of(first.get(15,java.util.concurrent.TimeUnit.SECONDS),second.get(15,java.util.concurrent.TimeUnit.SECONDS))));assertEquals(1,db.queryForObject("SELECT count(*) FROM clinic_followup_action WHERE result_type<>'CREATE'",Integer.class));}finally{pool.shutdownNow();}
    }
    @Test void expiryAtFinalSaveBarrierRollsBackTaskAndAction() throws Exception {
        String pid=child("测试孩子").path("id").asText();exec("CREATE FUNCTION followup_expire() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN UPDATE session SET expires_at=clock_timestamp()-interval '1 second'; RETURN NEW; END $$");exec("CREATE TRIGGER followup_expire AFTER INSERT ON clinic_followup_action FOR EACH ROW EXECUTE FUNCTION followup_expire()");
        try{assertEquals(401,call(HttpMethod.POST,"/api/clinic/followups",owner,form("operationId",op(),"patientId",pid,"title","不应保存")).getStatusCode().value());assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_followup_task",Integer.class));assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_followup_action",Integer.class));}finally{exec("DROP TRIGGER followup_expire ON clinic_followup_action");exec("DROP FUNCTION followup_expire()");}
    }
    @Test void migrationOnlyConvertsCurrentOutstandingDateAndDoesNotInventContactResults() throws Exception {
        var old=org.flywaydb.core.Flyway.configure().dataSource(JDBC_URL,DB_USER,DB_PASSWORD).target("14").cleanDisabled(false).load();old.clean();old.migrate();
        try{clinic();exec("INSERT INTO clinic_patient(tenant_id,name,registered_phone,created_by,created_role,contact_date,contact_version) VALUES (1,'有待办','',1,'OWNER','2026-11-01',5),(1,'无待办','',1,'OWNER',NULL,2)");assertEquals(migrationCount()-14,FLYWAY.migrate().migrationsExecuted);assertEquals(java.util.List.of("LEGACY_CONTACT:5:OPEN"),queryStrings("SELECT source||':'||source_version||':'||state FROM clinic_followup_task"));assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_followup_action",Integer.class));assertEquals(0,FLYWAY.migrate().migrationsExecuted);}finally{FLYWAY.migrate();}
    }
}
