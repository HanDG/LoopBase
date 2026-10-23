package com.loopbase.kernel.identity.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.*;
import com.loopbase.kernel.identity.port.MemberPhoneAuthorization;
import java.time.OffsetDateTime;
import java.util.*;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** The provider runs before the separate locked transaction; this phase never reads clinic records. */
@Service
public class MemberAuthorizationService {
    private final JdbcTemplate db;
    private final MemberSettings settings;
    private final MemberPhoneAuthorization provider;
    private final IdentityService identities;
    private final IdentityMapper identityMapper;
    private final CredentialService credentials;
    private final WechatCredentialMapper credentialMapper;
    private final SessionService sessions;
    private final TokenGenerator hashes;
    private final TransactionTemplate tx;
    private final MemberProofService proofs;
    public MemberAuthorizationService(JdbcTemplate db,MemberSettings settings,MemberPhoneAuthorization provider,
            IdentityService identities,IdentityMapper identityMapper,CredentialService credentials,
            WechatCredentialMapper credentialMapper,SessionService sessions,TokenGenerator hashes,PlatformTransactionManager manager,MemberProofService proofs) {
        this.db=db;this.settings=settings;this.provider=provider;this.identities=identities;this.identityMapper=identityMapper;
        this.credentials=credentials;this.credentialMapper=credentialMapper;this.sessions=sessions;this.hashes=hashes;
        this.tx=new TransactionTemplate(manager);
        this.proofs=proofs;
    }
    private record Saved(SessionService.IssuedSession session,boolean firstBind,long identity,String phone,String openid,String source) { }
    @Transactional(propagation=Propagation.NOT_SUPPORTED)
    public Map<String,Object> authorize(JsonNode form) {
        MemberForms.fields(form,Set.of("operationId","scene","loginCode","phoneAuthorizationCode"));
        String op=MemberForms.operation(form),scene=MemberForms.text(form,"scene",80,true);
        String login=MemberForms.text(form,"loginCode",512,true),phone=MemberForms.text(form,"phoneAuthorizationCode",512,true);
        long tenant=settings.tenant(scene);
        String digest=hashes.hash(scene+"\n"+hashes.hash(login)+"\n"+hashes.hash(phone));
        completed(op,digest);
        MemberPhoneAuthorization.Verified verified;
        try { verified=provider.exchange(login,phone); }
        catch(MemberAccessException e) { completed(op,digest); throw e; }
        if(!settings.getApplicationId().equals(verified.applicationId()) || verified.openid()==null || verified.openid().isBlank()
                || verified.phone()==null || !verified.phone().matches("[0-9]{6,20}") || verified.verifiedAt()==null
                || verified.verifiedAt().isBefore(OffsetDateTime.now().minusMinutes(5)) || verified.verifiedAt().isAfter(OffsetDateTime.now().plusSeconds(30))
                || !("WECHAT".equals(verified.source()) || ("FAKE".equals(verified.source()) && settings.isFakeEnabled())))
            throw new MemberAccessException(401,"本次授权结果未能确认，请重新授权");
        Saved saved;
        try { saved=tx.execute(status->save(op,digest,tenant,login,phone,verified)); }
        catch(DataIntegrityViolationException e) { throw new MemberAccessException(409,"本次授权结果未能确认，请重新授权"); }
        if(saved.firstBind()) {
            try { PlatformAlerts.firstBindCompleted(saved.identity(),saved.phone(),saved.openid()); }
            catch(RuntimeException e) { LoggerFactory.getLogger(getClass()).warn("首次绑定已提交，告警暂不可用"); }
        }
        return Map.of("status","AUTHORIZED","token",saved.session().token(),"expiresAt",saved.session().expiresAt(),
                "kind","PLATFORM","verificationSource",saved.source());
    }
    private void completed(String op,String digest) {
        var rows=db.queryForList("SELECT payload_digest FROM member_operation WHERE application='MINIAPP' AND action='AUTHORIZE' AND operation_id=?",String.class,op);
        if(!rows.isEmpty()) throw new MemberAccessException(409,rows.get(0).equals(digest)?"operation_completed_reauthenticate":"operation_conflict",
                rows.get(0).equals(digest)?"上次操作可能已完成，请重新登录后继续":"提交编号已用于其他内容，请重新授权");
    }
    private Saved save(String op,String digest,long tenant,String login,String phone,MemberPhoneAuthorization.Verified v) {
        db.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?,0))",Object.class,"member:AUTHORIZE:"+op);
        completed(op,digest);
        if(db.queryForObject("SELECT count(*) FROM member_operation WHERE login_digest=? OR phone_digest=?",Long.class,hashes.hash(login),hashes.hash(phone))>0)
            throw new MemberAccessException(409,"授权材料已经使用，请重新授权");
        Identity identity=identities.locateOrCreateByPhone(v.phone());
        String status=identityMapper.lockStatusById(identity.getId());
        identity=identityMapper.selectById(identity.getId());
        if(identity==null || !v.phone().equals(identity.getPhone())) throw new MemberAccessException(409,"手机号已变化，请重新授权");
        WechatCredential owner=credentials.findActiveByAppAndOpenid(WechatApplication.MINIAPP,v.openid()).orElse(null);
        var classification=BindingService.classify(new BindingService.ClassificationInput(status,identity.getId(),v.openid(),owner,
                credentials.findActiveByIdentityAndApp(identity.getId(),WechatApplication.MINIAPP).orElse(null),
                credentials.findActiveByIdentityAndApp(identity.getId(),WechatApplication.OFFICE_ACCOUNT).isPresent()));
        boolean first=classification==BindingService.BindingClass.FIRST_BIND;
        if(!first && classification!=BindingService.BindingClass.NO_CHANGE)
            throw new MemberAccessException(409,"绑定未完成，请联系平台处理");
        if(first) {
            owner=new WechatCredential();owner.setIdentityId(identity.getId());owner.setApplication(WechatApplication.MINIAPP);
            owner.setOpenid(v.openid());owner.setStatus(CredentialStatus.ACTIVE);credentialMapper.insert(owner);
        }
        var clinics=db.queryForList("SELECT status FROM tenant WHERE id=? FOR NO KEY UPDATE",String.class,tenant);
        if(clinics.isEmpty() || !"ACTIVE".equals(clinics.get(0))) throw new MemberAccessException(403,"诊所入口暂不可用");
        var existing=db.queryForList("SELECT id FROM member_authorization WHERE identity_id=? AND credential_id=? AND tenant_id=? AND status='VALID' AND verified_phone=? AND source=?",
                Long.class,identity.getId(),owner.getId(),tenant,v.phone(),v.source());
        Long proof;
        if(existing.isEmpty()) {
            db.update("UPDATE member_authorization SET status='INVALID',version=version+1 WHERE identity_id=? AND credential_id=? AND tenant_id=? AND status='VALID'",identity.getId(),owner.getId(),tenant);
            proof=db.queryForObject("INSERT INTO member_authorization(identity_id,credential_id,application,verified_phone,tenant_id,verified_at,source,status) VALUES (?,?,'MINIAPP',?,?,?,?,'VALID') RETURNING id",
                    Long.class,identity.getId(),owner.getId(),v.phone(),tenant,v.verifiedAt(),v.source());
        } else proof=existing.get(0);
        var issued=sessions.issue(new SessionService.IssueSpec(identity.getId(),SessionKind.PLATFORM,false,null,null,null,null,SessionChannel.MINIAPP,v.openid()));
        db.update("INSERT INTO member_operation(application,action,operation_id,payload_digest,login_digest,phone_digest,identity_id,tenant_id,authorization_id,issued_session_id) VALUES ('MINIAPP','AUTHORIZE',?,?,?,?,?,?,?,?)",
                op,digest,hashes.hash(login),hashes.hash(phone),identity.getId(),tenant,proof,issued.sessionId());
        return new Saved(issued,first,identity.getId(),identity.getPhone(),v.openid(),v.source());
    }
    @Transactional
    public Object clinics(long source) {
        var s=sessions.validateById(source).orElseThrow(()->new MemberAccessException(401,"会话已失效，请重新登录"));
        if(s.kind()!=SessionKind.PLATFORM || s.restricted() || s.channel()!=SessionChannel.MINIAPP)
            throw new MemberAccessException(403,"请先授权手机号后进入客户本人入口");
        identityMapper.lockStatusById(s.identityId());
        var result=new ArrayList<Map<String,Object>>();
        for(var entry:settings.getScenes().entrySet().stream().sorted(Map.Entry.comparingByValue()).toList()) {
            long tenant=entry.getValue();
            var names=db.queryForList("SELECT name FROM tenant WHERE id=? AND status='ACTIVE' FOR NO KEY UPDATE",String.class,tenant);
            if(!names.isEmpty() && proofs.current(s.identityId(),tenant,s.openid())!=null
                    && db.queryForObject("SELECT count(*) FROM role WHERE identity_id=? AND tenant_id=? AND role_type='MEMBER' AND status='ACTIVE'",Long.class,s.identityId(),tenant)>0)
                result.add(Map.of("scene",entry.getKey(),"tenantName",names.get(0)));
        }
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",source);
        if(sessions.validateById(source).isEmpty() || db.queryForObject("SELECT count(*) FROM session WHERE id=? AND revoked=false AND expires_at>clock_timestamp()",Long.class,source)!=1)
            throw new MemberAccessException(401,"会话已失效，请重新登录");
        return Map.of("clinics",result);
    }
}
