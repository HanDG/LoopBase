package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled", matches="true")
@SpringBootTest(classes=LoopBaseApplication.class, webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase"})
class AiSummaryIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired SessionService sessions;
    @Autowired ObjectMapper json;
    String owner,dentist;
    @BeforeEach void clinic() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('虚构诊所','CLINIC','ACTIVE')");
        exec("INSERT INTO identity(phone,status) VALUES ('13800004200','ACTIVE'),('13800004209','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE')");
        owner=token(1,RoleType.OWNER);dentist=token(2,RoleType.FRONTDESK);
    }
    String token(long actor,RoleType role){return sessions.issue(new SessionService.IssueSpec(actor,SessionKind.TENANT,false,1L,role,0L,0L,SessionChannel.MINIAPP,"wp42-"+UUID.randomUUID())).token();}
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body){var h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);return rest.exchange("/api/clinic/"+path,method,new HttpEntity<>(body,h),JsonNode.class);}
    JsonNode get(String path,String token){var r=call(HttpMethod.GET,path,token,null);assertEquals(200,r.getStatusCode().value());assertTrue(r.getHeaders().getCacheControl().contains("no-store"));return r.getBody();}
    @Test void realDatabaseSummaryIsExplicitlyUnavailableWithoutChangingFacts() throws Exception {
        var f=json.createObjectNode().put("operationId",UUID.randomUUID().toString()).put("name","人工虚构客户").put("phone","13800004201").put("note","先了解价格，回去考虑");
        var r=call(HttpMethod.POST,"patients",owner,f);assertEquals(200,r.getStatusCode().value());String id=r.getBody().path("id").asText();
        var status=get("patients/"+id+"/summary",owner);assertEquals("UNAVAILABLE",status.path("state").asText());assertEquals("PRIVACY",status.path("reason").asText());assertTrue(status.path("sourceHash").asText().matches("[a-f0-9]{64}"));
        assertEquals("PRIVACY",get("briefing/interpretation",owner).path("reason").asText());
        assertEquals(403,call(HttpMethod.GET,"briefing/interpretation",dentist,null).getStatusCode().value());
        assertEquals("PRIVACY",get("patients/"+id+"/summary",dentist).path("reason").asText());
        assertEquals("先了解价格，回去考虑",get("patients/"+id,owner).path("note").asText());
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM patient_history"));
    }
    @Test void protectedQueriesAndInputCannotSelectAnotherTenantOrSyntheticOrigin(){
        assertEquals(401,call(HttpMethod.GET,"briefing/interpretation",null,null).getStatusCode().value());
        for(String path:java.util.List.of("briefing/interpretation?tenantId=2","patients/01/summary","patients/9223372036854775808/summary","patients/1/summary?origin=SYNTHETIC_FIXTURE","briefing/interpretation-operations/x"))assertEquals(400,call(HttpMethod.GET,path,owner,null).getStatusCode().value(),path);
        assertEquals(404,call(HttpMethod.GET,"patients/999/summary",owner,null).getStatusCode().value());
        assertTrue(call(HttpMethod.GET,"briefing/interpretation",token(1,RoleType.MEMBER),null).getStatusCode().is4xxClientError());
    }
    @Test void sourceVersionMustMatchEvenWhenPrivacyPreventsTheCall() throws Exception {
        var f=json.createObjectNode().put("operationId",UUID.randomUUID().toString()).put("name","人工原话").put("phone","13800004201").put("note","尚未决定");
        String id=call(HttpMethod.POST,"patients",owner,f).getBody().path("id").asText();
        var before=get("patients/"+id+"/summary",owner);assertEquals(before.path("sourceHash"),get("patients/"+id+"/summary",owner).path("sourceHash"));
        var body=json.createObjectNode().put("operationId",UUID.randomUUID().toString()).put("expectedSourceHash",before.path("sourceHash").asText());
        assertEquals("PRIVACY",call(HttpMethod.POST,"patients/"+id+"/summary",owner,body).getBody().path("reason").asText());
        var edit=json.createObjectNode().put("operationId",UUID.randomUUID().toString()).put("expectedContactVersion","1").put("note","未接通，稍后联系");
        assertEquals(200,call(HttpMethod.PUT,"patients/"+id+"/contact",owner,edit).getStatusCode().value());
        assertEquals(409,call(HttpMethod.POST,"patients/"+id+"/summary",owner,body).getStatusCode().value());
        body.put("origin","SYNTHETIC_FIXTURE");assertEquals(400,call(HttpMethod.POST,"patients/"+id+"/summary",owner,body).getStatusCode().value());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM clinic_ai_interpretation"));
    }
}
