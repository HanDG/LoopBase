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

@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase","spring.datasource.password=loopbase","loopbase.notifications.mode=fake"})
abstract class SmallClinicFixture extends AbstractPostgresIT {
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
    ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body){var h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);return rest.exchange(path,method,new HttpEntity<>(body,h),JsonNode.class);}
    JsonNode ok(HttpMethod method,String path,String token,Object body){var r=call(method,path,token,body);assertEquals(200,r.getStatusCode().value(),String.valueOf(r.getBody()));return r.getBody();}
    JsonNode child(String name){return ok(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name",name,"contactName","测试母亲","contactPhone","13900009111","relationship","PARENT"));}
}
