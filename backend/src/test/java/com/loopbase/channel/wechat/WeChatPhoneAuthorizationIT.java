package com.loopbase.channel.wechat;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.platform.LoopBaseApplication;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
@SpringBootTest(classes=LoopBaseApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test","spring.datasource.username=loopbase",
 "spring.datasource.password=loopbase","loopbase.member.fake-enabled=true","loopbase.member.application-id=wp22-local",
 "loopbase.member.scenes.clinic-a=1"})
class WeChatPhoneAuthorizationIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @org.springframework.boot.test.web.server.LocalServerPort int port;
    @SpyBean LocalMemberPhoneAuthorization local;
    @org.junit.jupiter.api.BeforeEach void disableTestClientRetries() {
        rest.getRestTemplate().setRequestFactory(new org.springframework.http.client.HttpComponentsClientHttpRequestFactory(
            org.apache.hc.client5.http.impl.classic.HttpClients.custom().disableAutomaticRetries().build()));
    }
    @Test void actualAdapterMapsFailuresAndSuccessfulReplayBeforeOutbound() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('测试诊所','CLINIC','ACTIVE')");
        var calls=new AtomicInteger();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/sns/jscode2session",e->{calls.incrementAndGet();reply(e,"{\"openid\":\"test-openid\"}");});
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"test-token\",\"expires_in\":7200}"));
        server.createContext("/wxa/business/getuserphonenumber",e->reply(e,"{\"phone_info\":{\"purePhoneNumber\":\"13800002001\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"wp22-local\",\"timestamp\":"+java.time.Instant.now().getEpochSecond()+"}}}"));
        server.start();
        try {
            var p=new WeChatPhoneAuthorization("wp22-local","test-secret","http://127.0.0.1:"+server.getAddress().getPort(),Clock.systemUTC());
            doAnswer(inv->{assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());return p.exchange(inv.getArgument(0),inv.getArgument(1));}).when(local).exchange(anyString(),anyString());
            var body=Map.of("operationId","real-adapter-0001","scene","clinic-a","loginCode","login","phoneAuthorizationCode","phone");
            var success=rest.postForEntity("/api/member/authorize",body,JsonNode.class);
            assertEquals(200,success.getStatusCode().value());
            assertEquals("WECHAT",success.getBody().path("verificationSource").asText());
            assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM member_authorization WHERE source='WECHAT'"));
            var replay=rest.postForEntity("/api/member/authorize",body,JsonNode.class);
            assertEquals(409,replay.getStatusCode().value());assertEquals("operation_completed_reauthenticate",replay.getBody().path("error").asText());
            assertEquals(1,calls.get());
            for(var changed:java.util.List.of(
                    Map.of("operationId","real-adapter-0001","scene","clinic-a","loginCode","other-login","phoneAuthorizationCode","phone"),
                    Map.of("operationId","real-adapter-0001","scene","clinic-a","loginCode","login","phoneAuthorizationCode","other-phone"))) {
                var conflict=rest.postForEntity("/api/member/authorize",changed,JsonNode.class);
                assertEquals(409,conflict.getStatusCode().value());
                assertEquals("operation_conflict",conflict.getBody().path("error").asText());
                assertEquals(1,calls.get());
            }
            assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM member_operation"));
            assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM session"));
            var reused=rest.postForEntity("/api/member/authorize",Map.of("operationId","real-adapter-0003","scene","clinic-a","loginCode","login","phoneAuthorizationCode","phone"),JsonNode.class);
            assertEquals(409,reused.getStatusCode().value());assertEquals(2,calls.get());
            server.stop(0);
            var failure=rest.postForEntity("/api/member/authorize",Map.of("operationId","real-adapter-0002","scene","clinic-a","loginCode","new-login","phoneAuthorizationCode","new-phone"),JsonNode.class);
            assertEquals(503,failure.getStatusCode().value());assertEquals("authorization_unknown",failure.getBody().path("error").asText());
        } finally {server.stop(0);}
    }
    @Test void failedUpstreamWritesNothingAndNewMaterialsCanSucceed() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('测试诊所','CLINIC','ACTIVE')");
        var phones=new AtomicInteger();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/sns/jscode2session",e->reply(e,"{\"openid\":\"test-openid\"}"));
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"test-token\",\"expires_in\":7200}"));
        server.createContext("/wxa/business/getuserphonenumber",e->reply(e,phones.incrementAndGet()==1
            ? "{\"errcode\":45011,\"errmsg\":\"SECRET_marker_831 TOKEN_marker_831 OPENID_marker_831 13898765432 https://malicious.example/path\"}" : "{\"phone_info\":{\"purePhoneNumber\":\"13800002001\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"wp22-local\",\"timestamp\":"+java.time.Instant.now().getEpochSecond()+"}}}"));
        server.start();
        try {
            var p=new WeChatPhoneAuthorization("wp22-local","test-secret","http://127.0.0.1:"+server.getAddress().getPort(),Clock.systemUTC());
            doAnswer(inv->p.exchange(inv.getArgument(0),inv.getArgument(1))).when(local).exchange(anyString(),anyString());
            var first=rest.postForEntity("/api/member/authorize",Map.of("operationId","failed-attempt-0001","scene","clinic-a","loginCode","login1","phoneAuthorizationCode","phone1"),JsonNode.class);
            assertEquals(503,first.getStatusCode().value());assertEquals(1,phones.get());
            for(String marker:java.util.List.of("SECRET_marker_831","TOKEN_marker_831","OPENID_marker_831","13898765432","malicious.example"))
                assertFalse(first.getBody().toString().contains(marker));
            assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_operation"));
            assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM identity"));
            var next=rest.postForEntity("/api/member/authorize",Map.of("operationId","new-attempt-000002","scene","clinic-a","loginCode","login2","phoneAuthorizationCode","phone2"),JsonNode.class);
            assertEquals(200,next.getStatusCode().value());assertEquals(2,phones.get());
            assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM member_operation"));
        } finally {server.stop(0);}
    }
    @Test void kernelRejectsStaleAndFutureVerifiedValues() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('测试诊所','CLINIC','ACTIVE')");
        var times=java.util.List.of(java.time.OffsetDateTime.now().minusMinutes(6),java.time.OffsetDateTime.now().plusMinutes(2));
        for(int i=0;i<times.size();i++) {
            var time=times.get(i);
            doReturn(new com.loopbase.kernel.identity.port.MemberPhoneAuthorization.Verified("wp22-local","test-openid","13800002001",time,"WECHAT"))
                .when(local).exchange(anyString(),anyString());
            var result=rest.postForEntity("/api/member/authorize",Map.of("operationId","time-check-00000"+i,"scene","clinic-a","loginCode","login"+i,"phoneAuthorizationCode","phone"+i),JsonNode.class);
            assertEquals(401,result.getStatusCode().value());
            assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM identity"));
            assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_operation"));
        }
    }
    @Test void committedRequestWithClientDisconnectCanBeReconciled() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('测试诊所','CLINIC','ACTIVE')");
        var logins=new AtomicInteger();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/sns/jscode2session",e->{logins.incrementAndGet();reply(e,"{\"openid\":\"test-openid\"}");});
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"test-token\",\"expires_in\":7200}"));
        server.createContext("/wxa/business/getuserphonenumber",e->reply(e,"{\"phone_info\":{\"purePhoneNumber\":\"13800002001\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"wp22-local\",\"timestamp\":"+java.time.Instant.now().getEpochSecond()+"}}}"));
        server.start();
        try {
            var p=new WeChatPhoneAuthorization("wp22-local","test-secret","http://127.0.0.1:"+server.getAddress().getPort(),Clock.systemUTC());
            doAnswer(inv->p.exchange(inv.getArgument(0),inv.getArgument(1))).when(local).exchange(anyString(),anyString());
            var form=Map.of("operationId","disconnect-00001","scene","clinic-a","loginCode","login","phoneAuthorizationCode","phone");
            byte[] body=new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(form);
            try(var socket=new java.net.Socket("127.0.0.1",port)) {
                var out=socket.getOutputStream();
                out.write(("POST /api/member/authorize HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                out.write(body);out.flush();socket.shutdownOutput();
            }
            long until=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(8);
            while(queryStrings("SELECT count(*) FROM member_operation").equals(java.util.List.of("0")) && System.nanoTime()<until) Thread.sleep(50);
            assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM member_operation"));
            assertEquals(1,logins.get());
            var replay=rest.postForEntity("/api/member/authorize",form,JsonNode.class);
            assertEquals(409,replay.getStatusCode().value());
            assertEquals("operation_completed_reauthenticate",replay.getBody().path("error").asText());
            assertEquals(1,logins.get());
        } finally {server.stop(0);}
    }
    private static void reply(com.sun.net.httpserver.HttpExchange e,String value) throws java.io.IOException {
        byte[] data=value.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(200,data.length);
        try(var out=e.getResponseBody()){out.write(data);}
    }
}
