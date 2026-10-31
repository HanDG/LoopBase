package com.loopbase.channel.wechat;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.loopbase.kernel.identity.port.MiniappExchangeException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import com.sun.net.httpserver.HttpServer;

/**
 * 真实适配器传输失败回归（Sol 复审 P2）：RestClientException（连接拒绝 / 超时 / 非成功 HTTP）
 * 必须在适配器边界包装为 MiniappExchangeException——否则绕过控制器的 401 映射泄漏成 500。
 * 无网络依赖：500 用 MockRestServiceServer；连接拒绝用无效代理 127.0.0.1:1（复审复现手法，即时 RST）。
 */
class WeChatMiniappSessionExchangeTest {

    @Test void upstreamTextAndTransportBodyCannotEnterExceptionEvidence() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.weixin.qq.com/sns/jscode2session?appid=a&secret=s&js_code=c&grant_type=authorization_code"))
            .andRespond(withSuccess("{\"errcode\":40029,\"errmsg\":\"synthetic-secret synthetic-code\"}",MediaType.TEXT_PLAIN));
        var failure=assertThrows(MiniappExchangeException.class,()->new WeChatMiniappSessionExchange(builder,"a","s").exchange("c"));
        assertEquals("code2session 失败: errcode=40029",failure.getMessage());
        assertNull(failure.getCause());server.verify();
    }

    @Test void productionTransportDoesNotFollowRedirects() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var followed=new AtomicInteger();
        server.createContext("/redirect",e->{e.getResponseHeaders().set("Location","/target");e.sendResponseHeaders(302,-1);e.close();});
        server.createContext("/target",e->{followed.incrementAndGet();e.sendResponseHeaders(200,-1);e.close();});
        server.start();
        try {
            var response=WeChatMiniappSessionExchange.boundedBuilder().build().get()
                .uri("http://127.0.0.1:"+server.getAddress().getPort()+"/redirect").retrieve().toBodilessEntity();
            assertEquals(302,response.getStatusCode().value());assertEquals(0,followed.get());
        } finally {server.stop(0);}
    }

    @Test void productionTransportTimesOutWithoutResponseHeaders() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/stall",e->{try{Thread.sleep(7000);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}finally{e.close();}});
        server.start();long started=System.nanoTime();
        try {
            assertThrows(org.springframework.web.client.RestClientException.class,()->WeChatMiniappSessionExchange.boundedBuilder().build()
                .get().uri("http://127.0.0.1:"+server.getAddress().getPort()+"/stall").retrieve().toBodilessEntity());
            org.junit.jupiter.api.Assertions.assertTrue(Duration.ofNanos(System.nanoTime()-started).toMillis()<6500);
        } finally {server.stop(0);}
    }

    /** 微信现场返回 JSON 内容但标记为 text/plain，必须仍能换取身份。 */
    @Test
    void textPlainJsonExchangesSession() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.weixin.qq.com/sns/jscode2session?appid=a&secret=s"
                        + "&js_code=c&grant_type=authorization_code"))
                .andRespond(withSuccess("{\"openid\":\"test-openid\",\"unionid\":\"test-unionid\"}",
                        MediaType.TEXT_PLAIN));

        var session = new WeChatMiniappSessionExchange(builder, "a", "s").exchange("c");
        assertEquals("test-openid", session.openid());
        assertEquals("test-unionid", session.unionid());
        server.verify();
    }

    /** text/plain 的错误 JSON 仍必须拒绝，而非签发身份。 */
    @Test
    void textPlainWechatErrorRemainsRejected() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.weixin.qq.com/sns/jscode2session?appid=a&secret=s"
                        + "&js_code=c&grant_type=authorization_code"))
                .andRespond(withSuccess("{\"errcode\":40029,\"errmsg\":\"invalid code\"}",
                        MediaType.TEXT_PLAIN));

        var exchange = new WeChatMiniappSessionExchange(builder, "a", "s");
        var failure = assertThrows(MiniappExchangeException.class, () -> exchange.exchange("c"));
        assertEquals("code2session 失败: errcode=40029", failure.getMessage());
        server.verify();
    }

    /** Transport causes can contain secret-bearing URLs: do not retain them. */
    @Test
    void httpErrorWrappedAsExchangeException() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.weixin.qq.com/sns/jscode2session?appid=a&secret=s"
                        + "&js_code=c&grant_type=authorization_code"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        WeChatMiniappSessionExchange exchange = new WeChatMiniappSessionExchange(builder, "a", "s");
        MiniappExchangeException e = assertThrows(MiniappExchangeException.class,
                () -> exchange.exchange("c"), "HTTP 500 必须包装为领域异常，不逃逸 RestClientException");
        assertNull(e.getCause(), "底层异常可能含密钥，不保留异常链");
        assertEquals("code2session 传输失败", e.getMessage());
        server.verify();
    }

    /** 传输失败（连接拒绝——复审以无效代理 127.0.0.1:1 实测泄漏 500 的场景）→ 同样包装。 */
    @Test
    void connectionFailureWrappedAsExchangeException() {
        String oldHost = System.setProperty("https.proxyHost", "127.0.0.1");
        String oldPort = System.setProperty("https.proxyPort", "1");
        try {
            // 代理属性在 HttpClient 构建时读取——先设属性再建适配器
            WeChatMiniappSessionExchange exchange =
                    new WeChatMiniappSessionExchange("a", "s");
            assertThrows(MiniappExchangeException.class, () -> exchange.exchange("c"),
                    "连接拒绝必须包装为 MiniappExchangeException（修复前为 RestClientException → 端点 500）");
        } finally {
            restore("https.proxyHost", oldHost);
            restore("https.proxyPort", oldPort);
        }
    }

    private static void restore(String key, String oldValue) {
        if (oldValue == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, oldValue);
        }
    }
}
