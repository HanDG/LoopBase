package com.loopbase.kernel.identity.service;

import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.*;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Self-service for the one password-backed administrator. No provisioning on reads. */
@Service
public class AdminAccountService {
    private final AdminPasswordMapper passwords;
    private final SessionMapper sessions;
    private final IdentityMapper identities;
    private final PlatformAdminGrantService grants;
    private final AdminAuditService audit;
    private final JdbcTemplate jdbc;
    private final AdminPasswordHash hash=new AdminPasswordHash();

    public AdminAccountService(AdminPasswordMapper passwords,SessionMapper sessions,IdentityMapper identities,
            PlatformAdminGrantService grants,AdminAuditService audit,JdbcTemplate jdbc) {
        this.passwords=passwords;this.sessions=sessions;this.identities=identities;
        this.grants=grants;this.audit=audit;this.jdbc=jdbc;
    }

    private AdminPasswordMapper.PasswordRow authorize(long identityId,long sessionId) {
        grants.lockGrantDomain();
        var identity=identities.lockStatusByIdNoKeyUpdate(identityId);
        var password=passwords.lock();
        var source=sessions.lockCurrent(sessionId);
        if (!"ACTIVE".equals(identity) || !grants.hasActiveGrant(identityId) || password==null
                || password.identityId()!=identityId || password.mustChange() || source==null
                || source.getIdentityId()!=identityId || source.getChannel()!=SessionChannel.PC
                || source.getKind()!=SessionKind.PLATFORM_ADMIN || Boolean.TRUE.equals(source.getRestricted())
                || Boolean.TRUE.equals(source.getRevoked()) || source.getExpiresAt()==null
                || !source.getExpiresAt().isAfter(OffsetDateTime.now())) return null;
        return password;
    }

    @Transactional
    public Map<String,Object> info(long identityId,long sessionId) {
        if (authorize(identityId,sessionId)==null) return null;
        var result=new java.util.LinkedHashMap<String,Object>();
        result.put("username","admin");
        result.put("activeWebSessions",jdbc.queryForObject("""
            SELECT count(*) FROM session s WHERE s.identity_id=? AND s.channel='PC'
            AND s.revoked=false AND s.restricted=false AND s.expires_at>clock_timestamp()
            AND (s.kind IN ('PLATFORM','PLATFORM_ADMIN') OR (s.kind='TENANT'
                AND EXISTS(SELECT 1 FROM role r WHERE r.identity_id=s.identity_id AND r.tenant_id=s.tenant_id
                    AND r.role_type=s.role_type AND r.status='ACTIVE' AND r.version=s.role_version)
                AND EXISTS(SELECT 1 FROM tenant t WHERE t.id=s.tenant_id AND t.status='ACTIVE' AND t.version=s.tenant_version)))
            """,Long.class,identityId));
        result.put("lastLoginAt",jdbc.queryForObject("SELECT max(created_at) FROM admin_audit WHERE operator_identity_id=? AND op_code='ADMIN_PASSWORD_LOGIN'",OffsetDateTime.class,identityId));
        return result;
    }

    @Transactional
    public int change(long identityId,long sessionId,String current,String next) {
        if (current==null || current.length()>128 || next==null || next.isBlank() || next.length()<12
                || next.length()>128 || next.equals(current) || next.equals("123456")) return 400;
        var row=authorize(identityId,sessionId);
        if (row==null) return 401;
        if (row.lockedUntil()!=null && row.lockedUntil().isAfter(OffsetDateTime.now())) return 429;
        if (!hash.matches(current,row.passwordHash())) {
            if (sessions.fenceCurrent(sessionId)!=1) return 401;
            int failures=row.lockedUntil()!=null?1:Math.min(5,row.failedAttempts()+1);
            passwords.attempts(failures,failures==5?OffsetDateTime.now().plusMinutes(15):null);
            return failures==5?429:400;
        }
        String encoded=hash.encode(next);
        // Hashing and lock waits can cross expiry; this is the write's authorization point.
        if (sessions.fenceCurrent(sessionId)!=1) return 401;
        passwords.change(encoded);
        sessions.revokeWeb(identityId,null);
        record(identityId,AdminAuditOpCode.ADMIN_PASSWORD_CHANGED,"已修改密码并结束全部网页登录");
        return 200;
    }

    @Transactional
    public int endOthers(long identityId,long sessionId) {
        if (authorize(identityId,sessionId)==null || sessions.fenceCurrent(sessionId)!=1) return 401;
        sessions.revokeWeb(identityId,sessionId);
        record(identityId,AdminAuditOpCode.ADMIN_OTHER_WEB_SESSIONS_ENDED,"已结束其他网页登录");
        return 200;
    }

    private void record(long id,AdminAuditOpCode operation,String summary) {
        audit.record(AuditScope.PLATFORM,operation,AdminOperatorKind.IDENTITY,id,id,
                grants.affectedTenantsOf(id),summary);
    }
}
