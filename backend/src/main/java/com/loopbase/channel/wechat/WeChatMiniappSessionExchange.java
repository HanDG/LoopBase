package com.loopbase.channel.wechat;

import com.loopbase.kernel.identity.port.MiniappExchangeException;
import com.loopbase.kernel.identity.port.MiniappSessionExchange;
import java.util.ArrayList;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 真实微信 code2session 适配器（T5 仅代码落位，T16 才对真实微信验证）。
 * 凭证经环境变量注入（LOOPBASE_WECHAT_APPID / LOOPBASE_WECHAT_SECRET），仓库只留空占位。
 */
@Component
@ConditionalOnProperty(name = "loopbase.wechat.mode", havingValue = "real")
public class WeChatMiniappSessionExchange implements MiniappSessionExchange {

    private final RestClient restClient;
    private final String appid;
    private final String secret;

    @Autowired
    public WeChatMiniappSessionExchange(@Value("${loopbase.wechat.appid:}") String appid,
                                        @Value("${loopbase.wechat.secret:}") String secret) {
        this(boundedBuilder(), appid, secret);
    }

    static RestClient.Builder boundedBuilder() {
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory=new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(factory);
    }

    // Package seam keeps transport tests local; production always uses the bounded factory.
    WeChatMiniappSessionExchange(RestClient.Builder builder, String appid, String secret) {
        // 微信现场返回 JSON 内容但 Content-Type 为 text/plain；仅本适配器接受该类型。
        var jsonConverter = new MappingJackson2HttpMessageConverter();
        var mediaTypes = new ArrayList<>(jsonConverter.getSupportedMediaTypes());
        mediaTypes.add(MediaType.TEXT_PLAIN);
        jsonConverter.setSupportedMediaTypes(mediaTypes);
        this.restClient = builder.clone()
                .messageConverters(converters -> converters.add(0, jsonConverter)).build();
        this.appid = appid;
        this.secret = secret;
    }

    @Override
    public Session exchange(String code) {
        Code2SessionResponse response;
        try {
            response = restClient.get()
                    .uri("https://api.weixin.qq.com/sns/jscode2session?appid={appid}&secret={secret}"
                            + "&js_code={code}&grant_type=authorization_code", appid, secret, code)
                    .retrieve()
                    .body(Code2SessionResponse.class);
        } catch (RestClientException e) {
            // 传输 / HTTP 失败（连接拒绝、超时、非成功状态码）统一包装——
            // 控制器按 MiniappExchangeException 映射 401 login_failed，不泄漏成 500
            // Transport exceptions may contain the secret-bearing URL and upstream response body.
            throw new MiniappExchangeException("code2session 传输失败");
        }
        if (response == null || response.errcode() != null && response.errcode() != 0) {
            int errcode = response == null || response.errcode() == null ? -1 : response.errcode();
            throw new MiniappExchangeException("code2session 失败: errcode=" + errcode);
        }
        if (response.openid() == null || response.openid().isBlank()) {
            throw new MiniappExchangeException("code2session 未返回 openid");
        }
        return new Session(response.openid(), response.unionid());
    }

    /** 微信 code2session 响应（errcode=0 或缺省为成功）。 */
    record Code2SessionResponse(Integer errcode, String errmsg, String openid, String unionid) {
    }
}
