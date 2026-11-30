package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import org.springframework.jdbc.core.JdbcTemplate;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase","loopbase.notifications.mode=fake"})
class FamilyContactIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired SessionService sessions;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    String owner,other;
    @BeforeEach void clinic() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('家庭测试诊所','CLINIC','ACTIVE'),('其他诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800009100','ACTIVE'),('13800009101','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,2,'OWNER','ACTIVE')");
        owner=token(1,1);other=token(2,2);
    }
    String token(long identity,long tenant){return sessions.issue(new SessionService.IssueSpec(identity,SessionKind.TENANT,false,tenant,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,"family-test")).token();}
    ObjectNode form(Object... fields){var f=json.createObjectNode();for(int i=0;i<fields.length;i+=2)f.set(fields[i].toString(),json.valueToTree(fields[i+1]));return f;}
    String op(){return UUID.randomUUID().toString();}
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body){var h=new HttpHeaders();h.setBearerAuth(token);return rest.exchange(path,method,new HttpEntity<>(body,h),JsonNode.class);}
    JsonNode ok(HttpMethod method,String path,String token,Object body){var r=call(method,path,token,body);assertEquals(200,r.getStatusCode().value(),String.valueOf(r.getBody()));return r.getBody();}
    JsonNode child(String name){return ok(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name",name,"contactName","测试母亲","contactPhone","13900009111","relationship","PARENT"));}
    @Test void sharedContactDoesNotCreateLoginIdentitiesAndRegistrationReplays(){
        var f=form("operationId",op(),"recordOnly",true,"name","测试孩子甲","contactName","测试母亲","contactPhone","13900009111","relationship","PARENT");
        var a=ok(HttpMethod.POST,"/api/clinic/patients",owner,f);
        assertTrue(a.path("identityId").isNull());assertEquals(a,ok(HttpMethod.POST,"/api/clinic/patients",owner,f));
        String contact=a.path("contacts").get(0).path("id").asText();
        var b=ok(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name","测试孩子乙","contactId",contact,"relationship","PARENT"));
        assertNotEquals(a.path("id"),b.path("id"));assertEquals(2,db.queryForObject("SELECT count(*) FROM identity",Integer.class));
        assertEquals(1,db.queryForObject("SELECT count(*) FROM clinic_contact",Integer.class));
        var found=ok(HttpMethod.GET,"/api/clinic/patients?query=13900009111",owner,null);
        assertEquals(2,found.path("patients").size());
        assertEquals(404,call(HttpMethod.POST,"/api/clinic/patients",other,form("operationId",op(),"recordOnly",true,"name","跨店孩子","contactId",contact,"relationship","PARENT")).getStatusCode().value());
        assertEquals(2,db.queryForObject("SELECT count(*) FROM clinic_patient",Integer.class));
    }
    @Test void nameOnlyRecordSupportsNotesAndDoesNotInventIdentity(){
        var a=ok(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name","无手机老人"));
        assertTrue(a.path("identityId").isNull());assertEquals(0,a.path("contacts").size());
        var saved=ok(HttpMethod.PUT,"/api/clinic/patients/"+a.path("id").asText()+"/contact",owner,form("operationId",op(),"expectedContactVersion","1","note","家属稍后提供电话","contactDate","2026-12-20"));
        assertEquals("家属稍后提供电话",saved.path("note").asText());
        assertEquals("UNASSOCIATED",ok(HttpMethod.GET,"/api/clinic/patients/"+a.path("id").asText()+"/member-access",owner,null).path("status").asText());
    }
    @Test void sharedEditNeedsAcknowledgementAndVersionUnlinkPreservesOtherPatient(){
        var a=child("测试孩子甲");String pid=a.path("id").asText(),cid=a.path("contacts").get(0).path("id").asText();
        var b=ok(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name","测试孩子乙","contactId",cid,"relationship","PARENT"));
        var f=form("operationId",op(),"expectedVersion","1","name","测试母亲","phone","13900009112","preference","DO_NOT_CONTACT");
        String path="/api/clinic/contacts/"+cid;
        assertEquals(409,call(HttpMethod.PUT,path,owner,f).getStatusCode().value());f.put("confirmedSharedChange",true);
        var saved=ok(HttpMethod.PUT,path,owner,f);assertEquals("2",saved.path("version").asText());assertEquals(saved,ok(HttpMethod.PUT,path,owner,f));
        f.put("operationId",op());assertEquals(409,call(HttpMethod.PUT,path,owner,f).getStatusCode().value());
        assertEquals(2,ok(HttpMethod.GET,"/api/clinic/patients?query=13900009112",owner,null).path("patients").size());
        ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/contacts/"+cid+"/unlink",owner,form("operationId",op(),"expectedVersion","1"));
        assertEquals(0,ok(HttpMethod.GET,"/api/clinic/patients/"+pid,owner,null).path("contacts").size());
        assertEquals(1,ok(HttpMethod.GET,"/api/clinic/patients/"+b.path("id").asText(),owner,null).path("contacts").size());
        assertEquals("13800009100",db.queryForObject("SELECT phone FROM identity WHERE id=1",String.class));
    }
    @Test void invalidContactRollsBackWholeRegistration(){
        var r=call(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name","测试孩子","contactName","测试家属","contactPhone","wrong","relationship","PARENT"));
        assertEquals(400,r.getStatusCode().value());assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_patient",Integer.class));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM patient_operation",Integer.class));
    }
    @Test void childCanBookPlanAndKeepSeparateLedgerWithoutRecipient(){
        var a=child("测试孩子甲");var b=child("测试孩子乙");String pid=a.path("id").asText();
        var opening=form("operationId",op(),"expectedVersion",ok(HttpMethod.GET,"/api/clinic/opening",owner,null).path("version"),"durationMinutes","30");
        var weekly=opening.putArray("weekly");for(int i=0;i<7;i++)weekly.addArray().addObject().put("start","09:00").put("end","18:00");opening.putArray("closedDates");
        var hours=ok(HttpMethod.POST,"/api/clinic/opening",owner,opening);
        String date=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).plusDays(3).toString();
        var appointment=ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/appointments",owner,form("operationId",op(),"date",date,"time","10:00","expectedOpeningVersion",hours.path("version").asText()));
        assertEquals("BOOKED",appointment.path("state").asText());
        var plan=form("operationId",op(),"title","测试后续安排");plan.putArray("steps").addObject().put("title","复核").put("days","0").put("durationMinutes","30");
        assertEquals("测试后续安排",ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/plans",owner,plan).path("title").asText());
        ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","10","reason","人工测试奖励"));
        assertEquals("10",db.queryForObject("SELECT balance::text FROM point_account WHERE patient_id=?",String.class,Long.parseLong(pid)));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM point_account WHERE patient_id=?",Integer.class,Long.parseLong(b.path("id").asText())));
        assertEquals(2,db.queryForObject("SELECT count(*) FROM business_notice WHERE state='BLOCKED' AND block_reason='NO_ELIGIBLE_RECIPIENT' AND needs_contact AND recipient_identity_id IS NULL",Integer.class));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM notice_attempt",Integer.class));
    }
    @Test void nullableIdentityCannotBypassTenantForeignKey() throws Exception {
        var a=child("测试孩子");var error=assertThrows(java.sql.SQLException.class,()->exec("INSERT INTO visit_plan(tenant_id,patient_id,identity_id,title) VALUES (2,"+a.path("id").asText()+",NULL,'跨店计划')"));
        assertEquals("23503",error.getSQLState());
    }
}
