package com.loopbase.channel.wechat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.kernel.identity.port.MemberPhoneAuthorization;
import com.loopbase.kernel.identity.service.MemberAccessException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.*;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;

@Component
@ConditionalOnProperty(name="loopbase.member.phone-authorization-enabled", havingValue="true")
public class WeChatPhoneAuthorization implements MemberPhoneAuthorization {
    private final String appid, secret, base;
    private final ObjectMapper json = new ObjectMapper().enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final Clock clock;
    private String token;
    private Instant expiry=Instant.EPOCH;

    @Autowired public WeChatPhoneAuthorization(@Value("${loopbase.wechat.appid:}") String appid,
            @Value("${loopbase.wechat.secret:}") String secret) {
        this(appid,secret,"https://api.weixin.qq.com",Clock.systemUTC());
    }
    WeChatPhoneAuthorization(String appid,String secret,String base,Clock clock) {
        this.appid=appid; this.secret=secret; this.base=base; this.clock=clock;
    }
    private static MemberAccessException unavailable() {
        return new MemberAccessException(503,"authorization_unknown","本次授权结果未能确认，请重新登录核对");
    }
    private static MemberAccessException configuration() {
        return new MemberAccessException(503,"authorization_unavailable","手机号授权暂不可用，请稍后再试");
    }
    private static MemberAccessException rejected() {
        return new MemberAccessException(401,"本次授权结果未能确认，请重新授权");
    }
    private static String enc(String s) { return URLEncoder.encode(s,StandardCharsets.UTF_8); }
    private JsonNode request(HttpUriRequestBase request) {
        var executor=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"wechat-phone-request");t.setDaemon(true);return t;});
        Future<JsonNode> future=executor.submit(()->{
            var config=RequestConfig.custom().setConnectTimeout(Timeout.ofSeconds(3))
                .setResponseTimeout(Timeout.ofSeconds(5)).build();
            try(var client=HttpClients.custom().disableAutomaticRetries().disableRedirectHandling()
                    .setDefaultRequestConfig(config).build()) {
                return client.execute(request,response->{
                    if(response.getCode()!=200 || response.getEntity()==null) throw unavailable();
                    byte[] bytes=response.getEntity().getContent().readNBytes(65537);
                    if(bytes.length>65536) throw unavailable();
                    return json.readTree(bytes);
                });
            }
        });
        try { return future.get(5,TimeUnit.SECONDS); }
        catch(Exception e) { request.cancel(); future.cancel(true); if(e instanceof InterruptedException) Thread.currentThread().interrupt(); throw unavailable(); }
        finally { executor.shutdownNow(); }
    }
    private JsonNode post(String path,Map<String,String> body) {
        try {
            var req=new HttpPost(base+path);
            req.setHeader("Content-Type","application/json");
            req.setEntity(new StringEntity(json.writeValueAsString(body),StandardCharsets.UTF_8));
            return request(req);
        } catch(MemberAccessException e) { throw e; }
        catch(Exception e) { throw unavailable(); }
    }
    private static int error(JsonNode n) {
        if(n==null || !n.isObject()) throw unavailable();
        JsonNode e=n.get("errcode");
        if(e==null) return 0;
        if(!e.isIntegralNumber() || !e.canConvertToInt()) throw unavailable();
        return e.intValue();
    }
    private static String required(JsonNode n,String field) {
        JsonNode v=n==null?null:n.get(field);
        if(v==null || !v.isTextual() || v.textValue().isBlank()) throw unavailable();
        return v.textValue();
    }
    synchronized String token() {
        if(token!=null && clock.instant().isBefore(expiry)) return token;
        JsonNode n=post("/cgi-bin/stable_token",Map.of("grant_type","client_credential","appid",appid,"secret",secret));
        int err=error(n);
        if(err!=0) {
            if(err==40164) { LoggerFactory.getLogger(getClass()).warn("微信授权令牌获取失败：IP 白名单配置"); throw configuration(); }
            throw unavailable();
        }
        String value=required(n,"access_token"); JsonNode duration=n.get("expires_in");
        if(duration==null || !duration.isIntegralNumber() || !duration.canConvertToLong() || duration.longValue()<=60) throw unavailable();
        expiry=clock.instant().plusSeconds(Math.min(duration.longValue()-60, 86400)); token=value;
        return token;
    }
    synchronized void invalidate(String used) {
        if(used.equals(token)) { token=null; expiry=Instant.EPOCH; }
    }
    @Override public Verified exchange(String loginCode,String phoneCode) {
        JsonNode login=request(new HttpGet(base+"/sns/jscode2session?appid="+enc(appid)+"&secret="+enc(secret)
            +"&js_code="+enc(loginCode)+"&grant_type=authorization_code"));
        int loginError=error(login);
        if(loginError==40164) { LoggerFactory.getLogger(getClass()).warn("微信登录授权失败：IP 白名单配置"); throw configuration(); }
        if(loginError==40029 || loginError==40163) throw rejected();
        if(loginError!=0) throw unavailable();
        String openid=required(login,"openid"), used=token();
        JsonNode phone=post("/wxa/business/getuserphonenumber?access_token="+enc(used),Map.of("code",phoneCode,"openid",openid));
        int err=error(phone);
        if(err!=0) {
            if(err==40001 || err==40014 || err==42001) invalidate(used);
            if(err==40164) { LoggerFactory.getLogger(getClass()).warn("微信手机号授权失败：IP 白名单配置"); throw configuration(); }
            throw unavailable();
        }
        JsonNode info=phone.get("phone_info"), watermark=info==null?null:info.get("watermark");
        if(!appid.equals(required(watermark,"appid")) || !"86".equals(required(info,"countryCode"))) throw rejected();
        String number=required(info,"purePhoneNumber");
        if(!number.matches("[0-9]{11}")) throw rejected();
        JsonNode timestamp=watermark.get("timestamp");
        if(timestamp==null || !timestamp.isIntegralNumber() || !timestamp.canConvertToLong()) throw rejected();
        Instant now=clock.instant(), issued;
        try { issued=Instant.ofEpochSecond(timestamp.longValue()); }
        catch(java.time.DateTimeException e) { throw rejected(); }
        if(issued.isBefore(now.minusSeconds(300)) || issued.isAfter(now.plusSeconds(30))) throw rejected();
        return new Verified(appid,openid,number,OffsetDateTime.ofInstant(now,ZoneOffset.UTC),"WECHAT");
    }
}
