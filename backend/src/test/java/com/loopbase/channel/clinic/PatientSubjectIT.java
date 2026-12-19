package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.wechat.LocalMemberPhoneAuthorization;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.*;
import org.springframework.http.HttpMethod;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
class PatientSubjectIT extends SmallClinicFixture {
    @Autowired LocalMemberPhoneAuthorization phones;
    @Autowired com.loopbase.kernel.notification.NoticeService notices;
    @DynamicPropertySource static void member(DynamicPropertyRegistry p){p.add("loopbase.member.fake-enabled",()->true);p.add("loopbase.member.application-id",()->"family-scope");p.add("loopbase.member.scenes.clinic-a",()->1);p.add("loopbase.member.scenes.clinic-b",()->2);}
    String authorized(String phone){return authorized(op(),phone);}
    String authorized(String openid,String phone){String n=op();phones.register(new LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p",openid,phone,"family-scope"));return ok(HttpMethod.POST,"/api/member/authorize",null,form("operationId",n,"scene","clinic-a","loginCode",n+"-l","phoneAuthorizationCode",n+"-p")).path("token").asText();}
    JsonNode grant(String pid,String cid,String type){var candidates=ok(HttpMethod.GET,"/api/clinic/patients/"+pid+"/access-candidates?contactId="+cid,owner,null);assertEquals(1,candidates.size());return ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/access-grants",owner,form("operationId",op(),"contactId",cid,"viewerIdentityId",candidates.get(0).path("identityId").asText(),"type",type,"confirmedRelationship",true,"reason","已当面核对测试关系"));}
    String select(String token,JsonNode grant){return ok(HttpMethod.POST,"/api/member/select-subject",token,form("operationId",op(),"scene","clinic-a","grantId",grant.path("id").asText(),"expectedVersion",grant.path("version").asText())).path("token").asText();}
    JsonNode plan(String pid){var f=form("operationId",op(),"title","测试安排");f.putArray("steps").addObject().put("title","复核").put("days","0").put("durationMinutes","30");return ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/plans",owner,f);}
    @Test void aSharedPhoneDoesNotGrantAccessAndEachSelectedChildHasItsOwnScope(){
        var a=child("测试孩子甲");String cid=a.path("contacts").get(0).path("id").asText();var b=ok(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name","测试孩子乙","contactId",cid,"relationship","PARENT"));String platform=authorized("13900009111");
        assertEquals(0,ok(HttpMethod.GET,"/api/member/subjects?scene=clinic-a",platform,null).path("items").size());
        var ga=grant(a.path("id").asText(),cid,"PROXY");var gb=grant(b.path("id").asText(),cid,"PROXY");var pa=plan(a.path("id").asText());var pb=plan(b.path("id").asText());
        assertEquals(2,ok(HttpMethod.GET,"/api/member/subjects?scene=clinic-a",platform,null).path("items").size());String first=select(platform,ga);
        var me=ok(HttpMethod.GET,"/api/member/me",first,null);assertEquals("测试孩子甲",me.path("name").asText());assertTrue(me.path("proxy").asBoolean());assertFalse(me.has("note"));
        ok(HttpMethod.GET,"/api/member/plans/"+pa.path("id").asText(),first,null);assertEquals(404,call(HttpMethod.GET,"/api/member/plans/"+pb.path("id").asText(),first,null).getStatusCode().value());
        assertEquals(403,call(HttpMethod.GET,"/api/member/exchange-summary",first,null).getStatusCode().value());assertEquals(403,call(HttpMethod.GET,"/api/member/notices",first,null).getStatusCode().value());
        String second=select(first,gb);assertEquals(401,call(HttpMethod.GET,"/api/member/me",first,null).getStatusCode().value());assertEquals("测试孩子乙",ok(HttpMethod.GET,"/api/member/me",second,null).path("name").asText());
        ok(HttpMethod.POST,"/api/clinic/access-grants/"+ga.path("id").asText()+"/revoke",owner,form("operationId",op(),"expectedVersion","1","reason","停止甲的代理"));ok(HttpMethod.GET,"/api/member/me",second,null);
        assertEquals(404,call(HttpMethod.POST,"/api/member/select-subject",second,form("operationId",op(),"scene","clinic-a","grantId",ga.path("id").asText(),"expectedVersion","1")).getStatusCode().value());
    }
    @Test void contactChangeAndRevocationInvalidateOldSessionAndRenewal(){
        var a=child("测试孩子");String pid=a.path("id").asText(),cid=a.path("contacts").get(0).path("id").asText();String platform=authorized("13900009111");var grant=grant(pid,cid,"PROXY");String token=select(platform,grant);long source=sessions.validate(token).orElseThrow().sessionId();
        ok(HttpMethod.PUT,"/api/clinic/contacts/"+cid,owner,form("operationId",op(),"expectedVersion","1","name","测试母亲","phone","13900009112","preference","UNSPECIFIED"));
        assertEquals(401,call(HttpMethod.GET,"/api/member/me",token,null).getStatusCode().value());assertNull(sessions.renew(source));assertEquals(0,ok(HttpMethod.GET,"/api/clinic/patients/"+pid+"/access-candidates?contactId="+cid,owner,null).size());
    }
    @Test void explicitSelfBindingPreservesExistingPatientAndLedger(){
        var a=ok(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name","测试成人","contactName","测试成人","contactPhone","13900009122","relationship","SELF"));String pid=a.path("id").asText(),cid=a.path("contacts").get(0).path("id").asText();
        ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","10","reason","测试余额"));String platform=authorized("13900009122");var grant=grant(pid,cid,"SELF");String token=select(platform,grant);
        assertFalse(ok(HttpMethod.GET,"/api/member/me",token,null).path("proxy").asBoolean());assertEquals(pid,ok(HttpMethod.GET,"/api/member/exchange-summary",token,null).path("scope").path("patientId").asText());assertEquals("10",db.queryForObject("SELECT balance::text FROM point_account WHERE patient_id=?",String.class,Long.parseLong(pid)));
        assertEquals(1,db.queryForObject("SELECT count(*) FROM clinic_patient",Integer.class));
    }
    @Test void bookingOperationCannotReplayUnderAnotherSelectedChild(){
        var a=child("测试孩子甲");String cid=a.path("contacts").get(0).path("id").asText();var b=ok(HttpMethod.POST,"/api/clinic/patients",owner,form("operationId",op(),"recordOnly",true,"name","测试孩子乙","contactId",cid,"relationship","PARENT"));String platform=authorized("13900009111");var ga=grant(a.path("id").asText(),cid,"PROXY");var gb=grant(b.path("id").asText(),cid,"PROXY");
        var opening=form("operationId",op(),"expectedVersion",ok(HttpMethod.GET,"/api/clinic/opening",owner,null).path("version"),"durationMinutes","30");var weekly=opening.putArray("weekly");for(int i=0;i<7;i++)weekly.addArray().addObject().put("start","09:00").put("end","18:00");opening.putArray("closedDates");var hours=ok(HttpMethod.POST,"/api/clinic/opening",owner,opening);
        var booking=form("operationId",op(),"date",java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).plusDays(3).toString(),"time","10:00","expectedOpeningVersion",hours.path("version").asText());String first=select(platform,ga);var appointment=ok(HttpMethod.POST,"/api/member/appointments",first,booking);String second=select(first,gb);
        assertEquals(409,call(HttpMethod.POST,"/api/member/appointments",second,booking).getStatusCode().value());assertEquals(404,call(HttpMethod.GET,"/api/member/appointments/"+appointment.path("id").asText(),second,null).getStatusCode().value());assertEquals(0,ok(HttpMethod.GET,"/api/member/appointments",second,null).path("items").size());
        var forged=form("operationId",op(),"scene","clinic-a","grantId",ga.path("id").asText(),"expectedVersion","1","patientId",a.path("id").asText());assertEquals(400,call(HttpMethod.POST,"/api/member/select-subject",second,forged).getStatusCode().value());
    }
    @Test void stoppingSelfAccessDoesNotRevokeASeparateChildGrant(){
        String platform=authorized("13900009111");String self=ok(HttpMethod.POST,"/api/member/enter-clinic",platform,form("operationId",op(),"scene","clinic-a","name","测试母亲本人")).path("token").asText();String selfPatient=ok(HttpMethod.GET,"/api/member/me",self,null).path("patientId").asText();
        var child=child("测试孩子");String pid=child.path("id").asText(),cid=child.path("contacts").get(0).path("id").asText();var proxy=grant(pid,cid,"PROXY");String selected=select(self,proxy);
        ok(HttpMethod.POST,"/api/clinic/patients/"+selfPatient+"/member-access",owner,form("operationId",op(),"action","REVOKE","reason","仅停止母亲本人访问"));
        assertEquals("DISABLED",ok(HttpMethod.GET,"/api/clinic/patients/"+selfPatient+"/member-access",owner,null).path("status").asText());assertTrue(ok(HttpMethod.GET,"/api/member/me",selected,null).path("proxy").asBoolean());assertEquals(1,ok(HttpMethod.GET,"/api/member/subjects?scene=clinic-a",selected,null).path("items").size());
        ok(HttpMethod.POST,"/api/clinic/patients/"+selfPatient+"/member-access",owner,form("operationId",op(),"action","RESTORE","reason","重新确认母亲本人"));assertEquals(2,ok(HttpMethod.GET,"/api/member/subjects?scene=clinic-a",selected,null).path("items").size());ok(HttpMethod.GET,"/api/member/me",selected,null);
    }
    @Test void selfGrantRevocationBlocksQueuedNoticeEvenWhileProxyRoleStaysActive(){
        String platform=authorized("13900009111");String self=ok(HttpMethod.POST,"/api/member/enter-clinic",platform,form("operationId",op(),"scene","clinic-a","name","测试母亲本人")).path("token").asText();String selfPatient=ok(HttpMethod.GET,"/api/member/me",self,null).path("patientId").asText();var child=child("测试孩子");grant(child.path("id").asText(),child.path("contacts").get(0).path("id").asText(),"PROXY");
        ok(HttpMethod.POST,"/api/clinic/patients/"+selfPatient+"/point-adjustments",owner,form("operationId",op(),"direction","ADD","points","1","reason","测试待发事件"));var rows=ok(HttpMethod.GET,"/api/clinic/patients/"+selfPatient+"/access-grants",owner,null);var selfGrant=java.util.stream.StreamSupport.stream(rows.spliterator(),false).filter(g->g.path("type").asText().equals("SELF")).findFirst().orElseThrow();
        ok(HttpMethod.POST,"/api/clinic/access-grants/"+selfGrant.path("id").asText()+"/revoke",owner,form("operationId",op(),"expectedVersion",selfGrant.path("version").asText(),"reason","仅停止本人授权"));notices.tick();assertEquals("BLOCKED",db.queryForObject("SELECT state FROM business_notice",String.class));assertEquals(0,db.queryForObject("SELECT count(*) FROM notice_attempt",Integer.class));assertEquals(1,db.queryForObject("SELECT count(*) FROM role WHERE identity_id=3 AND tenant_id=1 AND role_type='MEMBER' AND status='ACTIVE'",Integer.class));
    }
    @Test void relinkingContactDoesNotReviveOldProxyGrantAndConcurrentReadsAvoidDeadlock() throws Exception {
        var a=child("测试孩子");String pid=a.path("id").asText(),cid=a.path("contacts").get(0).path("id").asText();String openid=op(),platform=authorized(openid,"13900009111");
        var granted=grant(pid,cid,"PROXY");String memberToken=select(platform,granted);
        ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/contacts/"+cid+"/unlink",owner,form("operationId",op(),"expectedVersion","1"));
        ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/contacts",owner,form("operationId",op(),"contactId",cid,"relationship","PARENT","primary",true));
        assertEquals(401,call(HttpMethod.GET,"/api/member/me",memberToken,null).getStatusCode().value());
        String platform2=authorized(openid,"13900009111");
        assertEquals(0,ok(HttpMethod.GET,"/api/member/subjects?scene=clinic-a",platform2,null).path("items").size());
        var candidates=ok(HttpMethod.GET,"/api/clinic/patients/"+pid+"/access-candidates?contactId="+cid,owner,null);
        String viewerId=candidates.get(0).path("identityId").asText();
        var renewed=ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/access-grants",owner,form("operationId",op(),"contactId",cid,"viewerIdentityId",viewerId,"type","PROXY","confirmedRelationship",true,"expectedVersion",granted.path("version").asText(),"reason","重连后重新核对"));
        String activeToken=select(platform2,renewed);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try{
            var start=new java.util.concurrent.CountDownLatch(1);
            var reader=pool.submit(()->{start.await();for(int i=0;i<10;i++){int code=call(HttpMethod.GET,"/api/member/me",activeToken,null).getStatusCode().value();assertTrue(code==200||code==401,"unexpected reader status "+code);}return true;});
            var writer=pool.submit(()->{start.await();var current=renewed;for(int i=0;i<3;i++){var rev=ok(HttpMethod.POST,"/api/clinic/access-grants/"+current.path("id").asText()+"/revoke",owner,form("operationId",op(),"expectedVersion",current.path("version").asText(),"reason","并发撤权"+i));current=ok(HttpMethod.POST,"/api/clinic/patients/"+pid+"/access-grants",owner,form("operationId",op(),"contactId",cid,"viewerIdentityId",viewerId,"type","PROXY","confirmedRelationship",true,"expectedVersion",rev.path("version").asText(),"reason","并发重授"+i));}return true;});
            start.countDown();assertTrue(reader.get());assertTrue(writer.get());
        }finally{pool.shutdownNow();}
    }
}
