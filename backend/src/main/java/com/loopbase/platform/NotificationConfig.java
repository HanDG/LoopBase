package com.loopbase.platform;

import com.loopbase.channel.wechat.LocalNoticeSender;
import com.loopbase.kernel.notification.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class NotificationConfig {
    @Bean OutboundSender outboundSender(@Value("${loopbase.notifications.mode:disabled}") String mode,
            @Value("${loopbase.wechat.mode:real}") String wechatMode,
            @Value("${loopbase.notifications.fake-outcome:ACCEPTED}") String outcome) {
        if(mode.equals("fake") && !wechatMode.equals("fake"))throw new IllegalStateException("Simulated notices require fake WeChat mode");
        if(!mode.equals("fake") && !mode.equals("disabled"))throw new IllegalStateException("Real notification channel is not configured");
        return mode.equals("fake")?new LocalNoticeSender(OutboundSender.Outcome.valueOf(outcome)):m->new OutboundSender.Result(OutboundSender.Outcome.REJECTED,"UNCONFIGURED");
    }
}
