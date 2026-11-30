package com.loopbase.channel.member;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.platform.LoopBaseApplication;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.mock.mockito.SpyBean;
import static org.mockito.Mockito.*;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.*;

/** WP2.2 approved seams: HTTP, committed PostgreSQL facts, actual session lifecycle. */
@EnabledIfSystemProperty(named="loopbase.postgres.enabled", matches="true")
@SpringBootTest(classes=LoopBaseApplication.class, webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
 properties={"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test", "spring.datasource.username=loopbase",
 "spring.datasource.password=loopbase", "loopbase.member.fake-enabled=true", "loopbase.member.application-id=wp22-local",
 "loopbase.member.fake-fixtures[0]=attempt-one|login-one|phone-one|wx-one|13800002001|wp22-local",
 "loopbase.member.scenes.clinic-a=1", "loopbase.member.scenes.clinic-b=2"})
class MemberAccessIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @SpyBean com.loopbase.channel.wechat.LocalMemberPhoneAuthorization provider;
    @Autowired com.loopbase.kernel.identity.service.SessionService sessions;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired CredentialUnbindService unbinds;
    @Autowired MergeService merges;
    @Autowired TenantService tenants;
    @Autowired MemberAuthorizationService authorizations;
    private ResponseEntity<JsonNode> call(HttpMethod method,String path,String token,Object body) {
        HttpHeaders h=new HttpHeaders(); if(token!=null) h.setBearerAuth(token);
        return rest.exchange(path,method,new HttpEntity<>(body,h),JsonNode.class);
    }
    @Test void onlyAuthorizeIsSessionFreeAndRejectsClientClaimedPhone() {
        assertEquals(400,call(HttpMethod.POST,"/api/member/authorize",null,Map.of("phone","13800000000")).getStatusCode().value());
        assertEquals(401,call(HttpMethod.POST,"/api/member/enter-clinic",null,Map.of()).getStatusCode().value());
        assertEquals(401,call(HttpMethod.GET,"/api/member/me",null,null).getStatusCode().value());
    }
    @Test void authorizationCreatesOnlyVerifiedIdentityAndOrdinaryPlatformSession() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('甲诊所','CLINIC','ACTIVE')");
        var result=call(HttpMethod.POST,"/api/member/authorize",null,Map.of("operationId","authorize-one-0001","scene","clinic-a","loginCode","login-one","phoneAuthorizationCode","phone-one"));
        assertEquals(200,result.getStatusCode().value(),result.getBody().toString());
        assertEquals("PLATFORM",result.getBody().path("kind").asText());
        assertEquals("FAKE",result.getBody().path("verificationSource").asText());
        assertEquals(java.util.Set.of("status","token","expiresAt","kind","verificationSource"),fieldNames(result.getBody()));
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM member_authorization WHERE status='VALID'"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM clinic_patient"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM role"));
    }
    private java.util.Set<String> fieldNames(JsonNode node) {
        var names=new java.util.HashSet<String>(); node.fieldNames().forEachRemaining(names::add); return names;
    }
    private void clinics() throws Exception {
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('甲诊所','CLINIC','ACTIVE'),('乙诊所','CLINIC','ACTIVE')");
    }
    private String authorize(String phone,String openid) {
        String n=java.util.UUID.randomUUID().toString();
        provider.register(new com.loopbase.channel.wechat.LocalMemberPhoneAuthorization.Fixture(n,"login-"+n,"phone-"+n,openid,phone,"wp22-local"));
        var r=call(HttpMethod.POST,"/api/member/authorize",null,Map.of("operationId",n,"scene","clinic-a","loginCode","login-"+n,"phoneAuthorizationCode","phone-"+n));
        assertEquals(200,r.getStatusCode().value(),r.getBody().toString());return r.getBody().path("token").asText();
    }
    @Test void nameRequiredDoesNotWriteAndSupplementingNameAtomicallyEntersOwnMinimalView() throws Exception {
        clinics();String token=authorize("13800002002","wx-two");
        String op="enter-one-00001";
        var needs=call(HttpMethod.POST,"/api/member/enter-clinic",token,Map.of("operationId",op,"scene","clinic-a"));
        assertEquals(200,needs.getStatusCode().value(),needs.getBody().toString());
        assertEquals("NAME_REQUIRED",needs.getBody().path("status").asText());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM clinic_patient"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM role"));
        assertTrue(sessions.validate(token).isPresent());
        var entered=call(HttpMethod.POST,"/api/member/enter-clinic",token,Map.of("operationId",op,"scene","clinic-a","name"," 小李 "));
        assertEquals(200,entered.getStatusCode().value(),entered.getBody().toString());
        assertTrue(sessions.validate(token).isEmpty());
        String member=entered.getBody().path("token").asText();
        var own=call(HttpMethod.GET,"/api/member/me",member,null);
        assertEquals(200,own.getStatusCode().value(),own.getBody().toString());
        assertEquals(java.util.Set.of("patientId","name","phoneTail","tenantName","roleType","verificationSource","proxy","canPoints"),fieldNames(own.getBody()));
        assertEquals("小李",own.getBody().path("name").asText());
        assertEquals("2002",own.getBody().path("phoneTail").asText());
        assertEquals(java.util.List.of("MEMBER:REGISTER"),queryStrings("SELECT actor_role||':'||action FROM patient_history"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM point_account"));
        assertEquals(403,call(HttpMethod.GET,"/api/clinic/patients",member,null).getStatusCode().value());
        assertEquals(401,call(HttpMethod.POST,"/api/member/enter-clinic",token,Map.of("operationId",op,"scene","clinic-a")).getStatusCode().value());
    }
    private String enter(String platform,String name) {
        var r=call(HttpMethod.POST,"/api/member/enter-clinic",platform,Map.of("operationId",java.util.UUID.randomUUID().toString(),"scene","clinic-a","name",name));
        assertEquals(200,r.getStatusCode().value(),r.getBody().toString()); return r.getBody().path("token").asText();
    }
    @Test void phoneChangeInvalidatesProofInItsTransactionAndChangingBackCannotReviveIt() throws Exception {
        clinics();String member=enter(authorize("13800002003","wx-three"),"王五");
        assertEquals(200,call(HttpMethod.POST,"/api/identity/phone",member,Map.of("newPhone","13800002004")).getStatusCode().value());
        assertEquals(java.util.List.of("INVALID"),queryStrings("SELECT status FROM member_authorization"));
        assertEquals(401,call(HttpMethod.GET,"/api/member/me",member,null).getStatusCode().value());
        var login=call(HttpMethod.POST,"/api/auth/miniapp/session",null,Map.of("code","dev:openid:wx-three"));
        assertEquals(200,login.getStatusCode().value());
        String platform=login.getBody().path("token").asText();
        assertEquals(200,call(HttpMethod.POST,"/api/identity/phone",platform,Map.of("newPhone","13800002003")).getStatusCode().value());
        assertEquals(403,call(HttpMethod.POST,"/api/member/enter-clinic",platform,Map.of("operationId","enter-after-change","scene","clinic-a")).getStatusCode().value());
        assertEquals(java.util.List.of("13800002003"),queryStrings("SELECT registered_phone FROM clinic_patient"));
    }
    private String owner() throws Exception {
        exec("INSERT INTO identity(phone,status) VALUES ('13800001001','ACTIVE')");
        long id=Long.parseLong(queryStrings("SELECT id FROM identity WHERE phone='13800001001'").get(0));
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+id+",1,'OWNER','ACTIVE')");
        return sessions.issue(new com.loopbase.kernel.identity.service.SessionService.IssueSpec(id,com.loopbase.kernel.identity.domain.SessionKind.TENANT,false,1L,
                com.loopbase.kernel.identity.domain.RoleType.OWNER,0L,0L,com.loopbase.kernel.identity.domain.SessionChannel.MINIAPP,"owner")).token();
    }
    @Test void ownerRevokesOnlyMemberAndExplicitRestoreUsesLargerHistoricalVersion() throws Exception {
        clinics();String owner=owner();String member=enter(authorize("13800002005","wx-five"),"客户甲");
        long patient=call(HttpMethod.GET,"/api/member/me",member,null).getBody().path("patientId").asLong();
        long id=Long.parseLong(queryStrings("SELECT identity_id FROM clinic_patient WHERE id="+patient).get(0));
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES ("+id+",1,'FRONTDESK','ACTIVE')");
        String staff=sessions.issue(new com.loopbase.kernel.identity.service.SessionService.IssueSpec(id,com.loopbase.kernel.identity.domain.SessionKind.TENANT,false,1L,
                com.loopbase.kernel.identity.domain.RoleType.FRONTDESK,0L,0L,com.loopbase.kernel.identity.domain.SessionChannel.MINIAPP,"wx-five")).token();
        String path="/api/clinic/patients/"+patient+"/member-access";
        var stop=Map.of("operationId","stop-customer-0001","action","REVOKE","reason"," 本人要求停止 ");
        var r=call(HttpMethod.POST,path,owner,stop);assertEquals(200,r.getStatusCode().value(),r.getBody().toString());
        assertEquals("DISABLED",r.getBody().path("status").asText());
        assertEquals(401,call(HttpMethod.GET,"/api/member/me",member,null).getStatusCode().value());
        assertEquals(200,call(HttpMethod.GET,"/api/clinic/patients",staff,null).getStatusCode().value());
        assertEquals(403,call(HttpMethod.GET,path,staff,null).getStatusCode().value());
        assertEquals(200,call(HttpMethod.POST,path,owner,Map.of("operationId","stop-customer-0001","action","REVOKE","reason","本人要求停止")).getStatusCode().value());
        assertEquals(409,call(HttpMethod.POST,path,owner,Map.of("operationId","stop-customer-0001","action","REVOKE","reason","其他原因")).getStatusCode().value());
        String platform=authorize("13800002005","wx-five");
        assertEquals(403,call(HttpMethod.POST,"/api/member/enter-clinic",platform,Map.of("operationId","blocked-enter-0001","scene","clinic-a")).getStatusCode().value());
        r=call(HttpMethod.POST,path,owner,Map.of("operationId","restore-customer-0001","action","RESTORE","reason","本人要求恢复"));
        assertEquals(200,r.getStatusCode().value(),r.getBody().toString());
        assertEquals(java.util.List.of("DISABLED:1","ACTIVE:2"),queryStrings("SELECT status||':'||version FROM role WHERE identity_id="+id+" AND role_type='MEMBER' ORDER BY id"));
        assertEquals(401,call(HttpMethod.GET,"/api/member/me",member,null).getStatusCode().value());
        String next=enter(platform,"不能覆盖");assertEquals("客户甲",call(HttpMethod.GET,"/api/member/me",next,null).getBody().path("name").asText());
        assertEquals(2,r.getBody().path("history").size());
        assertEquals("OWNER",call(HttpMethod.GET,"/api/clinic/patients/"+patient+"/history",owner,null).getBody().get(0).path("actorRole").asText());
    }
    @ParameterizedTest @CsvSource({"PLATFORM,PC,false","PLATFORM,MINIAPP,true","PLATFORM_ADMIN,MINIAPP,false","TENANT,MINIAPP,false"})
    void enterRequiresOrdinaryFullMiniappPlatform(SessionKind kind,SessionChannel channel,boolean restricted) throws Exception {
        clinics();exec("INSERT INTO identity(phone,status) VALUES ('13800003001','ACTIVE')");
        if(kind==SessionKind.PLATFORM_ADMIN)exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        if(kind==SessionKind.TENANT)exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE')");
        String token=sessions.issue(new SessionService.IssueSpec(1L,kind,restricted,kind==SessionKind.TENANT?1L:null,kind==SessionKind.TENANT?RoleType.OWNER:null,0L,0L,channel,"matrix")).token();
        assertEquals(403,call(HttpMethod.POST,"/api/member/enter-clinic",token,Map.of("operationId","matrix-enter-01","scene","clinic-a")).getStatusCode().value());
        assertEquals(403,call(HttpMethod.GET,"/api/member/clinics",token,null).getStatusCode().value());
    }
    @ParameterizedTest @ValueSource(strings={"phone","openid","identityId","patientId","tenantId","role","authorized"})
    void clientClaimsNeverCreateAuthorization(String field) throws Exception {
        clinics();var f=new java.util.HashMap<String,Object>(Map.of("operationId","claims-authorize-01","scene","clinic-a","loginCode","not-code","phoneAuthorizationCode","not-phone"));f.put(field,"forged");
        assertEquals(400,call(HttpMethod.POST,"/api/member/authorize",null,f).getStatusCode().value());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM identity"));
        verify(provider,never()).exchange(anyString(),anyString());
    }
    @Test void completedAuthorizationNeverExchangesMaterialsAgainOrReturnsOldToken() throws Exception {
        clinics();String n=java.util.UUID.randomUUID().toString();
        provider.register(new com.loopbase.channel.wechat.LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p","replay-wx","13800003002","wp22-local"));
        var f=new java.util.HashMap<String,Object>(Map.of("operationId",n,"scene","clinic-a","loginCode",n+"-l","phoneAuthorizationCode",n+"-p"));
        assertEquals(200,call(HttpMethod.POST,"/api/member/authorize",null,f).getStatusCode().value());
        var replay=call(HttpMethod.POST,"/api/member/authorize",null,f);
        assertEquals(409,replay.getStatusCode().value());assertEquals("operation_completed_reauthenticate",replay.getBody().path("error").asText());assertFalse(replay.getBody().has("token"));
        verify(provider,times(1)).exchange(n+"-l",n+"-p");
        f.put("scene","clinic-b");assertEquals(409,call(HttpMethod.POST,"/api/member/authorize",null,f).getStatusCode().value());
        f.put("scene","clinic-a");f.put("operationId",n+"-new");assertEquals(401,call(HttpMethod.POST,"/api/member/authorize",null,f).getStatusCode().value());
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM session"));
    }
    private void injectFailure(String table,String event,String condition) throws Exception {
        exec("CREATE FUNCTION wp22_fail() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF "+condition+" THEN RAISE EXCEPTION 'wp22 injected failure'; END IF; RETURN NEW; END $$");
        exec("CREATE TRIGGER wp22_failure BEFORE "+event+" ON "+table+" FOR EACH ROW EXECUTE FUNCTION wp22_fail()");
    }
    private void removeFailure(String table) throws Exception {exec("DROP TRIGGER wp22_failure ON "+table);exec("DROP FUNCTION wp22_fail()");}
    @ParameterizedTest @ValueSource(strings={"wechat_credential","member_authorization","session","member_operation"})
    void authorizeRollbackDoesNotResurrectConsumedExternalMaterials(String table) throws Exception {
        clinics();String n=java.util.UUID.randomUUID().toString();
        provider.register(new com.loopbase.channel.wechat.LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p","rollback-wx","13800003003","wp22-local"));
        var f=new java.util.HashMap<String,Object>(Map.of("operationId",n,"scene","clinic-a","loginCode",n+"-l","phoneAuthorizationCode",n+"-p"));
        injectFailure(table,"INSERT","true");
        try {assertEquals(500,call(HttpMethod.POST,"/api/member/authorize",null,f).getStatusCode().value());}
        finally {removeFailure(table);}
        for(String t:java.util.List.of("identity","wechat_credential","member_authorization","session","member_operation"))assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM "+t),t);
        f.put("operationId",n+"-fresh");assertEquals(401,call(HttpMethod.POST,"/api/member/authorize",null,f).getStatusCode().value());
    }
    @ParameterizedTest @CsvSource({"role,INSERT,true","clinic_patient,INSERT,true","patient_history,INSERT,true","member_patient_link,INSERT,true","session,UPDATE,NEW.revoked","session,INSERT,NEW.kind='TENANT'","member_operation,INSERT,NEW.action='ENTER'"})
    void everyEnterWriteRollsBackTogetherAndPreservesStageOne(String table,String event,String condition) throws Exception {
        clinics();String token=authorize("13800003004","enter-rollback-wx");
        injectFailure(table,event,condition);
        try {assertEquals(500,call(HttpMethod.POST,"/api/member/enter-clinic",token,Map.of("operationId","rollback-enter-01","scene","clinic-a","name","本人")).getStatusCode().value());}
        finally {removeFailure(table);}
        for(String t:java.util.List.of("role","clinic_patient","patient_history","member_patient_link"))assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM "+t),t);
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM member_authorization WHERE status='VALID'"));
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM session WHERE revoked=false AND kind='PLATFORM'"));
        assertTrue(sessions.validate(token).isPresent());
    }
    @ParameterizedTest @ValueSource(strings={"proof-status","proof-version","link","credential-status","credential-openid","credential-owner","credential-application","phone","role-version","role-status","tenant-version","tenant-status","identity-status"})
    void everyProofDimensionIsCheckedByReadValidationAndRenewal(String change) throws Exception {
        clinics();String token=enter(authorize("13800003005","dimensions-wx"),"本人");
        long source=sessions.validate(token).orElseThrow().sessionId();
        String expiry=queryStrings("SELECT expires_at::text FROM session WHERE id="+source).get(0);
        switch(change) {
            case "proof-status"->exec("UPDATE member_authorization SET status='INVALID',version=version+1");
            case "proof-version"->exec("UPDATE member_authorization SET version=version+1");
            case "link"->exec("DELETE FROM member_patient_link");
            case "credential-status"->exec("UPDATE wechat_credential SET status='UNBOUND'");
            case "credential-openid"->exec("UPDATE wechat_credential SET openid='changed'");
            case "credential-owner"->{exec("INSERT INTO identity(phone,status) VALUES ('13800003998','ACTIVE')");exec("UPDATE wechat_credential SET identity_id=2");}
            case "credential-application"->exec("UPDATE wechat_credential SET application='OFFICE_ACCOUNT'");
            case "phone"->exec("UPDATE identity SET phone='13800003999'");
            case "role-version"->exec("UPDATE role SET version=version+1 WHERE role_type='MEMBER'");
            case "role-status"->exec("UPDATE role SET status='DISABLED' WHERE role_type='MEMBER'");
            case "tenant-version"->exec("UPDATE tenant SET version=version+1 WHERE id=1");
            case "tenant-status"->exec("UPDATE tenant SET status='DISABLED' WHERE id=1");
            case "identity-status"->exec("UPDATE identity SET status='MERGED'");
        }
        assertTrue(sessions.validate(token).isEmpty(),change);assertNull(sessions.renew(source),change);
        assertEquals(401,call(HttpMethod.GET,"/api/member/me",token,null).getStatusCode().value());
        assertEquals(java.util.List.of(expiry),queryStrings("SELECT expires_at::text FROM session WHERE id="+source));
    }
    @Test void verifiedAdminEntryIsOrdinaryPlatformAndReloginRecoveryRespectsActualKind() throws Exception {
        clinics();exec("INSERT INTO identity(phone,status) VALUES ('13800003006','ACTIVE')");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        String platform=authorize("13800003006","admin-member-wx");
        assertEquals(SessionKind.PLATFORM,sessions.validate(platform).orElseThrow().kind());
        String member=enter(platform,"管理员本人");
        var login=call(HttpMethod.POST,"/api/auth/miniapp/session",null,Map.of("code","dev:openid:admin-member-wx"));
        assertEquals("PLATFORM_ADMIN",login.getBody().path("kind").asText());assertEquals(0,login.getBody().path("merchants").size());
        String admin=login.getBody().path("token").asText();
        assertEquals(403,call(HttpMethod.POST,"/api/member/enter-clinic",admin,Map.of("operationId","admin-cannot-enter","scene","clinic-a")).getStatusCode().value());
        String p2=authorize("13800003006","admin-member-wx");
        assertEquals(1,call(HttpMethod.GET,"/api/member/clinics",p2,null).getBody().path("clinics").size());
        enter(p2,"不能覆盖");
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM clinic_patient"));
        assertEquals(200,call(HttpMethod.GET,"/api/member/me",member,null).getStatusCode().value());
    }
    @Test void prebuiltProfileAndPendingStaffInvitationAreUntouchedByAuthorization() throws Exception {
        clinics();String owner=owner();
        var created=call(HttpMethod.POST,"/api/clinic/patients",owner,Map.of("operationId","prebuild-customer-01","name","内部姓名","phone","13800003007","note","内部情况"));
        assertEquals(200,created.getStatusCode().value());
        exec("INSERT INTO invitation(tenant_id,phone,role_type,status,created_by_identity_id) VALUES (1,'13800003007','FRONTDESK','PENDING',1)");
        String p=authorize("13800003007","prebuilt-wx");
        assertEquals(java.util.List.of("PENDING"),queryStrings("SELECT status FROM invitation"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_patient_link"));
        assertEquals(java.util.List.of("内部姓名"),queryStrings("SELECT name FROM clinic_patient"));
        String m=enter(p,"不能覆盖");
        var own=call(HttpMethod.GET,"/api/member/me?patientId=999&tenantId=2",m,null);
        assertEquals("内部姓名",own.getBody().path("name").asText());assertFalse(own.getBody().has("note"));
        assertEquals(403,call(HttpMethod.GET,"/api/clinic/patients/1/point",m,null).getStatusCode().value());
        assertEquals(403,call(HttpMethod.GET,"/api/clinic/patients/1/history",m,null).getStatusCode().value());
    }
    @ParameterizedTest @ValueSource(strings={"other-openid","other-app","openid-owned","current-phone-mismatch"})
    void authorizationCannotReplaceCredentialsOrChangeCurrentPhone(String conflict) throws Exception {
        clinics();exec("INSERT INTO identity(phone,status) VALUES ('13800003008','ACTIVE')");
        String supplied="mine";
        switch(conflict) {
            case "other-openid"->exec("INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (1,'MINIAPP','old','ACTIVE')");
            case "other-app"->exec("INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (1,'OFFICE_ACCOUNT','old','ACTIVE')");
            case "openid-owned","current-phone-mismatch"->{exec("INSERT INTO identity(phone,status) VALUES ('13800003009','ACTIVE')");exec("INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (2,'MINIAPP','mine','ACTIVE')");}
        }
        var f=authorizationForm("13800003008",supplied);
        assertEquals(409,call(HttpMethod.POST,"/api/member/authorize",null,f).getStatusCode().value());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_authorization"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM session"));
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM wechat_credential"));
    }
    private Map<String,Object> authorizationForm(String phone,String openid) {
        String n=java.util.UUID.randomUUID().toString();provider.register(new com.loopbase.channel.wechat.LocalMemberPhoneAuthorization.Fixture(n,n+"-l",n+"-p",openid,phone,"wp22-local"));
        return Map.of("operationId",n,"scene","clinic-a","loginCode",n+"-l","phoneAuthorizationCode",n+"-p");
    }
    @Test void missingProofUnknownSceneAndOtherClinicNeverGrantSelfAccess() throws Exception {
        clinics();String p=authorize("13800003010","scene-wx");
        assertEquals(403,call(HttpMethod.POST,"/api/member/enter-clinic",p,Map.of("operationId","wrong-scene-enter","scene","clinic-b","name","本人")).getStatusCode().value());
        var bad=new java.util.HashMap<>(authorizationForm("13800003010","scene-wx"));bad.put("scene","unknown-clinic");
        assertEquals(400,call(HttpMethod.POST,"/api/member/authorize",null,bad).getStatusCode().value());
        exec("UPDATE tenant SET status='DISABLED' WHERE id=1");
        assertEquals(403,call(HttpMethod.POST,"/api/member/authorize",null,authorizationForm("13800003010","scene-wx")).getStatusCode().value());
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM clinic_patient"));
    }
    @Test void ordinaryLoginAndDeclaredPhoneAreNotProofAndLegacyMemberSessionsFailClosed() throws Exception {
        clinics();var old=call(HttpMethod.POST,"/api/auth/miniapp/bind",null,Map.of("code","dev:openid:old-claim","phone","13800003011"));
        String token=old.getBody().path("token").asText();
        assertEquals(403,call(HttpMethod.POST,"/api/member/enter-clinic",token,Map.of("operationId","old-claim-enter","scene","clinic-a","name","本人")).getStatusCode().value());
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'MEMBER','ACTIVE')");
        String legacy=sessions.issue(new SessionService.IssueSpec(1L,SessionKind.TENANT,false,1L,RoleType.MEMBER,0L,0L,SessionChannel.MINIAPP,"old-claim")).token();
        assertTrue(sessions.validate(legacy).isEmpty());assertEquals(401,call(HttpMethod.GET,"/api/member/me",legacy,null).getStatusCode().value());
    }
    @Test void unbindAndMergeInvalidateProofsWithOriginalAuditTransaction() throws Exception {
        clinics();String owner=owner();exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        authorize("13800003012","unbind-wx");long credential=db.queryForObject("SELECT id FROM wechat_credential WHERE openid='unbind-wx'",Long.class);
        injectFailure("admin_audit","INSERT","true");
        try{assertThrows(RuntimeException.class,()->unbinds.unbind(credential,"IN_PERSON_VERIFICATION","现场核对",1L));}finally{removeFailure("admin_audit");}
        assertEquals(java.util.List.of("VALID"),queryStrings("SELECT status FROM member_authorization"));
        unbinds.unbind(credential,"IN_PERSON_VERIFICATION","现场核对",1L);
        assertEquals(java.util.List.of("INVALID"),queryStrings("SELECT status FROM member_authorization"));
        authorize("13800003012","unbind-wx");
        assertEquals(java.util.List.of("2"),queryStrings("SELECT count(*) FROM member_authorization"));
        exec("INSERT INTO identity(phone,status) VALUES ('13800003013','ACTIVE')");
        injectFailure("admin_audit","INSERT","true");
        try{assertThrows(RuntimeException.class,()->merges.merge("13800003012","13800003013",1L));}finally{removeFailure("admin_audit");}
        assertEquals(java.util.List.of("VALID"),queryStrings("SELECT status FROM member_authorization WHERE id=2"));
        merges.merge("13800003012","13800003013",1L);
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_authorization WHERE status='VALID'"));
    }
    @ParameterizedTest @ValueSource(strings={"tenant","admin_audit"})
    void tenantEnableAndItsEarlierAuditStillRollbackTogether(String table) throws Exception {
        clinics();owner();exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        exec("UPDATE tenant SET status='DISABLED',version=4 WHERE id=1");
        injectFailure(table,table.equals("tenant")?"UPDATE":"INSERT","true");
        try{assertThrows(RuntimeException.class,()->tenants.enableTenant(1L,1L));}finally{removeFailure(table);}
        assertEquals(java.util.List.of("DISABLED:4"),queryStrings("SELECT status||':'||version FROM tenant WHERE id=1"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM admin_audit"));
    }
    @Test void proofLinksCannotCrossIdentityOrClinicAndMemberCannotWriteStaffHistory() throws Exception {
        clinics();String one=enter(authorize("13800003014","one-link-wx"),"甲"),two=enter(authorize("13800003015","two-link-wx"),"乙");
        long firstProof=db.queryForObject("SELECT min(id) FROM member_authorization",Long.class);
        exec("DELETE FROM member_patient_link WHERE authorization_id="+firstProof);
        assertThrows(java.sql.SQLException.class,()->exec("INSERT INTO member_patient_link(authorization_id,identity_id,tenant_id,patient_id) VALUES ("+firstProof+",2,1,2)"));
        assertThrows(java.sql.SQLException.class,()->exec("INSERT INTO member_patient_link(authorization_id,identity_id,tenant_id,patient_id) VALUES ("+firstProof+",1,2,1)"));
        assertThrows(java.sql.SQLException.class,()->exec("INSERT INTO patient_history(tenant_id,patient_id,actor_id,actor_role,action,form,after_data) VALUES (1,1,1,'MEMBER','CONTACT','{}','{}')"));
        assertEquals(401,call(HttpMethod.GET,"/api/member/me",one,null).getStatusCode().value());
        assertEquals(200,call(HttpMethod.GET,"/api/member/me",two,null).getStatusCode().value());
    }
    @Test void firstBindAlertRunsOnlyAfterCommitAndItsFailureCannotRollbackAuthorization() throws Exception {
        clinics();var form=jsonNode(authorizationForm("13800003016","alert-wx"));
        try(var alerts=mockStatic(PlatformAlerts.class)) {
            alerts.when(()->PlatformAlerts.firstBindCompleted(anyLong(),anyString(),anyString())).thenAnswer(inv->{
                assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
                assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM member_operation WHERE action='AUTHORIZE'"));
                throw new IllegalStateException("alert unavailable");
            });
            assertEquals("AUTHORIZED",authorizations.authorize(form).get("status"));
            alerts.verify(()->PlatformAlerts.firstBindCompleted(anyLong(),anyString(),anyString()),times(1));
        }
        assertEquals(java.util.List.of("1"),queryStrings("SELECT count(*) FROM session"));
    }
    private JsonNode jsonNode(Object value) {return new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(value);}
    @ParameterizedTest @ValueSource(strings={"timeout","unknown"})
    void unavailableProviderCannotEnterAnyBindingTransaction(String failure) throws Exception {
        clinics();var form=authorizationForm("13800003017","unavailable-wx");
        doAnswer(inv->{assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());throw new MemberAccessException(401,"本次授权结果未能确认，请重新授权");})
                .when(provider).exchange((String)form.get("loginCode"),(String)form.get("phoneAuthorizationCode"));
        assertEquals(401,call(HttpMethod.POST,"/api/member/authorize",null,form).getStatusCode().value(),failure);
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM identity"));
        assertEquals(java.util.List.of("0"),queryStrings("SELECT count(*) FROM member_operation"));
    }
}
