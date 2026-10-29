package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.AdminPasswordMapper;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Narrow PC admin credential; never creates an identity or grants a privilege. */
@Service
public class AdminPasswordService {
    public record Result(int status, boolean requiresPasswordChange, SessionService.IssuedSession session) { }
    private final AdminPasswordMapper passwords;
    private final IdentityMapper identities;
    private final PlatformAdminGrantService grants;
    private final SessionService sessions;
    private final AdminAuditService audit;
    private final String bootstrapPhone;
    private final AdminPasswordHash hash = new AdminPasswordHash();
    private final String dummyHash = hash.encode("unassigned-admin-credential");

    public AdminPasswordService(AdminPasswordMapper passwords, IdentityMapper identities,
            PlatformAdminGrantService grants, SessionService sessions, AdminAuditService audit,
            @Value("${loopbase.admin.bootstrap-phone:}") String bootstrapPhone) {
        this.passwords=passwords;
        this.identities=identities;
        this.grants=grants;
        this.sessions=sessions;
        this.audit=audit;
        this.bootstrapPhone=bootstrapPhone;
    }

    /** Return rejections so failed-attempt updates commit instead of rolling back with an exception. */
    @Transactional
    public Result authenticate(String username, String password, String newPassword, boolean activate) {
        if (password==null || password.isEmpty() || password.length()>128 || username==null || username.length()>64)
            return rejected(400);
        if (!"admin".equals(username)) {
            hash.matches(password,dummyHash);
            return rejected(401);
        }
        if (activate && (newPassword==null || newPassword.isBlank()
                || newPassword.length()<12 || newPassword.length()>128 || newPassword.equals("123456")))
            return rejected(400);

        grants.lockGrantDomain();
        var existing=passwords.find();
        Long id=existing==null ? bootstrapIdentity() : existing.identityId();
        if (id==null || !"ACTIVE".equals(identities.lockStatusByIdNoKeyUpdate(id)) || !grants.hasActiveGrant(id)) {
            hash.matches(password,dummyHash);
            return rejected(401);
        }
        // A phone change can commit while initialization waits for the identity lock.
        if (existing==null && !bootstrapPhone.equals(identities.selectById(id).getPhone())) {
            hash.matches(password,dummyHash);
            return rejected(401);
        }
        // Only an already-authorized bootstrap identity gets the once-only initial credential.
        if (existing==null) passwords.provision(id,hash.encode("123456"));
        var row=passwords.lock();
        var now=java.time.OffsetDateTime.now();
        if (row.lockedUntil()!=null && row.lockedUntil().isAfter(now)) return rejected(429);
        if (!hash.matches(password,row.passwordHash())) {
            int failures=row.lockedUntil()!=null ? 1 : Math.min(5,row.failedAttempts()+1);
            passwords.attempts(failures,failures==5 ? now.plusMinutes(15) : null);
            return rejected(failures==5 ? 429 : 401);
        }
        if (activate) {
            if (!row.mustChange()) return rejected(409);
            passwords.activate(hash.encode(newPassword));
            audit.record(AuditScope.PLATFORM,AdminAuditOpCode.ADMIN_INITIAL_PASSWORD_CHANGED,
                    AdminOperatorKind.IDENTITY,id,id,grants.affectedTenantsOf(id),"initial password replaced");
        } else {
            passwords.attempts(0,null);
            if (row.mustChange()) return new Result(200,true,null);
        }
        var session=sessions.issue(new SessionService.IssueSpec(id,SessionKind.PLATFORM_ADMIN,
                false,null,null,null,null,SessionChannel.PC,null));
        audit.record(AuditScope.PLATFORM,AdminAuditOpCode.ADMIN_PASSWORD_LOGIN,
                AdminOperatorKind.IDENTITY,id,id,grants.affectedTenantsOf(id),"PC password login");
        return new Result(200,false,session);
    }

    private Long bootstrapIdentity() {
        if (bootstrapPhone==null || bootstrapPhone.isBlank()) return null;
        Identity identity=identities.selectOne(Wrappers.<Identity>lambdaQuery()
                .eq(Identity::getPhone,bootstrapPhone).eq(Identity::getStatus,IdentityStatus.ACTIVE));
        return identity==null ? null : identity.getId();
    }

    private Result rejected(int status) { return new Result(status,false,null); }
}
