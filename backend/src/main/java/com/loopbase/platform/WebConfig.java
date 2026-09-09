package com.loopbase.platform;

import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.SessionService;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** 注册 AuthTokenFilter（请求四分类鉴权面，计划 T2/D19）。 */
@Configuration
public class WebConfig {

    @Bean
    public FilterRegistrationBean<AuthTokenFilter> authTokenFilter(SessionService sessionService) {
        FilterRegistrationBean<AuthTokenFilter> registration =
                new FilterRegistrationBean<>(new AuthTokenFilter(sessionService));
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        // 仅拦 REQUEST 派发：ERROR 派发（Boot /error 渲染 404 等）不得再被改写成 401
        registration.setDispatcherTypes(DispatcherType.REQUEST);
        return registration;
    }
}
