package com.loopbase.channel.wechat;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.platform.LoopBaseApplication;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase",
 "spring.datasource.password=loopbase","loopbase.member.fake-enabled=false",
 "loopbase.member.phone-authorization-enabled=false","loopbase.member.application-id=wp22-local",
 "loopbase.member.scenes.clinic-a=1"})
class PhoneAuthorizationDisabledIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired org.springframework.context.ApplicationContext context;
    @SpyBean LocalMemberPhoneAuthorization local;
    @Test void disabledAuthorizationReturnsUnavailableWithoutWrites() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('测试诊所','CLINIC','ACTIVE')");
        rest.getRestTemplate().setRequestFactory(new org.springframework.http.client.HttpComponentsClientHttpRequestFactory(
            org.apache.hc.client5.http.impl.classic.HttpClients.custom().disableAutomaticRetries().build()));
        var result=rest.postForEntity("/api/member/authorize",Map.of("operationId","disabled-test-001","scene","clinic-a","loginCode","login","phoneAuthorizationCode","phone"),JsonNode.class);
        assertEquals(503,result.getStatusCode().value());
        assertEquals("authorization_unavailable",result.getBody().path("error").asText());
        assertTrue(context.getBeansOfType(WeChatPhoneAuthorization.class).isEmpty());
        verify(local,times(1)).exchange("login","phone");
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM identity"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM wechat_credential"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_authorization"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_operation"));
    }
    @Test void fakeVerifiedIsRejectedWhenFakeIsDisabled() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('测试诊所','CLINIC','ACTIVE')");
        doReturn(new com.loopbase.kernel.identity.port.MemberPhoneAuthorization.Verified(
            "wp22-local","test-openid","13800002001",java.time.OffsetDateTime.now(),"FAKE"))
            .when(local).exchange(anyString(),anyString());
        var result=rest.postForEntity("/api/member/authorize",Map.of("operationId","fake-source-test-01",
            "scene","clinic-a","loginCode","login","phoneAuthorizationCode","phone"),JsonNode.class);
        assertEquals(401,result.getStatusCode().value());
        verify(local,times(1)).exchange("login","phone");
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM identity"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM wechat_credential"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_authorization"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_operation"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM session"));
    }
}
