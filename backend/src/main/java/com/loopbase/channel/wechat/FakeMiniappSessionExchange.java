package com.loopbase.channel.wechat;

import com.loopbase.kernel.identity.port.MiniappSessionExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

/**
 * 显式本地假交换器：code 形如 "dev:openid:abc" 时透出 openid=abc（IT 用来精确指认身份），
 * 其余 code 一律映射到固定开发 openid——同一微信用户反复登录的语义。
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "loopbase.wechat.mode", havingValue = "fake")
public class FakeMiniappSessionExchange implements MiniappSessionExchange {

    static final String DEV_OPENID = "dev-openid-default";

    @Override
    public Session exchange(String code) {
        if (code != null && code.startsWith("dev:openid:") && code.length() > "dev:openid:".length()) {
            return new Session(code.substring("dev:openid:".length()), null);
        }
        return new Session(DEV_OPENID, null);
    }
}
