package com.loopbase.channel.wechat;

import com.loopbase.kernel.identity.service.MemberAccessException;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.*;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class WeChatPhoneAuthorizationTest {
    private static final long NOW=1800000000L;
    @Test void upstreamServerErrorIsSafeAndNotRetried() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var calls=new AtomicInteger();
        server.createContext("/sns/jscode2session",e->{
            calls.incrementAndGet();
            byte[] data="SECRET_marker CODE_marker https://malicious.example/".getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(503,data.length);
            try(var out=e.getResponseBody()){out.write(data);}
        });
        server.start();
        try {
            var error=assertThrows(MemberAccessException.class,()->provider(server).exchange("CODE_marker","phone"));
            assertEquals(503,error.status());assertEquals("authorization_unknown",error.code());
            assertEquals(1,calls.get());assertNull(error.getCause());
            for(String marker:java.util.List.of("SECRET_marker","CODE_marker","malicious.example","127.0.0.1"))
                assertFalse(error.toString().contains(marker));
        } finally {server.stop(0);}
    }
    @Test void validatesPairAndCachesTokenWithoutReplayingRejectedPhoneCode() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var login=new AtomicInteger(); var tokens=new AtomicInteger(); var phones=new AtomicInteger();
        server.createContext("/sns/jscode2session",e->{login.incrementAndGet(); reply(e,"{\"openid\":\"test-openid\"}");});
        server.createContext("/cgi-bin/stable_token",e->{
            tokens.incrementAndGet();
            String body=new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            assertEquals("POST",e.getRequestMethod()); assertFalse(body.contains("force_refresh")); reply(e,"{\"access_token\":\"test-token\",\"expires_in\":7200}");
        });
        server.createContext("/wxa/business/getuserphonenumber",e->{
            int count=phones.incrementAndGet(); String body=new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            assertTrue(body.contains("\"openid\":\"test-openid\""));
            reply(e,count==2?"{\"errcode\":42001}":"{\"phone_info\":{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":"+NOW+"}}}");
        });
        server.start();
        try {
            var p=provider(server);
            var verified=p.exchange("login1","phone1");
            assertEquals("WECHAT",verified.source()); assertEquals(Instant.ofEpochSecond(NOW),verified.verifiedAt().toInstant());
            assertThrows(MemberAccessException.class,()->p.exchange("login2","phone2"));
            assertEquals(2,phones.get()); assertEquals(1,tokens.get());
            p.exchange("login3","phone3");
            assertEquals(3,login.get()); assertEquals(2,tokens.get()); assertEquals(3,phones.get());
        } finally { server.stop(0); }
    }
    @Test void rejectsSlowBodyWithinTotalDeadline() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var disconnected=new CountDownLatch(1);
        server.createContext("/sns/jscode2session",e->{
            e.sendResponseHeaders(200,0);
            try { for(int i=0;i<10;i++) {e.getResponseBody().write(' ');e.getResponseBody().flush();Thread.sleep(1000);} }
            catch(Exception ignored) {disconnected.countDown();} finally {e.close();}
        });
        server.start();
        try {
            long start=System.nanoTime();
            var error=assertThrows(MemberAccessException.class,()->provider(server).exchange("secret-login","secret-phone"));
            assertTrue((System.nanoTime()-start)/1_000_000 < 6500);
            assertEquals("authorization_unknown",error.code());
            assertNull(error.getCause()); assertFalse(error.toString().contains("secret"));
            assertTrue(disconnected.await(3,TimeUnit.SECONDS));
        } finally { server.stop(0); }
    }
    @ParameterizedTest
    @ValueSource(strings={
        "{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":1799999699}}",
        "{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":1800000031}}",
        "{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":1800000000.0}}",
        "{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":999999999999999999999999}}",
        "{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":1800000000000}}",
        "{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\"}}",
        "{\"purePhoneNumber\":\"13800000000\",\"countryCode\":86,\"watermark\":{\"appid\":\"app\",\"timestamp\":1800000000}}",
        "{\"purePhoneNumber\":\"１３８００００００００\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":1800000000}}",
        "{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"other\",\"timestamp\":1800000000}}"
    })
    void rejectsMalformedPhoneData(String info) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/sns/jscode2session",e->reply(e,"{\"openid\":\"openid\"}"));
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"token\",\"expires_in\":7200}"));
        server.createContext("/wxa/business/getuserphonenumber",e->reply(e,"{\"phone_info\":"+info+"}"));
        server.start();
        try { assertThrows(MemberAccessException.class,()->provider(server).exchange("login","phone")); }
        finally {server.stop(0);}
    }
    @ParameterizedTest @ValueSource(longs={1799999700L,1800000030L})
    void acceptsTimestampBoundaries(long timestamp) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/sns/jscode2session",e->reply(e,"{\"openid\":\"openid\"}"));
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"token\",\"expires_in\":7200}"));
        server.createContext("/wxa/business/getuserphonenumber",e->reply(e,"{\"phone_info\":{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":"+timestamp+"}}}"));
        server.start();
        try { assertEquals("WECHAT",provider(server).exchange("login","phone").source()); }
        finally {server.stop(0);}
    }
    @Test void redirectAndOversizedResponseAreRejectedWithoutFollowing() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var redirected=new AtomicInteger();
        server.createContext("/sns/jscode2session",e->{e.getResponseHeaders().add("Location","/elsewhere");e.sendResponseHeaders(302,-1);e.close();});
        server.createContext("/elsewhere",e->{redirected.incrementAndGet();reply(e,"{}");});
        server.start();
        try { assertThrows(MemberAccessException.class,()->provider(server).exchange("login","phone")); assertEquals(0,redirected.get()); }
        finally {server.stop(0);}
        var oversized=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        oversized.createContext("/sns/jscode2session",e->reply(e," ".repeat(65537)));
        oversized.start();
        try { assertThrows(MemberAccessException.class,()->provider(oversized).exchange("login","phone")); }
        finally {oversized.stop(0);}
    }
    @Test void resetIsNotRetried() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var count=new AtomicInteger();
        server.createContext("/sns/jscode2session",e->{count.incrementAndGet();e.close();});
        server.start();
        try { assertThrows(MemberAccessException.class,()->provider(server).exchange("login","phone")); assertEquals(1,count.get()); }
        finally {server.stop(0);}
    }
    @Test void tokenCacheRefreshConcurrencyFailureAndLateInvalidation() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var count=new AtomicInteger();
        String longToken="x".repeat(600);
        server.createContext("/cgi-bin/stable_token",e->{
            int n=count.incrementAndGet();
            if(n==1) reply(e,"{\"errcode\":45011}");
            else reply(e,"{\"access_token\":\""+(n==2?longToken:"token"+n)+"\",\"expires_in\":120}");
        });
        server.start();
        var pool=Executors.newFixedThreadPool(8);
        try {
            var p=provider(server);
            assertThrows(MemberAccessException.class,p::token);
            var start=new CountDownLatch(1); var calls=new ArrayList<Future<String>>();
            for(int i=0;i<8;i++) calls.add(pool.submit(()->{start.await();return p.token();}));
            start.countDown();
            for(var f:calls) assertEquals(longToken,f.get(5,TimeUnit.SECONDS));
            assertEquals(2,count.get());
            p.invalidate(longToken); assertEquals("token3",p.token());
            p.invalidate(longToken); assertEquals("token3",p.token()); assertEquals(3,count.get());
            assertEquals("token4",provider(server).token()); // restart/new instance has no token
            assertEquals(4,count.get());
        } finally {pool.shutdownNow();server.stop(0);}
    }
    @Test void tokenExpiresConservatively() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var count=new AtomicInteger(); var now=new java.util.concurrent.atomic.AtomicLong(NOW);
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"t"+count.incrementAndGet()+"\",\"expires_in\":120}"));
        server.start();
        Clock changing=new Clock() {
            public java.time.ZoneId getZone(){return ZoneOffset.UTC;}
            public Clock withZone(java.time.ZoneId zone){return this;}
            public Instant instant(){return Instant.ofEpochSecond(now.get());}
        };
        try {
            var p=new WeChatPhoneAuthorization("app","secret","http://127.0.0.1:"+server.getAddress().getPort(),changing);
            assertEquals("t1",p.token());now.addAndGet(59);assertEquals("t1",p.token());
            now.incrementAndGet();assertEquals("t2",p.token());
        } finally {server.stop(0);}
    }
    @ParameterizedTest @ValueSource(ints={40001,40014,42001})
    void tokenErrorInvalidatesWithoutReplayingPhoneCode(int code) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var tokens=new AtomicInteger(); var phones=new AtomicInteger();
        server.createContext("/sns/jscode2session",e->reply(e,"{\"openid\":\"openid\"}"));
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"t"+tokens.incrementAndGet()+"\",\"expires_in\":7200}"));
        server.createContext("/wxa/business/getuserphonenumber",e->{phones.incrementAndGet();reply(e,"{\"errcode\":"+code+"}");});
        server.start();
        try {
            var p=provider(server);
            assertThrows(MemberAccessException.class,()->p.exchange("one","one"));
            assertEquals(1,phones.get());assertEquals(1,tokens.get());
            assertThrows(MemberAccessException.class,()->p.exchange("two","two"));
            assertEquals(2,phones.get());assertEquals(2,tokens.get());
        } finally {server.stop(0);}
    }
    @Test void appInstancesDoNotShareTokensAndIpFailureIsClassified() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var count=new AtomicInteger();
        server.createContext("/cgi-bin/stable_token",e->{
            String body=new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            count.incrementAndGet();
            reply(e,body.contains("other")?"{\"errcode\":40164,\"errmsg\":\"secret-body\"}":"{\"access_token\":\"token\",\"expires_in\":7200}");
        });
        server.start();
        try {
            var first=provider(server);assertEquals("token",first.token());assertEquals("token",first.token());
            var second=new WeChatPhoneAuthorization("other","secret","http://127.0.0.1:"+server.getAddress().getPort(),Clock.systemUTC());
            var error=assertThrows(MemberAccessException.class,second::token);
            assertEquals("authorization_unavailable",error.code());assertNull(error.getCause());
            assertFalse(error.toString().contains("secret-body"));assertEquals(2,count.get());
            assertEquals("token",first.token());assertEquals(2,count.get());
        } finally {server.stop(0);}
    }
    @Test
    @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
    void maliciousUpstreamFieldsDoNotEscapeThroughLogsOrExceptions(org.springframework.boot.test.system.CapturedOutput output) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var body=new java.util.concurrent.atomic.AtomicReference<String>();
        server.createContext("/cgi-bin/stable_token",e->reply(e,body.get()));
        server.start();
        var markers=java.util.List.of("SECRET_marker_831", "TOKEN_marker_831", "OPENID_marker_831",
            "CODE_marker_831", "13898765432", "https://malicious.example/path");
        try {
            for(String rid:java.util.List.of("","valid_rid-123","x".repeat(129),"bad\nRID")) {
                var response=new java.util.HashMap<String,Object>(java.util.Map.of("errcode",40164,"errmsg",String.join(" ",markers)));
                if(!rid.isEmpty()) response.put("rid",rid);
                body.set(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(response));
                var p=new WeChatPhoneAuthorization("app","SECRET_marker_831","http://127.0.0.1:"+server.getAddress().getPort(),Clock.systemUTC());
                var e=assertThrows(MemberAccessException.class,p::token);
                assertEquals("authorization_unavailable",e.code());assertNull(e.getCause());
                for(String marker:markers) assertFalse(e.toString().contains(marker));
            }
            assertTrue(output.getAll().contains("IP 白名单配置"));
            for(String marker:markers) assertFalse(output.getAll().contains(marker));
            assertFalse(output.getAll().contains("valid_rid-123"));assertFalse(output.getAll().contains("bad"));
        } finally {server.stop(0);}
    }
    @Test void lateOldTokenFailureCannotInvalidateNewToken() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var workers=Executors.newCachedThreadPool();
        server.setExecutor(workers);
        var tokens=new AtomicInteger();var phones=new AtomicInteger();
        var firstEntered=new CountDownLatch(1);var releaseFirst=new CountDownLatch(1);
        server.createContext("/sns/jscode2session",e->reply(e,"{\"openid\":\"openid\"}"));
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"t"+tokens.incrementAndGet()+"\",\"expires_in\":7200}"));
        server.createContext("/wxa/business/getuserphonenumber",e->{
            int n=phones.incrementAndGet();
            if(n==1) {firstEntered.countDown();try {releaseFirst.await(4,TimeUnit.SECONDS);} catch(InterruptedException ex){Thread.currentThread().interrupt();}}
            if(n<=2) reply(e,"{\"errcode\":42001}");
            else reply(e,"{\"phone_info\":{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":"+NOW+"}}}");
        });
        server.start();
        var callers=Executors.newSingleThreadExecutor();
        try {
            var p=provider(server);
            var old=callers.submit(()->assertThrows(MemberAccessException.class,()->p.exchange("old","old")));
            assertTrue(firstEntered.await(3,TimeUnit.SECONDS));
            assertThrows(MemberAccessException.class,()->p.exchange("current","current"));
            p.exchange("new","new"); assertEquals(2,tokens.get());
            releaseFirst.countDown();old.get(3,TimeUnit.SECONDS);
            p.exchange("later","later");assertEquals(2,tokens.get());assertEquals(4,phones.get());
        } finally {releaseFirst.countDown();callers.shutdownNow();server.stop(0);workers.shutdownNow();}
    }
    @ParameterizedTest @ValueSource(strings={"","{broken","{} {}","{\"errcode\":\"0\"}","{\"errcode\":999999999999999999999}"})
    void malformedLoginResponsesFailSafely(String response) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/sns/jscode2session",e->reply(e,response));
        server.start();
        try {
            var error=assertThrows(MemberAccessException.class,()->provider(server).exchange("login","phone"));
            assertNull(error.getCause());assertEquals("authorization_unknown",error.code());
        } finally {server.stop(0);}
    }
    @Test void missingResponseHeadersAreBounded() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/sns/jscode2session",e->{try {Thread.sleep(7000);} catch(InterruptedException ex){Thread.currentThread().interrupt();} finally {e.close();}});
        server.start();
        try {
            long start=System.nanoTime();
            assertThrows(MemberAccessException.class,()->provider(server).exchange("login","phone"));
            assertTrue((System.nanoTime()-start)/1_000_000<6500);
        } finally {server.stop(0);}
    }
    @ParameterizedTest @ValueSource(strings={
        "{\"errcode\":40013,\"phone_info\":{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":1800000000}}}", "{}", "{\"phone_info\":{}}",
        "{\"phone_info\":{\"purePhoneNumber\":\"13800000000\",\"countryCode\":\"86\"}}",
        "{\"phone_info\":{\"purePhoneNumber\":\"13800000000\",\"watermark\":{\"appid\":\"app\",\"timestamp\":1800000000}}}",
        "{\"phone_info\":{\"countryCode\":\"86\",\"watermark\":{\"appid\":\"app\",\"timestamp\":1800000000}}}"
    })
    void nonzeroErrorAndMissingRequiredFieldsFail(String response) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/sns/jscode2session",e->reply(e,"{\"openid\":\"openid\"}"));
        server.createContext("/cgi-bin/stable_token",e->reply(e,"{\"access_token\":\"token\",\"expires_in\":7200}"));
        server.createContext("/wxa/business/getuserphonenumber",e->reply(e,response));
        server.start();
        try {assertThrows(MemberAccessException.class,()->provider(server).exchange("login","phone"));}
        finally {server.stop(0);}
    }
    @ParameterizedTest @ValueSource(strings={"{}","{\"expires_in\":7200}","{\"access_token\":\"token\"}","{\"access_token\":\"token\",\"expires_in\":\"7200\"}"})
    void tokenWithoutErrcodeStillRequiresValidFields(String response) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/cgi-bin/stable_token",e->reply(e,response));
        server.start();
        try {assertThrows(MemberAccessException.class,provider(server)::token);}
        finally {server.stop(0);}
    }
    private static WeChatPhoneAuthorization provider(HttpServer server) {
        return new WeChatPhoneAuthorization("app","secret","http://127.0.0.1:"+server.getAddress().getPort(),Clock.fixed(Instant.ofEpochSecond(NOW),ZoneOffset.UTC));
    }
    private static void reply(com.sun.net.httpserver.HttpExchange e,String value) throws java.io.IOException {
        byte[] data=value.getBytes(StandardCharsets.UTF_8); e.sendResponseHeaders(200,data.length);
        try(var out=e.getResponseBody()){out.write(data);}
    }
}
