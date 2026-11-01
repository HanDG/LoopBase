package com.loopbase.channel.wechat;

import com.loopbase.kernel.identity.port.MemberPhoneAuthorization;
import com.loopbase.kernel.identity.service.MemberAccessException;
import com.loopbase.kernel.identity.service.MemberSettings;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Explicit isolated fixtures only. Never fall back to a claimed phone in real mode. */
@Component
@ConditionalOnProperty(name="loopbase.member.phone-authorization-enabled", havingValue="false", matchIfMissing=true)
public class LocalMemberPhoneAuthorization implements MemberPhoneAuthorization {
    public record Fixture(String attempt,String loginCode,String phoneCode,String openid,String phone,String app) { }
    private final MemberSettings settings;
    private final boolean fakeMode;
    private final Map<String,Fixture> logins=new HashMap<>(), phones=new HashMap<>();
    private final Set<String> used=new HashSet<>();
    public LocalMemberPhoneAuthorization(MemberSettings settings,@Value("${loopbase.wechat.mode:real}") String mode) {
        this.settings=settings; this.fakeMode="fake".equals(mode);
        for(String raw:settings.getFakeFixtures()) {
            String[] f=raw.split("\\|",-1);
            if(f.length!=6) throw new IllegalArgumentException("模拟授权夹具需六项");
            register(new Fixture(f[0],f[1],f[2],f[3],f[4],f[5]));
        }
    }
    public synchronized void register(Fixture f) {
        if(!settings.isFakeEnabled() || !fakeMode) throw new IllegalStateException("模拟授权未启用");
        if(logins.containsKey(f.loginCode()) || phones.containsKey(f.phoneCode())) throw new IllegalArgumentException("模拟材料不可重复登记");
        logins.put(f.loginCode(),f); phones.put(f.phoneCode(),f);
    }
    @Override public Verified exchange(String loginCode,String phoneCode) {
        if(!settings.isFakeEnabled() || !fakeMode || settings.getApplicationId().isBlank())
            throw new MemberAccessException(503,"authorization_unavailable","手机号授权暂不可用，请稍后再试");
        synchronized(this) {
            Fixture l=logins.get(loginCode),p=phones.get(phoneCode);
            if(l==null || p==null || l!=p || used.contains(l.attempt()) || !settings.getApplicationId().equals(l.app())
                    || !l.phone().matches("[0-9]{6,20}") || l.openid().isBlank())
                throw new MemberAccessException(401,"本次授权结果未能确认，请重新授权");
            used.add(l.attempt());
            return new Verified(l.app(),l.openid(),l.phone(),OffsetDateTime.now(),"FAKE");
        }
    }
}
