package com.loopbase.kernel.identity.service;

import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Shared proof checks without a SessionService dependency (also used by session validation). */
@Service
public class MemberProofService {
    private final JdbcTemplate db;
    private final IdentityMapper identities;
    private final MemberSettings settings;
    public MemberProofService(JdbcTemplate db,IdentityMapper identities,MemberSettings settings) {
        this.db=db; this.identities=identities; this.settings=settings;
    }
    private String validProof() {
        return "a.status='VALID' AND a.application='MINIAPP' AND i.status='ACTIVE' AND a.verified_phone=i.phone "
            +"AND c.status='ACTIVE' AND c.identity_id=a.identity_id AND c.application=a.application "
            +"AND (a.source='WECHAT' OR (a.source='FAKE' AND ?)) ";
    }
    public Long current(long identity,long tenant,String openid) {
        var ids=db.queryForList("SELECT a.id FROM member_authorization a JOIN identity i ON i.id=a.identity_id "
            +"JOIN wechat_credential c ON c.id=a.credential_id WHERE "+validProof()+"AND a.identity_id=? AND a.tenant_id=? AND c.openid=?",
            Long.class,settings.allowFake(),identity,tenant,openid);
        return ids.isEmpty()?null:ids.get(0);
    }
    public static final String SUBJECT_ELIGIBLE = "g.status='ACTIVE' AND g.viewer_identity_id=i.id AND g.verified_phone=i.phone AND "
        +"((g.grant_type='SELF' AND g.scope='SELF_FULL' AND p.identity_id=i.id) OR "
        +"(g.grant_type='PROXY' AND g.scope='VISITS_ONLY' AND EXISTS(SELECT 1 FROM patient_contact pc JOIN clinic_contact cc ON cc.id=pc.contact_id AND cc.tenant_id=pc.tenant_id "
        +"WHERE pc.patient_id=g.patient_id AND pc.tenant_id=g.tenant_id AND pc.contact_id=g.contact_id AND pc.active AND pc.relationship<>'SELF' "
        +"AND pc.version=g.link_version AND cc.status='ACTIVE' AND cc.version=g.contact_version AND cc.phone=i.phone))) ";
    public boolean selected(Session s){return db.queryForObject("SELECT count(*) FROM member_subject_session WHERE session_id=?",Long.class,s.getId())>0;}
    public boolean isProxy(Session s){return db.queryForObject("SELECT count(*) FROM member_subject_session m JOIN patient_access_grant g ON g.id=m.grant_id WHERE m.session_id=? AND g.grant_type='PROXY'",Long.class,s.getId())>0;}
    public Long patient(Session s){if(!valid(s))return null;var ids=selected(s)?db.queryForList("SELECT patient_id FROM member_subject_session WHERE session_id=?",Long.class,s.getId()):db.queryForList("SELECT patient_id FROM member_patient_link WHERE authorization_id=? AND identity_id=? AND tenant_id=?",Long.class,s.getAuthorizationId(),s.getIdentityId(),s.getTenantId());return ids.size()==1?ids.get(0):null;}
    private String legacyScope(){return " AND (EXISTS(SELECT 1 FROM patient_access_grant g WHERE g.patient_id=l.patient_id AND g.tenant_id=l.tenant_id AND g.viewer_identity_id=i.id AND g.grant_type='SELF' AND g.status='ACTIVE' AND g.verified_phone=i.phone) OR "
        +"(NOT EXISTS(SELECT 1 FROM patient_access_grant g WHERE g.patient_id=l.patient_id AND g.tenant_id=l.tenant_id AND g.viewer_identity_id=i.id) AND NOT EXISTS(SELECT 1 FROM patient_history h WHERE h.patient_id=l.patient_id AND h.action='ACCESS_REVOKE' AND NOT EXISTS(SELECT 1 FROM patient_history x WHERE x.patient_id=h.patient_id AND x.action='ACCESS_RESTORE' AND x.id>h.id)))) ";}
    public boolean valid(Session s) {
        if(s.getChannel()!=SessionChannel.MINIAPP || s.getAuthorizationId()==null || s.getAuthorizationVersion()==null) return false;
        if(selected(s))return db.queryForObject("SELECT count(*) FROM member_authorization a JOIN identity i ON i.id=a.identity_id JOIN wechat_credential c ON c.id=a.credential_id "
            +"JOIN member_subject_session m ON m.session_id=? AND m.identity_id=a.identity_id AND m.tenant_id=a.tenant_id JOIN patient_access_grant g ON g.id=m.grant_id AND g.version=m.grant_version JOIN clinic_patient p ON p.id=m.patient_id AND p.tenant_id=m.tenant_id "
            +"WHERE "+validProof()+"AND "+SUBJECT_ELIGIBLE+"AND (g.grant_type='PROXY' OR EXISTS(SELECT 1 FROM member_patient_link l WHERE l.authorization_id=a.id AND l.patient_id=g.patient_id AND l.identity_id=i.id AND l.tenant_id=a.tenant_id)) AND a.id=? AND a.version=? AND a.identity_id=? AND a.tenant_id=? AND c.openid=?",Long.class,s.getId(),settings.allowFake(),s.getAuthorizationId(),s.getAuthorizationVersion(),s.getIdentityId(),s.getTenantId(),s.getOpenid())==1;
        return db.queryForObject("SELECT count(*) FROM member_authorization a JOIN identity i ON i.id=a.identity_id "
            +"JOIN wechat_credential c ON c.id=a.credential_id JOIN member_patient_link l ON l.authorization_id=a.id "
            +"WHERE "+validProof()+legacyScope()+"AND a.id=? AND a.version=? AND a.identity_id=? AND a.tenant_id=? AND c.openid=?",
            Long.class,settings.allowFake(),s.getAuthorizationId(),s.getAuthorizationVersion(),s.getIdentityId(),s.getTenantId(),s.getOpenid())==1;
    }
    public boolean selfRecipientEligible(long tenant,long patient,long identity){return db.queryForObject("SELECT count(*) FROM member_authorization a JOIN identity i ON i.id=a.identity_id JOIN wechat_credential c ON c.id=a.credential_id JOIN member_patient_link l ON l.authorization_id=a.id JOIN role r ON r.identity_id=i.id AND r.tenant_id=a.tenant_id JOIN tenant t ON t.id=a.tenant_id WHERE "+validProof()+legacyScope()+"AND a.tenant_id=? AND a.identity_id=? AND l.patient_id=? AND r.role_type='MEMBER' AND r.status='ACTIVE' AND t.status='ACTIVE'",Long.class,settings.allowFake(),tenant,identity,patient)>0;}
    public boolean allowFake() { return settings.allowFake(); }
    public void lockMember(Session s) {
        lockMemberPrefix(s);
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",s.getId());
    }
    /** Writes take their account/request locks before the terminal source-session lock. */
    public void lockMemberPrefix(Session s) {
        identities.lockStatusById(s.getIdentityId());
        db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",s.getTenantId());
        if(s.getAuthorizationId()!=null) db.queryForList("SELECT id FROM member_authorization WHERE id=? FOR UPDATE",s.getAuthorizationId());
        db.queryForList("SELECT g.id FROM patient_access_grant g JOIN member_subject_session m ON m.grant_id=g.id WHERE m.session_id=? FOR UPDATE OF g",s.getId());
    }
    public void invalidate(long identity) {
        db.update("UPDATE member_authorization SET status='INVALID',version=version+1 WHERE identity_id=? AND status='VALID'",identity);
    }
}
