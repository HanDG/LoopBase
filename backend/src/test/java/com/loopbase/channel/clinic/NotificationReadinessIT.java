package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.loopbase.channel.wechat.LocalMemberPhoneAuthorization;
import com.loopbase.kernel.notification.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.*;
import org.springframework.http.HttpMethod;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
class NotificationReadinessIT extends SmallClinicFixture {
    @Autowired LocalMemberPhoneAuthorization phones;
    @Autowired NoticeService notices;
    @MockBean OutboundSender sender;
    @DynamicPropertySource static void disabled(DynamicPropertyRegistry p){p.add("loopbase.notifications.mode",()->"disabled");p.add("loopbase.member.fake-enabled",()->true);p.add("loopbase.member.application-id",()->"notice-readiness");p.add("loopbase.member.scenes.clinic-a",()->1);}
    @Test void disabledChannelExplainsWhyBusinessSavedWithoutAttemptOrRetry(){
        String n=op();phones.register(new LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p",n,"13900009222","notice-readiness"));String platform=ok(HttpMethod.POST,"/api/member/authorize",null,form("operationId",n,"scene","clinic-a","loginCode",n+"-l","phoneAuthorizationCode",n+"-p")).path("token").asText();String member=ok(HttpMethod.POST,"/api/member/enter-clinic",platform,form("operationId",op(),"scene","clinic-a","name","测试本人")).path("token").asText();String pid=ok(HttpMethod.GET,"/api/member/me",member,null).path("patientId").asText();
        ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","1","reason","本地待验"));notices.tick();notices.tick();
        var row=ok(HttpMethod.GET,"/api/clinic/notices?filter=CONTACT",owner,null).path("items").get(0);assertEquals("CHANNEL_DISABLED",row.path("blockReason").asText());assertFalse(row.path("canRetry").asBoolean());assertEquals(409,call(HttpMethod.POST,"/api/clinic/notices/"+row.path("id").asText()+"/retry",owner,form("operationId",op(),"expectedVersion",row.path("version").asText())).getStatusCode().value());
        var context=ok(HttpMethod.GET,"/api/clinic/notice-context",owner,null);assertFalse(context.path("realSendingReady").asBoolean());assertEquals("DISABLED",context.path("channelState").asText());assertEquals("1",context.path("manualContactCount").asText());verify(sender,never()).send(any());assertEquals(0,db.queryForObject("SELECT count(*) FROM notice_attempt",Integer.class));assertEquals("1",db.queryForObject("SELECT balance::text FROM point_account",String.class));
    }
    @Test void childWithoutRecipientCanStillBeMarkedAsManuallyContacted(){
        String pid=child("测试孩子").path("id").asText();ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","1","reason","儿童内部记录"));var row=ok(HttpMethod.GET,"/api/clinic/notices?filter=CONTACT",owner,null).path("items").get(0);assertEquals("NO_ELIGIBLE_RECIPIENT",row.path("blockReason").asText());
        ok(HttpMethod.POST,"/api/clinic/notices/"+row.path("id").asText()+"/contact",owner,form("operationId",op(),"expectedVersion",row.path("version").asText(),"confirmedContact",true,"note","已另行核对"));assertEquals("0",ok(HttpMethod.GET,"/api/clinic/notice-context",owner,null).path("manualContactCount").asText());verify(sender,never()).send(any());
    }
}
