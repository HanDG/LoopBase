package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.AbstractPostgresIT;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import java.util.*;
import java.time.Duration;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

/** WP5.1 approved seam: clinic HTTP plus independent PG invariants/failure controls. */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase", "spring.datasource.password=loopbase"})
class ClinicPointIT extends AbstractPostgresIT {
    @Autowired TestRestTemplate rest;
    @Autowired SessionService sessions;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired com.loopbase.kernel.ledger.PointService points;
    @Autowired com.loopbase.kernel.memory.PatientService patients;
    @Autowired com.loopbase.kernel.identity.service.RoleService roles;
    @Autowired com.loopbase.kernel.identity.service.TenantService tenants;
    @Autowired com.loopbase.kernel.identity.service.MergeService merges;
    @Autowired com.fasterxml.jackson.databind.ObjectMapper json;

    private String staff(String phone, String clinic, RoleType role) throws Exception {
        exec("INSERT INTO identity(phone,status) VALUES ('" + phone + "','ACTIVE')");
        long identity = Long.parseLong(queryStrings("SELECT id FROM identity WHERE phone='" + phone + "'").get(0));
        exec("INSERT INTO tenant(name,business_type,status) VALUES ('" + clinic + "','CLINIC','ACTIVE')");
        long tenant = Long.parseLong(queryStrings("SELECT id FROM tenant WHERE name='" + clinic + "'").get(0));
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (" + identity + "," + tenant + ",'" + role + "','ACTIVE')");
        return sessions.issue(new SessionService.IssueSpec(identity, SessionKind.TENANT, false,
                tenant, role, 0L, 0L, SessionChannel.MINIAPP, "point-test-" + phone)).token();
    }
    private ResponseEntity<JsonNode> call(HttpMethod method, String path, String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) headers.setBearerAuth(token);
        return rest.exchange("/api/clinic" + path, method, new HttpEntity<>(body, headers), JsonNode.class);
    }
    private Map<String, Object> form() {
        var f = new LinkedHashMap<String, Object>(); f.put("operationId", UUID.randomUUID().toString()); return f;
    }
    private long patient(String token, String name, String phone, Long referrer) {
        var f = form(); f.put("name", name); f.put("phone", phone); f.put("referrerId", referrer);
        var saved = call(HttpMethod.POST, "/patients", token, f);
        assertEquals(200, saved.getStatusCode().value(), saved.toString());
        return saved.getBody().path("id").asLong();
    }
    private Map<String, Object> reward(long consumer, Long direct, Long indirect, String a, String b) {
        var f = form(); f.put("consumerPatientId", consumer); f.put("expectedDirectPatientId", direct);
        f.put("expectedIndirectPatientId", indirect);
        if (a != null) f.put("directPoints", a); if (b != null) f.put("indirectPoints", b); return f;
    }
    private String balance(String token, long id) {
        var read = call(HttpMethod.GET, "/patients/" + id + "/point", token, null);
        assertEquals(200, read.getStatusCode().value(), read.toString()); return read.getBody().path("balance").asText();
    }
    private Map<String,Object> adjustment(String direction,String points,String reason,Long original) {
        var f=form();f.put("direction",direction);f.put("points",points);f.put("reason",reason);
        if(original!=null)f.put("originalRewardEntryId",original);return f;
    }
    private String dentist() throws Exception {
        exec("INSERT INTO identity(phone,status) VALUES ('13800001002','ACTIVE')");
        exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (2,1,'FRONTDESK','ACTIVE')");
        return sessions.issue(new SessionService.IssueSpec(2L,SessionKind.TENANT,false,1L,RoleType.FRONTDESK,0L,0L,SessionChannel.MINIAPP,"dentist")).token();
    }
    private Map<String,Object> setting(boolean allow) {var f=form();f.put("allowDentistViewPoints",allow);return f;}
    private com.loopbase.kernel.ledger.PointService.Context context(String token) {
        var s=sessions.validate(token).orElseThrow();return new com.loopbase.kernel.ledger.PointService.Context(s.sessionId(),s.identityId(),s.tenantId());
    }
    private void conserved() throws Exception {
        assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM point_account a WHERE a.balance <> (SELECT COALESCE(sum(e.delta),0) FROM point_entry e WHERE e.tenant_id=a.tenant_id AND e.patient_id=a.patient_id)"));
    }

    @Test
    void ownerRegistersBothRecipientsAsOneItemAndReadsPersistentBalances() throws Exception {
        String owner = staff("13800001001", "甲诊所", RoleType.OWNER);
        long wang = patient(owner, "王五", "13800002001", null);
        long zhang = patient(owner, "张三", "13800002002", wang);
        long li = patient(owner, "李四", "13800002003", zhang);
        var saved = call(HttpMethod.POST, "/rewards", owner, reward(li, zhang, wang, "20", "10"));
        assertEquals(200, saved.getStatusCode().value(), saved.toString());
        assertEquals(2, saved.getBody().path("entries").size());
        assertEquals("20", balance(owner, zhang)); assertEquals("10", balance(owner, wang));
        assertEquals("0", balance(owner, li));
        var history = call(HttpMethod.GET, "/patients/" + li + "/rewards", owner, null).getBody();
        assertEquals(1, history.path("items").size());
        assertEquals(saved.getBody().path("id"), history.path("items").get(0).path("id"));
    }

    @Test
    void correctionsAppendReasonsAndPreserveOriginalRewardAndNonnegativeBalance() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long zhang=patient(owner,"张三","13800002001",null),li=patient(owner,"李四","13800002002",zhang);
        var original=call(HttpMethod.POST,"/rewards",owner,reward(li,zhang,null,"20",null)).getBody();
        long entry=original.path("entries").get(0).path("id").asLong();
        String path="/patients/"+zhang+"/point-adjustments";
        assertEquals(200,call(HttpMethod.POST,path,owner,adjustment("ADD","10","误录少给10",entry)).getStatusCode().value());
        assertEquals("30",balance(owner,zhang));
        assertEquals(200,call(HttpMethod.POST,path,owner,adjustment("DEDUCT","5","核对后扣减5",entry)).getStatusCode().value());
        assertEquals("25",balance(owner,zhang));
        assertEquals(409,call(HttpMethod.POST,path,owner,adjustment("DEDUCT","26","超出余额",entry)).getStatusCode().value());
        assertEquals(400,call(HttpMethod.POST,path,owner,adjustment("ADD","1","  ",entry)).getStatusCode().value());
        assertEquals("25",balance(owner,zhang));
        var read=call(HttpMethod.GET,"/point-entries/"+entry,owner,null).getBody();
        assertEquals("20",read.path("delta").asText());assertEquals(2,read.path("adjustments").size());
        assertEquals("核对后扣减5",read.path("adjustments").get(0).path("operation").path("source").path("reason").asText());
        assertEquals(3,call(HttpMethod.GET,"/patients/"+zhang+"/point-entries",owner,null).getBody().path("items").size());
        assertEquals(200,call(HttpMethod.POST,path,owner,adjustment("DEDUCT","25","归零",null)).getStatusCode().value());
        assertEquals("0",balance(owner,zhang));
    }

    @Test
    void optionalLevelsAndStrictIntegerInputDoNotCreateSkippedAccounts() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long wang=patient(owner,"王五","13800002001",null),zhang=patient(owner,"张三","13800002002",wang),li=patient(owner,"李四","13800002003",zhang);
        assertEquals("0",balance(owner,li));assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM point_account"));
        for(String bad:List.of("0","-1","10.5","1e3","abc","9223372036854775808")) {
            assertEquals(400,call(HttpMethod.POST,"/rewards",owner,reward(li,zhang,wang,bad,null)).getStatusCode().value(),bad);
        }
        var wrong=reward(li,zhang,wang,null,null);wrong.put("directPoints",20);
        assertEquals(400,call(HttpMethod.POST,"/rewards",owner,wrong).getStatusCode().value());
        assertEquals(400,call(HttpMethod.POST,"/rewards",owner,reward(li,zhang,wang,null,null)).getStatusCode().value());
        assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM point_account"));
        assertEquals(200,call(HttpMethod.POST,"/rewards",owner,reward(li,zhang,wang,null,"10")).getStatusCode().value());
        assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM point_account"));
        assertEquals("0",balance(owner,zhang));assertEquals("10",balance(owner,wang));
        assertEquals(400,call(HttpMethod.POST,"/rewards",owner,reward(wang,null,null,"10",null)).getStatusCode().value());
        assertEquals(400,call(HttpMethod.POST,"/rewards",owner,reward(zhang,wang,null,null,"10")).getStatusCode().value());
        conserved();
    }

    @Test
    void equivalentEffectivePayloadsReplayAndKeepOriginalStoredForms() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long z=patient(owner,"张三","13800002001",null),li=patient(owner,"李四","13800002002",z);
        var rewardForm=reward(li,z,null,"20",null);rewardForm.put("note"," 本次核对 ");
        var first=call(HttpMethod.POST,"/rewards",owner,rewardForm);
        assertEquals(200,first.getStatusCode().value());
        var retry=new LinkedHashMap<>(rewardForm);retry.put("note","本次核对");
        var replay=call(HttpMethod.POST,"/rewards",owner,retry);
        assertEquals(200,replay.getStatusCode().value(),"Trimmed note must replay the same effective reward");
        assertEquals(first.getBody(),replay.getBody());
        assertEquals(List.of(" 本次核对 "),queryStrings("SELECT payload->'form'->>'note' FROM point_operation WHERE id="+first.getBody().path("id").asLong()));

        var adjust=adjustment(" ADD ","1"," 调整核对 ",null);adjust.put("originalRewardEntryId",null);
        String path="/patients/"+z+"/point-adjustments";
        var adjusted=call(HttpMethod.POST,path,owner,adjust);assertEquals(200,adjusted.getStatusCode().value());
        var adjustRetry=new LinkedHashMap<>(adjust);adjustRetry.put("direction","ADD");adjustRetry.put("reason","调整核对");
        adjustRetry.put("historicalOutstanding",false);adjustRetry.remove("originalRewardEntryId");
        var adjustedReplay=call(HttpMethod.POST,path,owner,adjustRetry);
        assertEquals(200,adjustedReplay.getStatusCode().value(),"Trimmed text and default options must replay");
        assertEquals(adjusted.getBody(),adjustedReplay.getBody());
        adjustRetry.put("reason","实质不同原因");
        assertEquals(409,call(HttpMethod.POST,path,owner,adjustRetry).getStatusCode().value());

        var optional=reward(li,z,null,"20",null);optional.put("note","  ");optional.put("indirectPoints",null);
        var optionalSaved=call(HttpMethod.POST,"/rewards",owner,optional);assertEquals(200,optionalSaved.getStatusCode().value());
        for(String note:Arrays.asList(null,"")) {
            var equivalent=new LinkedHashMap<>(optional);equivalent.remove("indirectPoints");equivalent.remove("note");
            if(note!=null)equivalent.put("note",note);
            assertEquals(optionalSaved.getBody(),call(HttpMethod.POST,"/rewards",owner,equivalent).getBody());
        }
        var toggle=setting(true);String key=(String)toggle.get("operationId");toggle.put("operationId"," "+key+" ");
        var settingSaved=call(HttpMethod.PUT,"/point-settings",owner,toggle);assertEquals(200,settingSaved.getStatusCode().value());
        toggle.put("operationId",key);
        assertEquals(settingSaved.getBody(),call(HttpMethod.PUT,"/point-settings",owner,toggle).getBody());
        assertEquals("41",balance(owner,z));
        assertEquals(List.of("4"),queryStrings("SELECT count(*) FROM point_operation"));
        assertEquals(List.of("3"),queryStrings("SELECT count(*) FROM point_entry"));conserved();
    }

    @Test
    void sameOperationReplaysButExplicitNewRewardsAndCorrectedRelationsKeepSeparateFacts() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long a=patient(owner,"张三","13800002001",null),b=patient(owner,"王五","13800002002",null),li=patient(owner,"李四","13800002003",a);
        var first=reward(li,a,null,"30",null);var saved=call(HttpMethod.POST,"/rewards",owner,first).getBody();
        assertEquals(saved,call(HttpMethod.POST,"/rewards",owner,first).getBody());
        var changed=new LinkedHashMap<>(first);changed.put("directPoints","31");
        assertEquals(409,call(HttpMethod.POST,"/rewards",owner,changed).getStatusCode().value());
        var sameIdAction=adjustment("ADD","30","另一动作",null);sameIdAction.put("operationId",first.get("operationId"));
        assertEquals(409,call(HttpMethod.POST,"/patients/"+a+"/point-adjustments",owner,sameIdAction).getStatusCode().value());
        assertEquals(200,call(HttpMethod.POST,"/rewards",owner,reward(li,a,null,"30",null)).getStatusCode().value());
        assertEquals("60",balance(owner,a));
        var change=form();change.put("referrerId",b);assertEquals(200,call(HttpMethod.PUT,"/patients/"+li+"/referrer",owner,change).getStatusCode().value());
        assertEquals(saved,call(HttpMethod.POST,"/rewards",owner,first).getBody());
        assertEquals(409,call(HttpMethod.POST,"/rewards",owner,reward(li,a,null,"30",null)).getStatusCode().value());
        assertEquals("60",balance(owner,a));assertEquals("0",balance(owner,b));
        assertEquals(200,call(HttpMethod.POST,"/rewards",owner,reward(li,b,null,"30",null)).getStatusCode().value());
        assertEquals("60",balance(owner,a));assertEquals("30",balance(owner,b));
        var detail=call(HttpMethod.GET,"/rewards/"+saved.path("id").asLong(),owner,null).getBody();
        assertEquals(a,detail.path("source").path("direct").path("id").asLong());
        assertEquals(200,call(HttpMethod.POST,"/patients/"+a+"/point-adjustments",owner,adjustment("DEDUCT","30","原领取人另行处理",saved.path("entries").get(0).path("id").asLong())).getStatusCode().value());
        assertEquals("30",balance(owner,a));assertEquals(3,call(HttpMethod.GET,"/patients/"+li+"/rewards",owner,null).getBody().path("items").size());
        conserved();
    }

    @Test
    void dentistViewSwitchNeverAllowsWritesOrLeaksItsAudit() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER),dentist=dentist();
        long p=patient(owner,"张三","13800002001",null),li=patient(owner,"李四","13800002002",p);
        var saved=call(HttpMethod.POST,"/rewards",owner,reward(li,p,null,"20",null)).getBody();
        long entry=saved.path("entries").get(0).path("id").asLong();
        var readPaths=List.of("/patients/"+p+"/point","/patients/"+p+"/point-entries","/point-entries/"+entry,"/patients/"+li+"/rewards","/patients/"+li+"/reward-context","/rewards/"+saved.path("id").asLong());
        assertFalse(call(HttpMethod.GET,"/point-settings",dentist,null).getBody().path("canViewPoints").asBoolean());
        for(String path:readPaths)assertEquals(403,call(HttpMethod.GET,path,dentist,null).getStatusCode().value(),path);
        var toggle=setting(true);assertEquals(200,call(HttpMethod.PUT,"/point-settings",owner,toggle).getStatusCode().value());
        assertEquals(200,call(HttpMethod.PUT,"/point-settings",owner,toggle).getStatusCode().value());
        for(String path:readPaths)assertEquals(200,call(HttpMethod.GET,path,dentist,null).getStatusCode().value(),path);
        assertEquals(403,call(HttpMethod.POST,"/rewards",dentist,reward(li,p,null,"1",null)).getStatusCode().value());
        assertEquals(403,call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",dentist,adjustment("ADD","1","拒绝",null)).getStatusCode().value());
        assertEquals(403,call(HttpMethod.PUT,"/point-settings",dentist,setting(false)).getStatusCode().value());
        assertEquals(403,call(HttpMethod.GET,"/point-settings?includeHistory=true",dentist,null).getStatusCode().value());
        assertEquals(200,call(HttpMethod.PUT,"/point-settings",owner,setting(false)).getStatusCode().value());
        for(String path:readPaths)assertEquals(403,call(HttpMethod.GET,path,dentist,null).getStatusCode().value());
        assertEquals(2,call(HttpMethod.GET,"/point-settings?includeHistory=true",owner,null).getBody().path("history").path("items").size());
        assertEquals(200,call(HttpMethod.GET,"/patients/"+p,dentist,null).getStatusCode().value());
        assertEquals("20",balance(owner,p));conserved();
    }

    @Test
    void platformAndMemberScopesAndForgedContextsCannotUseClinicPoints() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long p=patient(owner,"张三","13800002001",null);
        var bodies=List.of(adjustment("ADD","1","原因",null));
        assertEquals(401,call(HttpMethod.GET,"/patients/"+p+"/point",null,null).getStatusCode().value());
        for(SessionKind kind:List.of(SessionKind.PLATFORM,SessionKind.PLATFORM_ADMIN,SessionKind.TENANT)) {
            if(kind==SessionKind.PLATFORM_ADMIN)exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
            if(kind==SessionKind.TENANT)exec("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'MEMBER','ACTIVE')");
            String token=sessions.issue(new SessionService.IssueSpec(1L,kind,false,kind==SessionKind.TENANT?1L:null,kind==SessionKind.TENANT?RoleType.MEMBER:null,0L,0L,SessionChannel.MINIAPP,"scope")).token();
            int denied=kind==SessionKind.TENANT?401:403; // Legacy MEMBER without a phone authorization is no longer a valid session.
            assertEquals(denied,call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",token,bodies.get(0)).getStatusCode().value());
            assertEquals(denied,call(HttpMethod.GET,"/patients/"+p+"/point",token,null).getStatusCode().value());
        }
        String restricted=sessions.issue(new SessionService.IssueSpec(1L,SessionKind.PLATFORM,true,null,null,null,null,SessionChannel.MINIAPP,"restricted")).token();
        assertEquals(403,call(HttpMethod.GET,"/point-settings",restricted,null).getStatusCode().value());
        for(String field:List.of("tenantId","actorId","recipientPatientId")) {
            var f=adjustment("ADD","1","拒绝伪造",null);f.put(field,99);
            assertEquals(400,call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,f).getStatusCode().value());
        }
        assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM point_operation"));
    }

    @Test
    void historicalAddAndOriginalRewardLinksKeepOnlyKnownFacts() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long p=patient(owner,"张三","13800002001",null),q=patient(owner,"李四","13800002002",p);
        var f=adjustment("ADD","40","历史未兑现奖励，老板已核对",null);f.put("historicalOutstanding",true);
        var saved=call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,f);
        assertEquals(200,saved.getStatusCode().value());assertEquals("40",balance(owner,p));
        long addEntry=saved.getBody().path("entries").get(0).path("id").asLong();
        assertTrue(call(HttpMethod.GET,"/point-entries/"+addEntry,owner,null).getBody().path("operation").path("source").path("historicalOutstanding").asBoolean());
        var wrong=adjustment("DEDUCT","1","历史不能扣减",null);wrong.put("historicalOutstanding",true);
        assertEquals(400,call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,wrong).getStatusCode().value());
        assertEquals(404,call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,adjustment("ADD","1","非原奖",addEntry)).getStatusCode().value());
        long rewardEntry=call(HttpMethod.POST,"/rewards",owner,reward(q,p,null,"20",null)).getBody().path("entries").get(0).path("id").asLong();
        assertEquals(404,call(HttpMethod.POST,"/patients/"+q+"/point-adjustments",owner,adjustment("ADD","1","不是此人原奖",rewardEntry)).getStatusCode().value());
        assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM point_operation WHERE kind='REWARD'"));
        conserved();
    }

    @Test
    void samePlatformIdentityInTwoClinicsHasIndependentBalancesAndNoCrossScopeDetails() throws Exception {
        String a=staff("13800001001","甲诊所",RoleType.OWNER),b=staff("13800001002","乙诊所",RoleType.OWNER);
        long pa=patient(a,"甲的姓名","13800002001",null),pb=patient(b,"乙的姓名","13800002001",null);
        assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM identity WHERE phone='13800002001'"));
        var add=call(HttpMethod.POST,"/patients/"+pa+"/point-adjustments",a,adjustment("ADD","40","历史未兑现",null)).getBody();
        assertEquals(200,call(HttpMethod.POST,"/patients/"+pb+"/point-adjustments",b,adjustment("ADD","10","乙的补加",null)).getStatusCode().value());
        assertEquals("40",balance(a,pa));assertEquals("10",balance(b,pb));
        long qa=patient(a,"甲的来源","13800002002",pa),qb=patient(b,"乙的来源","13800002002",pb);
        var rewardA=call(HttpMethod.POST,"/rewards",a,reward(qa,pa,null,"5",null));
        var rewardB=call(HttpMethod.POST,"/rewards",b,reward(qb,pb,null,"7",null));
        assertEquals(200,rewardA.getStatusCode().value());assertEquals(200,rewardB.getStatusCode().value());
        assertEquals("45",balance(a,pa));assertEquals("17",balance(b,pb));
        assertEquals(1,call(HttpMethod.GET,"/patients/"+qa+"/rewards",a,null).getBody().path("items").size());
        assertEquals(1,call(HttpMethod.GET,"/patients/"+qb+"/rewards",b,null).getBody().path("items").size());
        for(String path:List.of("/patients/"+pa+"/point","/patients/"+pa+"/point-entries","/point-entries/"+add.path("entries").get(0).path("id").asLong(),"/patients/"+pa+"/reward-context","/patients/"+pa+"/rewards"))
            assertEquals(404,call(HttpMethod.GET,path,b,null).getStatusCode().value(),path);
        assertEquals(404,call(HttpMethod.GET,"/rewards/"+rewardA.getBody().path("id").asLong(),b,null).getStatusCode().value());
        assertEquals(404,call(HttpMethod.GET,"/rewards/"+rewardB.getBody().path("id").asLong(),a,null).getStatusCode().value());
        assertEquals(404,call(HttpMethod.POST,"/rewards",b,reward(qa,pa,null,"1",null)).getStatusCode().value());
        assertEquals(404,call(HttpMethod.POST,"/patients/"+pb+"/point-adjustments",b,adjustment("ADD","1","跨诊所原奖",rewardA.getBody().path("entries").get(0).path("id").asLong())).getStatusCode().value());
        assertEquals("45",balance(a,pa));assertEquals("17",balance(b,pb));
        conserved();
    }

    @Test
    void paginationPreservesEverySeparateRewardAndIntegerOverflowRollsBack() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long p=patient(owner,"张三","13800002001",null),q=patient(owner,"李四","13800002002",p);
        for(int i=0;i<53;i++)assertEquals(200,call(HttpMethod.POST,"/rewards",owner,reward(q,p,null,"1",null)).getStatusCode().value());
        for(String path:List.of("/patients/"+q+"/rewards","/patients/"+p+"/point-entries")) {
            var first=call(HttpMethod.GET,path,owner,null).getBody();assertEquals(50,first.path("items").size());assertTrue(first.path("hasMore").asBoolean());
            var second=call(HttpMethod.GET,path+"?beforeId="+first.path("nextBeforeId").asLong(),owner,null).getBody();assertEquals(3,second.path("items").size());assertFalse(second.path("hasMore").asBoolean());
            Set<Long> ids=new HashSet<>();first.path("items").forEach(x->assertTrue(ids.add(x.path("id").asLong())));second.path("items").forEach(x->assertTrue(ids.add(x.path("id").asLong())));assertEquals(53,ids.size());
        }
        var upper=adjustment("ADD",Long.toString(Long.MAX_VALUE-53),"技术边界",null);
        assertEquals(200,call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,upper).getStatusCode().value());
        assertEquals(Long.toString(Long.MAX_VALUE),balance(owner,p));
        assertEquals(409,call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,adjustment("ADD","1","超范围",null)).getStatusCode().value());
        assertEquals(Long.toString(Long.MAX_VALUE),balance(owner,p));conserved();
    }

    @ParameterizedTest
    @CsvSource({"false,SECOND","true,SECOND","false,SOURCE","true,RESULT"})
    void failureDuringTwoRecipientSaveRollsBackEveryAccountEntryAndOperation(boolean existing,String stage) throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long w=patient(owner,"王五","13800002001",null),z=patient(owner,"张三","13800002002",w),li=patient(owner,"李四","13800002003",z);
        if(existing)assertEquals(200,call(HttpMethod.POST,"/rewards",owner,reward(li,z,w,"20","10")).getStatusCode().value());
        var f=reward(li,z,w,"20","10");
        String table=stage.equals("SECOND")?"point_entry":"point_operation";
        String when=stage.equals("SECOND")?" WHEN (NEW.level='INDIRECT')":"";
        String event=stage.equals("RESULT")?"UPDATE":"INSERT";
        exec("CREATE FUNCTION wp51_fail() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'controlled WP5.1 failure'; END $$");
        exec("CREATE TRIGGER wp51_failure BEFORE "+event+" ON "+table+" FOR EACH ROW"+when+" EXECUTE FUNCTION wp51_fail()");
        try {
            assertEquals(500,call(HttpMethod.POST,"/rewards",owner,f).getStatusCode().value());
            assertEquals(existing?"20":"0",balance(owner,z));assertEquals(existing?"10":"0",balance(owner,w));
            assertEquals(List.of(existing?"2":"0"),queryStrings("SELECT count(*) FROM point_account"));
            assertEquals(List.of(existing?"2":"0"),queryStrings("SELECT count(*) FROM point_entry"));
            assertEquals(List.of(existing?"1":"0"),queryStrings("SELECT count(*) FROM point_operation"));
        } finally {exec("DROP TRIGGER wp51_failure ON "+table);exec("DROP FUNCTION wp51_fail()");}
        assertEquals(200,call(HttpMethod.POST,"/rewards",owner,f).getStatusCode().value());conserved();
    }

    /** Holds a real public service transaction at its commit boundary. */
    private final class Held implements AutoCloseable {
        final ExecutorService executor=Executors.newSingleThreadExecutor();
        final CountDownLatch release=new CountDownLatch(1);
        final Future<?> result;
        final int pid;
        Held(Callable<?> action) throws Exception {
            var started=new CompletableFuture<Integer>();
            result=executor.submit(()->new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(status->{
                try {var value=action.call();started.complete(db.queryForObject("SELECT pg_backend_pid()",Integer.class));
                    if(!release.await(15,TimeUnit.SECONDS))throw new IllegalStateException("test release timed out");return value;
                }catch(Exception e){started.completeExceptionally(e);throw new RuntimeException(e);}
            }));pid=started.get(10,TimeUnit.SECONDS);
        }
        void commit() throws Exception {release.countDown();result.get(10,TimeUnit.SECONDS);}
        @Override public void close() throws Exception {try{commit();}finally{executor.shutdownNow();}}
    }
    private void blockedBy(int pid,int count) throws Exception {
        long deadline=System.nanoTime()+Duration.ofSeconds(8).toNanos();
        while(System.nanoTime()<deadline) {
            if(db.queryForObject("WITH RECURSIVE waiters AS (SELECT pid FROM pg_stat_activity WHERE ?=ANY(pg_blocking_pids(pid)) UNION SELECT a.pid FROM pg_stat_activity a JOIN waiters w ON w.pid=ANY(pg_blocking_pids(a.pid))) SELECT count(*) FROM waiters",Integer.class,pid)>=count)return;
            Thread.sleep(10);
        }fail("No authoritative PG wait on pid "+pid);
    }

    @ParameterizedTest
    @ValueSource(booleans={false,true})
    void realConcurrentRetriesHaveOneResultAndDistinctOperationsAreNotMerged(boolean changed) throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long z=patient(owner,"张三","13800002001",null),li=patient(owner,"李四","13800002002",z);
        var first=reward(li,z,null,"20",null);var second=new LinkedHashMap<>(first);if(changed)second.put("directPoints","30");
        var workers=Executors.newFixedThreadPool(2);
        try(var hold=new Held(()->{db.execute("SELECT pg_advisory_xact_lock(920501)");return true;})) {
            var a=workers.submit(()->call(HttpMethod.POST,"/rewards",owner,first));
            var b=workers.submit(()->call(HttpMethod.POST,"/rewards",owner,second));blockedBy(hold.pid,2);hold.commit();
            var x=a.get(10,TimeUnit.SECONDS);var y=b.get(10,TimeUnit.SECONDS);
            if(changed)assertEquals(Set.of(200,409),Set.of(x.getStatusCode().value(),y.getStatusCode().value()));
            else {assertEquals(200,x.getStatusCode().value());assertEquals(x.getBody(),y.getBody());}
            assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM point_operation"));
        }finally{workers.shutdownNow();}conserved();
    }

    @ParameterizedTest
    @ValueSource(booleans={false,true})
    void independentConcurrentAddsAndDeductionsReadLatestAccount(boolean deduct) throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long z=patient(owner,"张三","13800002001",null),li=patient(owner,"李四","13800002002",z);
        if(deduct)assertEquals(200,call(HttpMethod.POST,"/rewards",owner,reward(li,z,null,"30",null)).getStatusCode().value());
        var workers=Executors.newFixedThreadPool(2);
        try(var hold=new Held(()->{db.execute("SELECT pg_advisory_xact_lock(920501)");return true;})) {
            var a=workers.submit(()->call(HttpMethod.POST,deduct?"/patients/"+z+"/point-adjustments":"/rewards",owner,deduct?adjustment("DEDUCT","20","甲次扣减",null):reward(li,z,null,"20",null)));
            var b=workers.submit(()->call(HttpMethod.POST,deduct?"/patients/"+z+"/point-adjustments":"/rewards",owner,deduct?adjustment("DEDUCT","20","乙次扣减",null):reward(li,z,null,"30",null)));
            blockedBy(hold.pid,2);hold.commit();var x=a.get(10,TimeUnit.SECONDS);var y=b.get(10,TimeUnit.SECONDS);
            if(deduct)assertEquals(Set.of(200,409),Set.of(x.getStatusCode().value(),y.getStatusCode().value()));
            else {assertEquals(200,x.getStatusCode().value());assertEquals(200,y.getStatusCode().value());}
        }finally{workers.shutdownNow();}
        assertEquals(deduct?"10":"50",balance(owner,z));assertEquals(List.of("1"),queryStrings("SELECT count(*) FROM point_account"));conserved();
    }

    @ParameterizedTest
    @ValueSource(booleans={false,true})
    void referralCorrectionAndRewardHaveLegalCommitOrder(boolean rewardFirst) throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long a=patient(owner,"张三","13800002001",null),b=patient(owner,"王五","13800002002",null),li=patient(owner,"李四","13800002003",a);
        var f=reward(li,a,null,"20",null);var change=form();change.put("referrerId",b);
        var c=context(owner);var pc=new com.loopbase.kernel.memory.PatientService.Context(c.sessionId(),c.actorId(),c.tenantId());
        var worker=Executors.newSingleThreadExecutor();
        try(var hold=new Held(()->rewardFirst?points.reward(c,json.valueToTree(f)):patients.update(pc,li,"REFERRAL",json.valueToTree(change)))) {
            var result=worker.submit(()->rewardFirst?call(HttpMethod.PUT,"/patients/"+li+"/referrer",owner,change):call(HttpMethod.POST,"/rewards",owner,f));
            blockedBy(hold.pid,1);hold.commit();assertEquals(rewardFirst?200:409,result.get(10,TimeUnit.SECONDS).getStatusCode().value());
        }finally{worker.shutdownNow();}
        assertEquals(rewardFirst?"20":"0",balance(owner,a));assertEquals("0",balance(owner,b));
        if(rewardFirst)assertEquals(200,call(HttpMethod.POST,"/rewards",owner,f).getStatusCode().value());conserved();
    }

    @ParameterizedTest
    @CsvSource({"false,false","true,false","false,true","true,true"})
    void expiryWhileWaitingOnSourceSessionRejectsNewWritesAndSuccessfulReplays(boolean replay,boolean adjustment) throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long z=patient(owner,"张三","13800002001",null),li=patient(owner,"李四","13800002002",z);
        var f=adjustment?adjustment("ADD","20","自然过期",null):reward(li,z,null,"20",null);
        String path=adjustment?"/patients/"+z+"/point-adjustments":"/rewards";
        if(replay)assertEquals(200,call(HttpMethod.POST,path,owner,f).getStatusCode().value());
        long session=context(owner).sessionId();
        exec("UPDATE session SET expires_at=clock_timestamp()+interval '2 seconds' WHERE id="+session);
        assertTrue(sessions.validate(owner).isPresent());var worker=Executors.newSingleThreadExecutor();
        try(var hold=new Held(()->db.queryForList("SELECT id FROM session WHERE id="+session+" FOR UPDATE"))) {
            var result=worker.submit(()->call(HttpMethod.POST,path,owner,f));blockedBy(hold.pid,1);
            long end=System.nanoTime()+Duration.ofSeconds(5).toNanos();
            while(!db.queryForObject("SELECT expires_at<clock_timestamp() FROM session WHERE id=?",Boolean.class,session)) {
                if(System.nanoTime()>end)fail("Session did not expire");Thread.sleep(10);
            }
            hold.commit();var response=result.get(10,TimeUnit.SECONDS);assertEquals(401,response.getStatusCode().value());
            assertFalse(response.getBody().has("entries"));assertFalse(response.getBody().has("source"));
        }finally{worker.shutdownNow();}
        assertEquals(List.of(replay?"1":"0"),queryStrings("SELECT count(*) FROM point_operation"));
        assertEquals(List.of(replay?"20":"0"),queryStrings("SELECT COALESCE(sum(balance),0) FROM point_account"));conserved();
    }

    @ParameterizedTest
    @CsvSource({"TRANSFER,false,false","TRANSFER,true,false","DISABLE,false,false","DISABLE,true,false","LOGOUT,false,false","LOGOUT,true,false",
            "TRANSFER,false,true","TRANSFER,true,true","DISABLE,false,true","DISABLE,true,true","LOGOUT,false,true","LOGOUT,true,true"})
    void ownerLifecycleAndRewardCommitInEitherLegalOrder(String action,boolean businessFirst,boolean adjustment) throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long z=patient(owner,"张三","13800002001",null),li=patient(owner,"李四","13800002002",z);
        exec("INSERT INTO identity(phone,status) VALUES ('13800003001','ACTIVE')");
        exec("INSERT INTO wechat_credential(identity_id,application,openid,status) SELECT id,'MINIAPP','point-new-owner','ACTIVE' FROM identity WHERE phone='13800003001'");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        var f=adjustment?adjustment("ADD","20","生命周期",null):reward(li,z,null,"20",null);var c=context(owner);
        String path=adjustment?"/patients/"+z+"/point-adjustments":"/rewards";
        Callable<JsonNode> save=()->adjustment?points.adjust(c,z,json.valueToTree(f)):points.reward(c,json.valueToTree(f));
        Callable<Object> lifecycle=()->{switch(action){case "TRANSFER"->roles.transferOwner(1L,"13800003001",1L);case "DISABLE"->tenants.disableTenant(1L,1L);default->sessions.revoke(c.sessionId());}return true;};
        var worker=Executors.newSingleThreadExecutor();
        try(var hold=new Held(()->businessFirst?save.call():lifecycle.call())) {
            Future<?> result=businessFirst?worker.submit(()->{try{return lifecycle.call();}catch(Exception e){throw new RuntimeException(e);}}):worker.submit(()->call(HttpMethod.POST,path,owner,f));
            blockedBy(hold.pid,1);hold.commit();Object response=result.get(10,TimeUnit.SECONDS);
            if(!businessFirst)assertEquals(401,((ResponseEntity<?>)response).getStatusCode().value());
        }finally{worker.shutdownNow();}
        assertEquals(List.of(businessFirst?"20":"0"),queryStrings("SELECT COALESCE(sum(balance),0) FROM point_account"));
        assertEquals(401,call(HttpMethod.POST,path,owner,f).getStatusCode().value());conserved();
    }

    @ParameterizedTest
    @ValueSource(booleans={false,true})
    void addAndDeductReadTheLatestBalanceInBothOrders(boolean addFirst) throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long p=patient(owner,"张三","13800002001",null);var c=context(owner);
        var add=adjustment("ADD","20","先后顺序补加",null);var deduct=adjustment("DEDUCT","10","先后顺序扣减",null);
        var worker=Executors.newSingleThreadExecutor();
        // Keep the zero-balance rejection before the later addition using the production grant boundary.
        try(var hold=new Held(()->{
            if(addFirst)return points.adjust(c,p,json.valueToTree(add));
            db.execute("SELECT pg_advisory_xact_lock(920501)");
            assertEquals("0",balance(owner,p));return true;
        })) {
            Future<?> result;
            if(addFirst)result=worker.submit(()->call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,deduct));
            else {
                var queued=worker.submit(()->call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,deduct));
                blockedBy(hold.pid,1);hold.commit();assertEquals(409,queued.get(10,TimeUnit.SECONDS).getStatusCode().value());
                result=worker.submit(()->call(HttpMethod.POST,"/patients/"+p+"/point-adjustments",owner,add));
            }
            if(addFirst){blockedBy(hold.pid,1);hold.commit();}
            assertEquals(200,((ResponseEntity<?>)result.get(10,TimeUnit.SECONDS)).getStatusCode().value());
        }finally{worker.shutdownNow();}
        assertEquals(addFirst?"10":"20",balance(owner,p));conserved();
    }

    @Test
    void overlappingTwoLevelAccountsUseStableOrderAcrossDifferentSourceChains() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long a=patient(owner,"甲","13800002001",null),b=patient(owner,"乙","13800002002",a),c=patient(owner,"丙","13800002003",b);
        // First reward locks a,b as recipients; second locks b,c. The level order differs from the stable lock order.
        long d=patient(owner,"丁","13800002004",c);var first=reward(c,b,a,"20","10");var second=reward(d,c,b,"30","15");
        var worker=Executors.newSingleThreadExecutor();
        try(var hold=new Held(()->points.reward(context(owner),json.valueToTree(first)))) {
            var result=worker.submit(()->call(HttpMethod.POST,"/rewards",owner,second));blockedBy(hold.pid,1);hold.commit();assertEquals(200,result.get(10,TimeUnit.SECONDS).getStatusCode().value());
        }finally{worker.shutdownNow();}
        assertEquals("10",balance(owner,a));assertEquals("35",balance(owner,b));assertEquals("30",balance(owner,c));conserved();
    }

    @Test
    void permissionCloseAndRevocationRetainFactsButRejectLaterReads() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER),dentist=dentist();
        long p=patient(owner,"张三","13800002001",null);
        assertEquals(200,call(HttpMethod.PUT,"/point-settings",owner,setting(true)).getStatusCode().value());
        var c=context(owner);
        try(var hold=new Held(()->points.changeSetting(c,json.valueToTree(setting(false))))) {
            assertEquals(200,call(HttpMethod.GET,"/patients/"+p+"/point",dentist,null).getStatusCode().value());hold.commit();
            assertEquals(403,call(HttpMethod.GET,"/patients/"+p+"/point",dentist,null).getStatusCode().value());
        }
        assertEquals(200,call(HttpMethod.PUT,"/point-settings",owner,setting(true)).getStatusCode().value());
        long role=Long.parseLong(queryStrings("SELECT id FROM role WHERE role_type='FRONTDESK'").get(0));
        try(var hold=new Held(()->{roles.revokeFrontdeskByOwner(1L,role,1L);return true;})) {
            assertEquals(200,call(HttpMethod.GET,"/patients/"+p+"/point",dentist,null).getStatusCode().value());hold.commit();
            assertEquals(401,call(HttpMethod.GET,"/patients/"+p+"/point",dentist,null).getStatusCode().value());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans={false,true})
    void pointSettingAndOwnerTransferHaveEitherLegalCommitOrder(boolean settingFirst) throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);dentist();
        exec("INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (2,'MINIAPP','point-setting-new-owner','ACTIVE')");
        exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");
        var c=context(owner);var f=setting(true);var worker=Executors.newSingleThreadExecutor();
        Callable<Object> transfer=()->{roles.transferOwner(1L,"13800001002",1L);return true;};
        try(var hold=new Held(()->settingFirst?points.changeSetting(c,json.valueToTree(f)):transfer.call())) {
            Future<?> result=settingFirst?worker.submit(()->{try{return transfer.call();}catch(Exception e){throw new RuntimeException(e);}})
                    :worker.submit(()->call(HttpMethod.PUT,"/point-settings",owner,f));
            blockedBy(hold.pid,1);hold.commit();Object response=result.get(10,TimeUnit.SECONDS);
            if(!settingFirst)assertEquals(401,((ResponseEntity<?>)response).getStatusCode().value());
        }finally{worker.shutdownNow();}
        assertEquals(List.of(settingFirst?"true":"false"),queryStrings("SELECT COALESCE((SELECT allow_dentist_view_points FROM clinic_point_setting WHERE tenant_id=1),false)::text"));
        assertEquals(List.of(settingFirst?"1":"0"),queryStrings("SELECT count(*) FROM point_operation WHERE kind='SETTING'"));
        assertEquals(401,call(HttpMethod.PUT,"/point-settings",owner,f).getStatusCode().value());
    }

    @Test
    void actorMayBeRecipientAndCurrentPhoneChangeDoesNotRewriteRewardSnapshot() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long self=patient(owner,"老板本人","13800001001",null),li=patient(owner,"李四","13800002002",self);
        var saved=call(HttpMethod.POST,"/rewards",owner,reward(li,self,null,"20",null)).getBody();
        assertEquals("20",balance(owner,self));
        exec("UPDATE identity SET phone='13800001999' WHERE id=1");
        assertEquals("1001",call(HttpMethod.GET,"/rewards/"+saved.path("id").asLong(),owner,null).getBody().path("source").path("direct").path("phoneTail").asText());
        assertEquals(1,call(HttpMethod.GET,"/patients?query=13800001999",owner,null).getBody().path("patients").size());
        exec("INSERT INTO identity(phone,status) VALUES ('13800003001','ACTIVE')");
        assertFalse(merges.precheck("13800001999","13800003001").mergeable());conserved();
    }

    @Test
    void databaseRejectsRewardWithoutLevelAndRewardWithoutConsumer() throws Exception {
        String owner=staff("13800001001","甲诊所",RoleType.OWNER);
        long p=patient(owner,"张三","13800002001",null),li=patient(owner,"李四","13800002002",p);
        assertEquals(200,call(HttpMethod.POST,"/rewards",owner,reward(li,p,null,"20",null)).getStatusCode().value());
        assertThrows(java.sql.SQLException.class,()->exec("INSERT INTO point_entry(tenant_id,patient_id,account_id,operation_id,kind,level,delta,balance_before,balance_after) SELECT tenant_id,patient_id,account_id,operation_id,'REWARD',NULL,1,20,21 FROM point_entry LIMIT 1"));
        assertThrows(java.sql.SQLException.class,()->exec("INSERT INTO point_operation(tenant_id,actor_id,actor_role,operation_id,kind,payload,source_snapshot) VALUES (1,1,'OWNER','bad-missing-consumer','REWARD','{}','{}')"));
        conserved();
    }
}
