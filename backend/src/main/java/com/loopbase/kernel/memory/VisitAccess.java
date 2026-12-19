package com.loopbase.kernel.memory;

import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.*;
import com.loopbase.kernel.identity.service.*;
import com.loopbase.kernel.ledger.PointService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** The existing visit permission/lock prefix is shared by appointments and personal plans. */
@Service
public class VisitAccess {
    private final JdbcTemplate db;
    private final SessionService sessions;
    private final SessionMapper rows;
    private final IdentityMapper identities;
    private final MemberProofService proofs;
    private final PlatformAdminGrantService grants;
    record Actor(long source,long identity,long tenant,Long patient,RoleType role,boolean member) { }
    public VisitAccess(JdbcTemplate db,SessionService sessions,SessionMapper rows,IdentityMapper identities,MemberProofService proofs,PlatformAdminGrantService grants){this.db=db;this.sessions=sessions;this.rows=rows;this.identities=identities;this.proofs=proofs;this.grants=grants;}
    private PointService.Rejected reject(int status,String message){return new PointService.Rejected(status,"appointment_rejected",message);}
    SessionService.SessionView valid(long source,boolean member){var s=sessions.validateById(source).orElseThrow(()->reject(401,"访问已失效，请重新进入"));if(s.kind()!=SessionKind.TENANT || s.restricted() || (member?s.roleType()!=RoleType.MEMBER || s.channel()!=SessionChannel.MINIAPP:!Set.of(RoleType.OWNER,RoleType.FRONTDESK).contains(s.roleType())))throw reject(403,"请从客户本人或诊所入口进入");return s;}
    Actor actor(long source,boolean member,boolean write,Long patient){return actor(source,member,write,patient,null);}
    Actor actor(long source,boolean member,boolean write,Long patient,Long extraIdentity){
        var s=valid(source,member);if(write)grants.lockGrantDomain();
        if(member){var row=rows.selectCurrentById(source);if(row==null)throw reject(401,"访问已失效");proofs.lockMemberPrefix(row);s=valid(source,true);Long own=proofs.patient(row);if(own==null)throw reject(401,"客户授权已失效");if(patient!=null && !patient.equals(own))throw reject(404,"未找到可访问的来诊记录");patient=own;}
        else{
            Long target=null;if(patient!=null){var found=db.queryForList("SELECT identity_id FROM clinic_patient WHERE tenant_id=? AND id=?",Long.class,s.tenantId(),patient);if(found.isEmpty())throw reject(404,"未找到本诊所客户");target=found.get(0);}
            var ids=new TreeSet<Long>();ids.add(s.identityId());if(write && target!=null)ids.add(target);if(write && extraIdentity!=null)ids.add(extraIdentity);
            for(long identity:ids){
                boolean required=identity==s.identityId() || Objects.equals(target,identity);
                String status=write && Objects.equals(target,identity)?identities.lockStatusById(identity):identities.lockStatusByIdNoKeyUpdate(identity);
                if(required && !"ACTIVE".equals(status))throw reject(409,"身份已变化，请重新进入");
            }
            db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",s.tenantId());s=valid(source,false);
        }
        if(write && patient!=null)db.queryForList("SELECT id FROM clinic_patient WHERE tenant_id=? AND id=? FOR UPDATE",s.tenantId(),patient);
        return new Actor(source,s.identityId(),s.tenantId(),patient,s.roleType(),member);
    }
    void finish(Actor c){db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",c.source());var s=valid(c.source(),c.member());if(s.identityId()!=c.identity() || !Objects.equals(s.tenantId(),c.tenant()) || s.roleType()!=c.role() || db.queryForObject("SELECT count(*) FROM session WHERE id=? AND NOT revoked AND expires_at>clock_timestamp()",Long.class,c.source())!=1)throw reject(401,"访问已失效，本次未保存");}
}
