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
    public boolean valid(Session s) {
        if(s.getChannel()!=SessionChannel.MINIAPP || s.getAuthorizationId()==null || s.getAuthorizationVersion()==null) return false;
        return db.queryForObject("SELECT count(*) FROM member_authorization a JOIN identity i ON i.id=a.identity_id "
            +"JOIN wechat_credential c ON c.id=a.credential_id JOIN member_patient_link l ON l.authorization_id=a.id "
            +"WHERE "+validProof()+"AND a.id=? AND a.version=? AND a.identity_id=? AND a.tenant_id=? AND c.openid=?",
            Long.class,settings.allowFake(),s.getAuthorizationId(),s.getAuthorizationVersion(),s.getIdentityId(),s.getTenantId(),s.getOpenid())==1;
    }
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
    }
    public void invalidate(long identity) {
        db.update("UPDATE member_authorization SET status='INVALID',version=version+1 WHERE identity_id=? AND status='VALID'",identity);
    }
}
