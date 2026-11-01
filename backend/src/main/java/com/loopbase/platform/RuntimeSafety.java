package com.loopbase.platform;

import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Validate before any datasource, migration or outbound adapter is instantiated. */
@Configuration(proxyBeanMethods=false)
public class RuntimeSafety {
    @Bean static BeanFactoryPostProcessor runtimeConfigurationGuard(Environment env) {
        return factory->{
            boolean local=env.acceptsProfiles(Profiles.of("local"));
            if(!local && env.getProperty("loopbase.admin.miniapp-enabled",Boolean.class,false))fail("platform administration is web-only");
            if(local && env.acceptsProfiles(Profiles.of("deployment")))fail("spring.profiles.active");
            String wechat=env.getProperty("loopbase.wechat.mode","real");
            String notices=env.getProperty("loopbase.notifications.mode","disabled");
            if(!Set.of("real","fake").contains(wechat))fail("loopbase.wechat.mode");
            if(!Set.of("disabled","fake").contains(notices))fail("loopbase.notifications.mode");
            boolean fixtures=env.getProperty("loopbase.member.fake-enabled",Boolean.class,false)
                || !Binder.get(env).bind("loopbase.member.fake-fixtures",Bindable.listOf(String.class)).orElse(List.of()).isEmpty();
            if(env.getProperty("loopbase.member.phone-authorization-enabled",Boolean.class,false)) {
                if(local || !wechat.equals("real") || fixtures || env.getProperty("loopbase.admin.miniapp-enabled",Boolean.class,false))
                    fail("loopbase.member.phone-authorization-enabled");
                required(env,"loopbase.member.application-id");
                if(!env.getProperty("loopbase.member.application-id").equals(env.getProperty("loopbase.wechat.appid")))
                    fail("loopbase.member.application-id");
                var scenes=Binder.get(env).bind("loopbase.member.scenes",Bindable.mapOf(String.class,Long.class)).orElse(java.util.Map.of());
                if(scenes.isEmpty() || scenes.entrySet().stream().anyMatch(e->!e.getKey().matches("[A-Za-z0-9_-]{1,80}") || e.getValue()==null || e.getValue()<1))
                    fail("loopbase.member.scenes");
            }
            if((wechat.equals("fake") || notices.equals("fake") || fixtures) && !local)fail("local profile required for simulation");
            if((notices.equals("fake") || fixtures) && !wechat.equals("fake"))fail("loopbase.wechat.mode");
            if(wechat.equals("real")) {
                required(env,"loopbase.wechat.appid");required(env,"loopbase.wechat.secret");
            }
            if(!local) {
                required(env,"spring.datasource.url");required(env,"spring.datasource.username");
                required(env,"spring.datasource.password");
                if(!env.getProperty("spring.datasource.url").startsWith("jdbc:postgresql://"))fail("spring.datasource.url");
                if(Set.of("loopbase","password","postgres").contains(env.getProperty("spring.datasource.password")))fail("spring.datasource.password");
            }
        };
    }
    private static void required(Environment env,String key) {
        String value=env.getProperty(key,"").trim();
        if(value.isEmpty() || Set.of("changeme","placeholder","example").contains(value.toLowerCase()))fail(key);
    }
    private static void fail(String key){throw new IllegalStateException("Unsafe or missing runtime configuration: "+key);}
}
