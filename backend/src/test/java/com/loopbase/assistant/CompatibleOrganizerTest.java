package com.loopbase.assistant;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.loopbase.kernel.briefing.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class CompatibleOrganizerTest {
    ObjectMapper json=new ObjectMapper();HttpServer server;AtomicInteger calls;AtomicReference<JsonNode> request;AtomicReference<String> auth,path;
    @BeforeEach void start() throws Exception{
        calls=new AtomicInteger();request=new AtomicReference<>();auth=new AtomicReference<>();path=new AtomicReference<>();server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",exchange->{calls.incrementAndGet();auth.set(exchange.getRequestHeaders().getFirst("Authorization"));path.set(exchange.getRequestURI().getPath());request.set(json.readTree(exchange.getRequestBody()));byte[] bytes=response.get().getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(status.get(),bytes.length);exchange.getResponseBody().write(bytes);exchange.close();});server.start();
        response.set("{\"model\":\"model-returned\",\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"{}\"}}],\"usage\":{\"prompt_tokens\":40,\"completion_tokens\":20}}");status.set(200);
    }
    AtomicReference<String> response=new AtomicReference<>();AtomicInteger status=new AtomicInteger();
    @AfterEach void stop(){server.stop(0);}
    MockEnvironment environment(String root,String vendor,String model,String key){return new MockEnvironment().withProperty("loopbase.ai.mode","real").withProperty("loopbase.ai.provider",vendor).withProperty("loopbase.ai.base-url",root).withProperty("loopbase.ai.model",model).withProperty("loopbase.ai.api-key",key).withProperty("loopbase.ai.budget.currency","CNY").withProperty("loopbase.ai.budget.daily-limit","10").withProperty("loopbase.ai.test.cost-limit","3").withProperty("loopbase.ai.test.max-calls","10").withProperty("loopbase.ai.pricing.max-input-tokens","1000000").withProperty("loopbase.ai.pricing.input-per-million","2").withProperty("loopbase.ai.pricing.output-per-million","8");}
    String root(){return "http://127.0.0.1:"+server.getAddress().getPort();}
    TextOrganizer.Input input(TextOrganizer.Origin origin){return new TextOrganizer.Input(origin,"BRIEFING",json.createObjectNode().set("F1",json.createObjectNode().put("label","人工虚构数量").put("value","3")));}
    @Test void providerModelRootCredentialAndCapabilitiesComeFromOneConfiguration(){
        var env=environment(root()+"/v1/","arbitrary_vendor_a","model-a","fixture-key-a").withProperty("loopbase.ai.json-output","true").withProperty("loopbase.ai.thinking","disabled");
        var first=new CompatibleTextOrganizer(new AiSettings(env),json,true);var result=first.organize(input(TextOrganizer.Origin.SYNTHETIC_FIXTURE));
        assertEquals("/v1/chat/completions",path.get());assertEquals("Bearer fixture-key-a",auth.get());assertEquals("model-a",request.get().path("model").asText());assertEquals("disabled",request.get().path("thinking").path("type").asText());assertEquals("json_object",request.get().path("response_format").path("type").asText());assertFalse(request.get().path("stream").asBoolean());assertEquals(1024,request.get().path("max_tokens").asInt());assertEquals(40L,result.inputTokens());
        var next=new CompatibleTextOrganizer(new AiSettings(environment(root(),"different_vendor","model-b","fixture-key-b")),json,true);next.organize(input(TextOrganizer.Origin.SYNTHETIC_FIXTURE));
        assertEquals("/chat/completions",path.get());assertEquals("Bearer fixture-key-b",auth.get());assertEquals("model-b",request.get().path("model").asText());assertFalse(request.get().has("thinking"));assertFalse(request.get().has("response_format"));assertEquals(2,calls.get());
    }
    @Test void databaseProvenanceNeverReachesEitherConfiguredServer(){
        for(String vendor:java.util.List.of("one","two")){var adapter=new CompatibleTextOrganizer(new AiSettings(environment(root(),vendor,"model","fixture-secret")),json,true);assertEquals("PRIVACY",adapter.unavailable(TextOrganizer.Origin.DATABASE));assertEquals("PRIVACY",assertThrows(TextOrganizer.Failure.class,()->adapter.organize(input(TextOrganizer.Origin.DATABASE))).code());}
        assertEquals(0,calls.get());
    }
    @ParameterizedTest @ValueSource(ints={301,401,429,500})
    void failedProviderDoesNotFollowRedirectOrRetry(int code){status.set(code);var adapter=new CompatibleTextOrganizer(new AiSettings(environment(root(),"fixture","model","fixture-key")),json,true);assertThrows(TextOrganizer.Failure.class,()->adapter.organize(input(TextOrganizer.Origin.SYNTHETIC_FIXTURE)));assertEquals(1,calls.get());}
    @ParameterizedTest @ValueSource(strings={"{}","not json","{\"model\":\"m\",\"choices\":[]}","{\"model\":\"m\",\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"{}\"}}]}"})
    void malformedOrIncompleteResponseCannotBecomeAResult(String value){response.set(value);var adapter=new CompatibleTextOrganizer(new AiSettings(environment(root(),"fixture","model","fixture-key")),json,true);assertThrows(TextOrganizer.Failure.class,()->adapter.organize(input(TextOrganizer.Origin.SYNTHETIC_FIXTURE)));assertEquals(1,calls.get());}
    @Test void oversizedResponseIsCancelledAndNonPublicRealDestinationRejected(){
        response.set("x".repeat(70000));var adapter=new CompatibleTextOrganizer(new AiSettings(environment(root(),"fixture","model","fixture-key")),json,true);assertThrows(TextOrganizer.Failure.class,()->adapter.organize(input(TextOrganizer.Origin.SYNTHETIC_FIXTURE)));
        var real=new CompatibleTextOrganizer(new AiSettings(environment("https://127.0.0.1","fixture","model","fixture-key")),json);assertEquals("CONFIG",assertThrows(TextOrganizer.Failure.class,()->real.organize(input(TextOrganizer.Origin.SYNTHETIC_FIXTURE))).code());assertEquals(1,calls.get());
    }
    @Test void changingCredentialDoesNotExposeItInSourceFingerprint(){
        var a=new AiSettings(environment("https://example.org","a","model","fixture-one"));var b=new AiSettings(environment("https://example.org","a","model","fixture-two"));assertEquals(a.fingerprint(),b.fingerprint());assertFalse(a.toString().contains("fixture-one"));
        assertNotEquals(a.fingerprint(),new AiSettings(environment("https://example.org/v1","a","model","fixture-one")).fingerprint());
    }
}
