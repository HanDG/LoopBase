package com.loopbase.kernel.memory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.*;
import com.loopbase.kernel.identity.service.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Narrow self-entry and owner access management; never returns the staff customer DTO to a member. */
@Service
public class MemberEntryService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final SessionService sessions;
    private final SessionMapper sessionMapper;
    private final IdentityMapper identities;
    private final MemberProofService proofs;
    private final MemberSettings settings;
    private final PlatformAdminGrantService grants;
    private final TokenGenerator hashes;
    private final PatientAccessService patientAccess;
    public MemberEntryService(JdbcTemplate db,ObjectMapper json,SessionService sessions,SessionMapper sessionMapper,
            IdentityMapper identities,MemberProofService proofs,MemberSettings settings,PlatformAdminGrantService grants,TokenGenerator hashes,PatientAccessService patientAccess) {
        this.db=db;this.json=json;this.sessions=sessions;this.sessionMapper=sessionMapper;this.identities=identities;
        this.proofs=proofs;this.settings=settings;this.grants=grants;this.hashes=hashes;this.patientAccess=patientAccess;
    }
    private SessionService.SessionView session(long id) {
        return sessions.validateById(id).orElseThrow(()->new MemberAccessException(401,"会话已失效，请重新登录"));
    }
    private SessionService.SessionView platform(long id) {
        var s=session(id);
        if(s.kind()!=SessionKind.PLATFORM || s.restricted() || s.channel()!=SessionChannel.MINIAPP)
            throw new MemberAccessException(403,"请先授权手机号后从客户本人入口进入");
        return s;
    }
    private void sourceBarrier(long id) {
        if(db.queryForObject("SELECT count(*) FROM session WHERE id=? AND revoked=false AND expires_at>clock_timestamp()",Long.class,id)!=1)
            throw new MemberAccessException(401,"会话已失效，请重新登录");
    }
    @Transactional
    public Object enter(long source,JsonNode form) {
        MemberForms.fields(form,Set.of("operationId","scene","name"));
        String op=MemberForms.operation(form),scene=MemberForms.text(form,"scene",80,true),name=MemberForms.text(form,"name",80,false);
        long tenant=settings.tenant(scene); var located=platform(source);
        String digest=hashes.hash(json.createObjectNode().put("sourceSessionId",source).put("scene",scene).put("name",name).toString());
        db.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",Object.class,"member:ENTER:"+op);
        grants.lockGrantDomain();
        identities.lockStatusById(located.identityId());
        db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",tenant);
        var s=platform(source);
        if(s.identityId().longValue()!=located.identityId()) throw new MemberAccessException(409,"身份已变化，请重新登录");
        var old=db.queryForList("SELECT payload_digest FROM member_operation WHERE application='MINIAPP' AND action='ENTER' AND operation_id=?",String.class,op);
        if(!old.isEmpty()) throw new MemberAccessException(409,old.get(0).equals(digest)?"operation_completed_reauthenticate":"operation_conflict","上次操作可能已完成，请重新登录后继续");
        Long proof=proofs.current(s.identityId(),tenant,s.openid());
        if(proof==null) throw new MemberAccessException(403,"请重新授权手机号后进入诊所");
        var a=db.queryForMap("SELECT a.version,a.source,t.status,t.version AS tenant_version FROM member_authorization a JOIN tenant t ON t.id=a.tenant_id WHERE a.id=? FOR UPDATE OF a",proof);
        if(!"ACTIVE".equals(a.get("status"))) throw new MemberAccessException(403,"诊所入口暂不可用");
        var patients=db.queryForList("SELECT id FROM clinic_patient WHERE tenant_id=? AND identity_id=? FOR UPDATE",tenant,s.identityId());
        var roles=db.queryForList("SELECT status,version FROM role WHERE identity_id=? AND tenant_id=? AND role_type='MEMBER' ORDER BY version DESC,id DESC",s.identityId(),tenant);
        var active=roles.stream().filter(r->"ACTIVE".equals(r.get("status"))).findFirst();
        if(active.isEmpty() && !roles.isEmpty()) throw new MemberAccessException(403,"诊所已停止本人访问，请联系诊所");
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",source);
        platform(source);sourceBarrier(source);
        if(patients.isEmpty() && name.isBlank()) return Map.of("status","NAME_REQUIRED");
        long roleVersion;
        if(active.isEmpty()) {
            db.update("INSERT INTO role(identity_id,tenant_id,role_type,status,version) VALUES (?,?,'MEMBER','ACTIVE',0)",s.identityId(),tenant);
            roleVersion=0;
        } else roleVersion=((Number)active.get().get("version")).longValue();
        long patient;
        if(patients.isEmpty()) {
            patient=db.queryForObject("INSERT INTO clinic_patient(tenant_id,identity_id,name,registered_phone,created_by,created_role) VALUES (?,?,?,?,?,'MEMBER') RETURNING id",
                    Long.class,tenant,s.identityId(),name,s.phone(),s.identityId());
            String snapshot=json.createObjectNode().put("id",patient).put("name",name).put("registeredPhone",s.phone()).put("createdRole","MEMBER").toString();
            db.update("INSERT INTO patient_history(tenant_id,patient_id,actor_id,actor_role,action,form,after_data) VALUES (?,?,?,'MEMBER','REGISTER',?::jsonb,?::jsonb)",
                    tenant,patient,s.identityId(),json.createObjectNode().put("name",name).put("phone",s.phone()).toString(),snapshot);
        } else patient=((Number)patients.get(0).get("id")).longValue();
        db.update("INSERT INTO member_patient_link(authorization_id,identity_id,tenant_id,patient_id) VALUES (?,?,?,?) ON CONFLICT DO NOTHING",proof,s.identityId(),tenant,patient);
        if(db.update("UPDATE session SET revoked=true,revoked_at=clock_timestamp() WHERE id=? AND revoked=false AND expires_at>clock_timestamp()",source)!=1)
            throw new MemberAccessException(401,"会话已失效，请重新登录");
        var issued=sessions.issue(new SessionService.IssueSpec(s.identityId(),SessionKind.TENANT,false,tenant,RoleType.MEMBER,roleVersion,
                ((Number)a.get("tenant_version")).longValue(),SessionChannel.MINIAPP,s.openid(),proof,((Number)a.get("version")).longValue()));
        patientAccess.bindSelfSession(issued.sessionId(),tenant,s.identityId(),patient,proof,s.phone());
        db.update("INSERT INTO member_operation(application,action,operation_id,payload_digest,identity_id,tenant_id,authorization_id,source_session_id,issued_session_id) VALUES ('MINIAPP','ENTER',?,?,?,?,?,?,?)",
                op,digest,s.identityId(),tenant,proof,source,issued.sessionId());
        return Map.of("status","ENTERED","token",issued.token(),"expiresAt",issued.expiresAt(),"kind","TENANT","roleType","MEMBER");
    }
    @Transactional
    public Object me(long source) { return patientAccess.me(source); }
    private SessionService.SessionView owner(long source) {
        var s=session(source);
        if(s.kind()!=SessionKind.TENANT || s.roleType()!=RoleType.OWNER || s.restricted())
            throw new MemberAccessException(403,"仅老板可以管理客户本人访问");
        return s;
    }
    private Map<String,Object> target(long tenant,long patient) {
        var rows=db.queryForList("SELECT identity_id FROM clinic_patient WHERE tenant_id=? AND id=?",tenant,patient);
        if(rows.isEmpty()) throw new MemberAccessException(404,"未找到本诊所客户资料");return rows.get(0);
    }
    @Transactional
    public Object access(long source,long patient) {
        var s=owner(source);target(s.tenantId(),patient);
        return accessView(s.tenantId(),patient);
    }
    private Map<String,Object> accessView(long tenant,long patient) {
        Object identityValue=target(tenant,patient).get("identity_id");
        if(identityValue==null)return Map.of("status","UNASSOCIATED","associated",false,"statusText","尚未关联客户本人身份","history",List.of());
        long identity=((Number)identityValue).longValue();
        boolean active=db.queryForObject("SELECT count(*) FROM role WHERE identity_id=? AND tenant_id=? AND role_type='MEMBER' AND status='ACTIVE'",Long.class,identity,tenant)>0;
        if(db.queryForObject("SELECT count(*) FROM patient_access_grant WHERE tenant_id=? AND patient_id=? AND viewer_identity_id=? AND grant_type='SELF' AND status='REVOKED'",Long.class,tenant,patient,identity)>0)active=false;
        boolean associated=db.queryForObject("SELECT count(*) FROM member_patient_link l JOIN member_authorization a ON a.id=l.authorization_id JOIN identity i ON i.id=a.identity_id "
                +"JOIN wechat_credential c ON c.id=a.credential_id WHERE l.patient_id=? AND l.tenant_id=? AND a.status='VALID' AND a.verified_phone=i.phone AND i.status='ACTIVE' "
                +"AND c.status='ACTIVE' AND c.identity_id=i.id AND c.application='MINIAPP' AND (a.source='WECHAT' OR (a.source='FAKE' AND ?))",Long.class,patient,tenant,settings.allowFake())>0;
        var history=db.query("SELECT h.action,h.actor_id,h.recorded_at,h.form->>'reason' AS reason,h.before_data::text,h.after_data::text,right(i.phone,4) AS actor_phone_tail "
                +"FROM patient_history h JOIN identity i ON i.id=h.actor_id WHERE h.tenant_id=? AND h.patient_id=? AND h.action IN ('ACCESS_REVOKE','ACCESS_RESTORE') ORDER BY h.id DESC",(r,n)-> {
                    var h=json.createObjectNode().put("action",r.getString("action")).put("actorId",r.getLong("actor_id"))
                            .put("recordedAt",r.getString("recorded_at")).put("reason",r.getString("reason")).put("actorPhoneTail",r.getString("actor_phone_tail"));
                    try {h.set("before",json.readTree(r.getString("before_data")));h.set("after",json.readTree(r.getString("after_data")));}
                    catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException(e);}
                    return h;
                },tenant,patient);
        return Map.of("status",active?"ACTIVE":"DISABLED","associated",associated,"statusText",active?(associated?"本人入口已关联":"关系未停止，尚未关联本人入口"):"本人访问已停止","history",history);
    }
    @Transactional
    public Object manage(long source,long patient,JsonNode form) {
        MemberForms.fields(form,Set.of("operationId","action","reason"));
        String op=MemberForms.operation(form),action=MemberForms.text(form,"action",16,true),reason=MemberForms.text(form,"reason",500,true);
        if(!Set.of("REVOKE","RESTORE").contains(action)) throw new MemberAccessException(400,"请选择停止或恢复访问");
        var located=owner(source);long tenant=located.tenantId(),actor=located.identityId();
        Object identityValue=target(tenant,patient).get("identity_id");if(identityValue==null)throw new MemberAccessException(409,"尚无本人身份，请先核实对象授权");
        long identity=((Number)identityValue).longValue();
        String payload=json.createObjectNode().put("patientId",patient).put("action",action).put("reason",reason).toString();
        db.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",Object.class,"patient:"+tenant+":"+actor+":"+op);
        grants.lockGrantDomain();
        for(long id:new TreeSet<>(List.of(actor,identity))) {
            String status=id==identity?identities.lockStatusById(id):identities.lockStatusByIdNoKeyUpdate(id);
            if(!"ACTIVE".equals(status)) throw new MemberAccessException(409,"身份已变化，请重新打开资料");
        }
        db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",tenant);
        db.queryForList("SELECT id FROM clinic_patient WHERE tenant_id=? AND id=? FOR UPDATE",tenant,patient);
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",source);
        owner(source);sourceBarrier(source);
        var previous=db.queryForList("SELECT payload::text FROM patient_operation WHERE tenant_id=? AND actor_id=? AND operation_id=?",String.class,tenant,actor,op);
        if(!previous.isEmpty()) {
            try {if(!json.readTree(previous.get(0)).equals(json.readTree(payload))) throw new MemberAccessException(409,"提交编号已用于其他内容");}
            catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException(e);}
            return accessView(tenant,patient);
        }
        var before=accessView(tenant,patient);
        boolean active="ACTIVE".equals(before.get("status"));
        if((action.equals("REVOKE") && !active) || (action.equals("RESTORE") && active)) throw new MemberAccessException(409,"访问状态已变化，请重新打开资料");
        if(action.equals("REVOKE")) {
            if(db.queryForObject("SELECT count(*) FROM patient_access_grant WHERE tenant_id=? AND viewer_identity_id=? AND grant_type='PROXY' AND status='ACTIVE'",Long.class,tenant,identity)==0)db.update("UPDATE role SET status='DISABLED',version=version+1 WHERE identity_id=? AND tenant_id=? AND role_type='MEMBER' AND status='ACTIVE'",identity,tenant);
            db.update("UPDATE patient_access_grant SET status='REVOKED',version=version+1 WHERE tenant_id=? AND patient_id=? AND viewer_identity_id=? AND grant_type='SELF' AND status='ACTIVE'",tenant,patient,identity);
            db.update("UPDATE session s SET revoked=true,revoked_at=clock_timestamp() WHERE identity_id=? AND tenant_id=? AND kind='TENANT' AND role_type='MEMBER' AND revoked=false AND (NOT EXISTS(SELECT 1 FROM member_subject_session m WHERE m.session_id=s.id) OR EXISTS(SELECT 1 FROM member_subject_session m JOIN patient_access_grant g ON g.id=m.grant_id WHERE m.session_id=s.id AND g.grant_type='SELF'))",identity,tenant);
        } else {
            long version=db.queryForObject("SELECT coalesce(max(version),0)+1 FROM role WHERE identity_id=? AND tenant_id=? AND role_type='MEMBER'",Long.class,identity,tenant);
            if(db.queryForObject("SELECT count(*) FROM role WHERE identity_id=? AND tenant_id=? AND role_type='MEMBER' AND status='ACTIVE'",Long.class,identity,tenant)==0)db.update("INSERT INTO role(identity_id,tenant_id,role_type,status,version) VALUES (?,?,'MEMBER','ACTIVE',?)",identity,tenant,version);
            db.update("UPDATE patient_access_grant SET status='ACTIVE',version=version+1,verified_phone=(SELECT phone FROM identity WHERE id=?) WHERE tenant_id=? AND patient_id=? AND viewer_identity_id=? AND grant_type='SELF' AND status='REVOKED'",identity,tenant,patient,identity);
        }
        var after=accessView(tenant,patient);
        try {
            db.update("INSERT INTO patient_history(tenant_id,patient_id,actor_id,actor_role,action,form,before_data,after_data) VALUES (?,?,?,'OWNER',?,?::jsonb,?::jsonb,?::jsonb)",
                    tenant,patient,actor,"ACCESS_"+action,payload,json.writeValueAsString(accessSnapshot(before)),json.writeValueAsString(accessSnapshot(after)));
            db.update("INSERT INTO patient_operation(tenant_id,actor_id,operation_id,payload,result) VALUES (?,?,?,?::jsonb,?::jsonb)",tenant,actor,op,payload,json.writeValueAsString(after));
        } catch(com.fasterxml.jackson.core.JsonProcessingException e) {throw new IllegalStateException(e);}
        sourceBarrier(source);
        return accessView(tenant,patient);
    }
    private Map<String,Object> accessSnapshot(Map<String,Object> view) {
        return Map.of("status",view.get("status"),"associated",view.get("associated"));
    }
}
