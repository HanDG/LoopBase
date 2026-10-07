package com.loopbase.channel.wechat;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
import org.springframework.web.client.RestClientException;

/**
 * 真实适配器传输失败回归（Sol 复审 P2）：RestClientException（连接拒绝 / 超时 / 非成功 HTTP）
 * 必须在适配器边界包装为 MiniappExchangeException——否则绕过控制器的 401 映射泄漏成 500。
 * 无网络依赖：500 用 MockRestServiceServer；连接拒绝用无效代理 127.0.0.1:1（复审复现手法，即时 RST）。
 */
class WeChatMiniappSessionExchangeTest {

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
        assertEquals("code2session 失败: errcode=40029, errmsg=invalid code", failure.getMessage());
        server.verify();
    }

    /** 非成功 HTTP 状态（500）→ 包装，cause 保留原始 RestClientException。 */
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
        assertInstanceOf(RestClientException.class, e.getCause(), "cause 保留原始异常供日志取证");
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
                    new WeChatMiniappSessionExchange(RestClient.builder(), "a", "s");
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
