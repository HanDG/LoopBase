package com.loopbase.kernel.identity.service;

import java.util.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

@Component
@ConfigurationProperties(prefix="loopbase.member")
public class MemberSettings {
    private boolean fakeEnabled;
    @Value("${loopbase.wechat.mode:real}") private String wechatMode;
    public boolean allowFake() { return fakeEnabled && "fake".equals(wechatMode); }
    private String applicationId="";
    private Map<String,Long> scenes=new LinkedHashMap<>();
    private List<String> fakeFixtures=new ArrayList<>();
    public boolean isFakeEnabled(){return fakeEnabled;}
    public void setFakeEnabled(boolean value){fakeEnabled=value;}
    public String getApplicationId(){return applicationId;}
    public void setApplicationId(String value){applicationId=value;}
    public Map<String,Long> getScenes(){return scenes;}
    public void setScenes(Map<String,Long> value){scenes=value;}
    public List<String> getFakeFixtures(){return fakeFixtures;}
    public void setFakeFixtures(List<String> value){fakeFixtures=value;}
    public long tenant(String scene) {
        Long id=scenes.get(scene);
        if(id==null || id<1) throw new MemberAccessException(400,"诊所入口无效，请联系诊所");
        return id;
    }
}
