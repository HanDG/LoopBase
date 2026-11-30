package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.GrantStatus;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.IdentityStatus;
import com.loopbase.kernel.identity.domain.PlatformAdminGrant;
import com.loopbase.kernel.identity.domain.Role;
import com.loopbase.kernel.identity.domain.RoleStatus;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.Session;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.domain.Tenant;
import com.loopbase.kernel.identity.domain.TenantStatus;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.PlatformAdminGrantMapper;
import com.loopbase.kernel.identity.mapper.RoleMapper;
import com.loopbase.kernel.identity.mapper.SessionMapper;
import com.loopbase.kernel.identity.mapper.TenantMapper;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 会话服务（计划 T2/§6.2/§6.3 + T9 轮换）：四类会话的签发、校验、续期、撤销与换发
 * （D2 select-tenant / D18 back-to-platform）。
 *
 * <p>校验序（§6.2 表，每次请求）：撤销标记 → 过期 → 身份状态（MERGED 全拒）→ kind 对应校验
 * （PLATFORM_ADMIN 需 active grant 动态成立；TENANT 需 role active + 角色版本号相等 +
 * tenant active + 租户版本号相等）。受限（restricted）是会话行级标记，不影响有效性——
 * 端点面约束由过滤器承载。
 *
 * <p>续期 = 单条以「当前仍有效」为条件的 CAS UPDATE（规格 §8 触发的失效不可续）；
 * 撤权/停用/合并触发的失效因撤销标记或版本校验不过而 401。
 */
@Service
public class SessionService {

    /** 签发参数：四类会话统一签发原语（真实签发入口 = T5 登录/绑定、T6 PC 登录确认）。 */
    public record IssueSpec(
            Long identityId,
            SessionKind kind,
            boolean restricted,
            Long tenantId,
            RoleType roleType,
            Long roleVersion,
            Long tenantVersion,
            SessionChannel channel,
            String openid, Long authorizationId, Long authorizationVersion) {
        public IssueSpec(Long identityId, SessionKind kind, boolean restricted, Long tenantId,
                         RoleType roleType, Long roleVersion, Long tenantVersion, SessionChannel channel, String openid) {
            this(identityId,kind,restricted,tenantId,roleType,roleVersion,tenantVersion,channel,openid,null,null);
        }
    }

    /** 签发结果：明文 token 仅此一次返回（服务端只存哈希，§6.3）；
     * sessionId = 会话行 id（M1 修复 P1：调用方须把签发行持久绑定到业务事务时使用）。 */
    public record IssuedSession(String token, OffsetDateTime expiresAt, Long sessionId) {
    }

    /** 校验通过后的会话上下文（过滤器注入请求属性 / 端点读取）。 */
    public record SessionView(
            Long sessionId,
            Long identityId,
            String phone,
            SessionKind kind,
            boolean restricted,
            Long tenantId,
            RoleType roleType,
            SessionChannel channel,
            String openid) {
    }

    private final SessionMapper sessionMapper;
    private final IdentityMapper identityMapper;
    private final RoleMapper roleMapper;
    private final TenantMapper tenantMapper;
    private final PlatformAdminGrantMapper grantMapper;
    private final TokenGenerator tokenGenerator;
    private final MemberProofService memberProofs;
    private final Duration ttl;
    private final boolean miniappAdminEnabled;

    public SessionService(SessionMapper sessionMapper, IdentityMapper identityMapper,
                          RoleMapper roleMapper, TenantMapper tenantMapper,
                          PlatformAdminGrantMapper grantMapper, TokenGenerator tokenGenerator, MemberProofService memberProofs,
                          @Value("${loopbase.session.ttl-hours:12}") long ttlHours,
                          @Value("${loopbase.admin.miniapp-enabled:false}") boolean miniappAdminEnabled) {
        this.sessionMapper = sessionMapper;
        this.identityMapper = identityMapper;
        this.roleMapper = roleMapper;
        this.tenantMapper = tenantMapper;
        this.grantMapper = grantMapper;
        this.tokenGenerator = tokenGenerator;
        this.memberProofs = memberProofs;
        this.ttl = Duration.ofHours(ttlHours);
        this.miniappAdminEnabled = miniappAdminEnabled;
    }

    public boolean miniappAdminEnabled() { return miniappAdminEnabled; }

    @Transactional
    public IssuedSession issue(IssueSpec spec) {
        if (!miniappAdminEnabled && spec.channel()==SessionChannel.MINIAPP && spec.kind()==SessionKind.PLATFORM_ADMIN)
            throw new IllegalArgumentException("平台管理仅支持网页登录");
        String token = tokenGenerator.newToken();
        OffsetDateTime expiresAt = OffsetDateTime.now().plus(ttl);
        Session row = new Session();
        row.setTokenHash(tokenGenerator.hash(token));
        row.setIdentityId(spec.identityId());
        row.setKind(spec.kind());
        row.setRestricted(spec.restricted());
        row.setTenantId(spec.tenantId());
        row.setRoleType(spec.roleType());
        row.setRoleVersion(missingAsZero(spec.roleVersion()));
        row.setTenantVersion(missingAsZero(spec.tenantVersion()));
        row.setChannel(spec.channel());
        row.setOpenid(spec.openid());
        row.setAuthorizationId(spec.authorizationId());
        row.setAuthorizationVersion(spec.authorizationVersion());
        row.setExpiresAt(expiresAt);
        row.setRevoked(false);
        sessionMapper.insert(row);
        return new IssuedSession(token, expiresAt, row.getId());
    }

    /** 撤销某身份全部 MINIAPP 通道会话（计划 T14 解绑裁决：凭证失效后小程序会话随身份凭证态收口）。
     * 条件 UPDATE（revoked=false → true + revoked_at，幂等）；随调用方事务提交/回滚。 */
    @Transactional
    public void revokeMiniappForIdentity(Long identityId) {
        sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getIdentityId, identityId)
                .eq(Session::getChannel, SessionChannel.MINIAPP)
                .eq(Session::getRevoked, false)
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));
    }

    /** 撤销某身份全部通道会话（计划 T15 合并：from 身份的全部会话随合并失效，PC/小程序/
     * 租户全通道——被合并身份不再存活，任一通道会话均不得残留）。
     * 条件 UPDATE（revoked=false → true + revoked_at，幂等）；随调用方事务提交/回滚。 */
    @Transactional
    public void revokeAllForIdentity(Long identityId) {
        sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getIdentityId, identityId)
                .eq(Session::getRevoked, false)
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));
    }

    /** 按 Bearer 明文 token 校验（token_hash 唯一索引定位）；无效一律 empty（不区分原因，防探测）。 */
    @Transactional
    public Optional<SessionView> validate(String token) {
        Session row = sessionMapper.selectOne(Wrappers.<Session>lambdaQuery()
                .eq(Session::getTokenHash, tokenGenerator.hash(token)));
        if (row == null) {
            return Optional.empty();
        }
        if (row.getKind()==SessionKind.TENANT && row.getRoleType()==RoleType.MEMBER) {
            memberProofs.lockMember(row);
            row=sessionMapper.selectCurrentById(row.getId());
        }
        return validateRow(row);
    }

    /** Recheck the authenticated source inside a business transaction, after its ordered locks. */
    public Optional<SessionView> validateById(Long sessionId) {
        Session row = sessionMapper.selectCurrentById(sessionId);
        return row == null ? Optional.empty() : validateRow(row);
    }

    /**
     * 续期（计划 §6.3）：单条 CAS UPDATE 承载完整有效性（撤销/过期/身份状态/kind 对应校验
     * 全部并入 WHERE 谓词），不存在「先校验后延展」的间隙；影响 0 行 = 已失效 → null（401）。
     */
    @Transactional
    public OffsetDateTime renew(Long sessionId) {
        Session row=sessionMapper.selectCurrentById(sessionId);
        if(row!=null && row.getKind()==SessionKind.TENANT && row.getRoleType()==RoleType.MEMBER) {
            memberProofs.lockMember(row);
            if(validateById(sessionId).isEmpty()) return null;
            OffsetDateTime expires=OffsetDateTime.now().plus(ttl);
            return (memberProofs.selected(row)?sessionMapper.casExtendSubjectMember(sessionId,expires,memberProofs.allowFake()):sessionMapper.casExtendMember(sessionId,expires,memberProofs.allowFake()))>0?expires:null;
        }
        OffsetDateTime newExpiresAt = OffsetDateTime.now().plus(ttl);
        return sessionMapper.casExtend(sessionId, newExpiresAt) > 0 ? newExpiresAt : null;
    }

    /** 撤销本会话（登出）；条件更新保证幂等。 */
    public void revoke(Long sessionId) {
        sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getId, sessionId)
                .eq(Session::getRevoked, false)
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));
    }

    /**
     * 撤销某身份在某租户的全部会话（计划 T11 撤权/转让；CAS revoked=false→true）。
     * 撤权范围 = 该身份该租户：平台会话（tenant_id NULL）不受影响——被撤前台仍可
     * 平台重登（我的商户为空，§10）。与并发轮换签发（selectTenant）的交错由统一
     * identity → session 锁序承载（T11 修复轮）：轮换持 identity 行锁至签发提交，
     * 本扫除要么先行（轮换读到已停用角色而拒绝），要么排其后（必然覆盖新签发会话行）
     * ——「迟到轮换会话带旧版本号逃过扫除、重新入职后复活」的交错不再可达。
     */
    @Transactional
    public void revokeForIdentityTenant(Long identityId, Long tenantId) {
        sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getIdentityId, identityId)
                .eq(Session::getTenantId, tenantId)
                .eq(Session::getRevoked, false)
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));
    }

    /**
     * 撤销某租户的全部会话（计划 T11 停用；CAS revoked=false→true）。撤销标记使
     * 重新启用不复活旧会话（§8 v4 启用不递增版本、不动会话）；停用与并发签发交错时，
     * 停用提交后才提交的新 TENANT 会话由 tenant version+1 的版本等值校验兜底 401
     * （validateRow 双保险，§6.2）。
     */
    @Transactional
    public void revokeAllForTenant(Long tenantId) {
        sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getTenantId, tenantId)
                .eq(Session::getRevoked, false)
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));
    }

    /** 校验序：撤销 → 过期 → 身份状态 → kind 对应校验（§6.2 表）。 */
    private Optional<SessionView> validateRow(Session s) {
        if (Boolean.TRUE.equals(s.getRevoked())) {
            return Optional.empty();
        }
        if (s.getExpiresAt() == null || s.getExpiresAt().isBefore(OffsetDateTime.now())) {
            return Optional.empty();
        }
        Identity identity = identityMapper.selectById(s.getIdentityId());
        if (identity == null || identity.getStatus() != IdentityStatus.ACTIVE) {
            return Optional.empty();
        }
        switch (s.getKind()) {
            case PLATFORM -> {
                // 受限会话的有效性与普通平台会话相同；端点面约束由过滤器承载（§6.2）
            }
            case PLATFORM_ADMIN -> {
                if ((!miniappAdminEnabled && s.getChannel()==SessionChannel.MINIAPP) || !hasActiveGrant(s.getIdentityId())) {
                    return Optional.empty();
                }
            }
            case TENANT -> {
                if(s.getRoleType()==RoleType.MEMBER && !memberProofs.valid(s)) return Optional.empty();
                // 只查 active 行：部分唯一索引允许同三元组保留 DISABLED 历史行 + 新 ACTIVE 行并存
                Role role = roleMapper.selectOne(Wrappers.<Role>lambdaQuery()
                        .eq(Role::getIdentityId, s.getIdentityId())
                        .eq(Role::getTenantId, s.getTenantId())
                        .eq(Role::getRoleType, s.getRoleType())
                        .eq(Role::getStatus, RoleStatus.ACTIVE));
                if (role == null || missingAsZero(role.getVersion()) != missingAsZero(s.getRoleVersion())) {
                    return Optional.empty();
                }
                Tenant tenant = tenantMapper.selectById(s.getTenantId());
                if (tenant == null || tenant.getStatus() != TenantStatus.ACTIVE
                        || missingAsZero(tenant.getVersion()) != missingAsZero(s.getTenantVersion())) {
                    return Optional.empty();
                }
            }
        }
        return Optional.of(new SessionView(s.getId(), s.getIdentityId(), identity.getPhone(),
                s.getKind(), Boolean.TRUE.equals(s.getRestricted()), s.getTenantId(), s.getRoleType(),
                s.getChannel(), s.getOpenid()));
    }

    private static long missingAsZero(Long value) {
        return value == null ? 0L : value;
    }

    // ---------------------------------------------------------------- T9 轮换（D2/D18）

    /**
     * 换发租户会话（计划 T9 / D2 TENANT 唯一入口）：来源会话必须为平台级（PLATFORM 或
     * PLATFORM_ADMIN，非受限；受限会话已被过滤器挡在端点之外，此处为服务层防御），
     * 事务内重验身份 ACTIVE、目标租户存在且 ACTIVE、身份在该租户持有 active 商户角色
     * （OWNER/FRONTDESK——MEMBER 不构成商户端入口资格，§2 规则 3；Sol P1 修复），
     * 以当前角色/租户版本冻结进 TENANT 会话（下一请求校验即版本等值，§6.2），
     * CAS 撤销当前平台会话后签发——撤旧签新同事务，撤销记录落在旧会话行
     * （revoked = true + revokedAt；§10 商户切换断言组）。撤销 CAS 谓词 = 未撤销 ∧
     * 执行时刻未过期（clock_timestamp，见 {@link #revokeForRotation}）——过滤器校验
     * 后恰过期的源会话 0 行即拒（Sol P1 原子收口）。通道与 openid 继承来源会话
     * （管理员兼商户角色经 MINIAPP/PC 同路进入，openid 冻结纪律不变）。
     *
     * <p>锁序（T11 修复轮 P1-1/P1-2）：读角色快照前持 identity 行锁
     * （{@link IdentityMapper#lockStatusById}）直至签发提交——与撤权/转让的 identity →
     * session 单向锁序一致。撤权（先锁 identity 再扫会话）要么先于此提交（快照读到
     * 已停用角色 → 拒绝），要么排在其后（其会话扫除必然覆盖本事务签发的会话行）——
     * 不存在「快照读于撤权前、会话插于撤权后」的逃逸交错（该会话带旧版本号逃过扫除，
     * 重新入职后版本等值复活的洞已由回归钉死）。不与 grant 域锁交互：本方法不读写 grant；
     * 并发角色停用/租户停用的版本递增与签发交错时，新会话最多携带旧版本、下一请求即
     * 401（fail-closed，同 §6.2「下一次请求即失效」纪律）。
     */
    @Transactional
    public IssuedSession selectTenant(Long currentSessionId, Long targetTenantId) {
        if (targetTenantId == null) {
            throw new SessionRotationException("缺少目标租户");
        }
        Session current = requireRotatable(currentSessionId, false);
        requireActiveIdentity(current.getIdentityId());
        identityMapper.lockStatusById(current.getIdentityId());
        Role role = activeMerchantRoleFor(current.getIdentityId(), targetTenantId)
                .orElseThrow(() -> new SessionRotationException("无该租户的活跃角色"));
        Tenant tenant = tenantMapper.selectById(targetTenantId);
        if (tenant == null || tenant.getStatus() != TenantStatus.ACTIVE) {
            throw new SessionRotationException("目标租户不存在或已停用");
        }
        revokeForRotation(currentSessionId);
        return issue(new IssueSpec(current.getIdentityId(), SessionKind.TENANT, false,
                targetTenantId, role.getRoleType(), role.getVersion(), tenant.getVersion(),
                current.getChannel(), current.getOpenid()));
    }

    /**
     * 返回平台会话（计划 T9 / D18 对称轮换）：来源会话必须为 TENANT，事务内重验身份
     * ACTIVE，CAS 撤销当前租户会话后按 grant 动态判定换发目标（v3.1）——
     * 无 active grant → PLATFORM；有 → PLATFORM_ADMIN（管理员兼商户角色从本人商户
     * 返回后重获管理员会话，grant 不因进入商户失效）。撤旧签新同事务，撤销记录落在
     * 旧会话行；撤销 CAS 谓词 = 未撤销 ∧ 执行时刻未过期（与 selectTenant 同门，Sol P1
     * 原子收口）。换发目标不在 grant 域锁内判定：并发停用 grant 交错时，新会话最多
     * 携带此刻已失效的授权、下一请求 401（会话校验同为 grant 权威源，§6.2/T8 分层真相）。
     *
     * <p>锁序（T11 修复轮 P1-2）：写 session（撤销 CAS + 新行 INSERT 的 identity FK
     * FOR KEY SHARE）前持 identity 行锁直至提交——与撤权/转让的 identity → session
     * 单向锁序一致。修复前本路径 UPDATE session → INSERT(FK) 与撤权 identity FOR
     * UPDATE → session UPDATE 反向，真实交错成环（PG 死锁检测杀其一 → 500）。
     */
    @Transactional
    public IssuedSession backToPlatform(Long currentSessionId) {
        Session current = requireRotatable(currentSessionId, true);
        requireActiveIdentity(current.getIdentityId());
        identityMapper.lockStatusById(current.getIdentityId());
        if(current.getRoleType()==RoleType.MEMBER) {
            memberProofs.lockMember(current);
            if(validateById(currentSessionId).isEmpty()) throw new SessionRotationException("客户本人授权已失效，请重新登录");
        }
        revokeForRotation(currentSessionId);
        SessionKind kind = (miniappAdminEnabled || current.getChannel()==SessionChannel.PC) && hasActiveGrant(current.getIdentityId())
                ? SessionKind.PLATFORM_ADMIN : SessionKind.PLATFORM;
        return issue(new IssueSpec(current.getIdentityId(), kind, false, null, null, null, null,
                current.getChannel(), current.getOpenid()));
    }

    /** PLATFORM_ADMIN 会话校验（§6.2）与 back-to-platform 换发目标判定共用的 grant 权威判定。 */
    private boolean hasActiveGrant(Long identityId) {
        Long grants = grantMapper.selectCount(Wrappers.<PlatformAdminGrant>lambdaQuery()
                .eq(PlatformAdminGrant::getGranteeIdentityId, identityId)
                .eq(PlatformAdminGrant::getStatus, GrantStatus.ACTIVE));
        return grants != null && grants > 0;
    }

    /**
     * 轮换前提：会话行存在、未撤销、形态符合。selectTenant 接受平台级非受限会话，
     * backToPlatform 仅接受 TENANT 会话（both 参数语义化错误消息）。
     */
    private Session requireRotatable(Long sessionId, boolean expectTenant) {
        if (sessionId == null) {
            throw new SessionRotationException("缺少会话");
        }
        Session session = sessionMapper.selectById(sessionId);
        if (session == null || Boolean.TRUE.equals(session.getRevoked())) {
            throw new SessionRotationException("会话已失效");
        }
        if (expectTenant) {
            if (session.getKind() != SessionKind.TENANT) {
                throw new SessionRotationException("仅租户会话可返回平台");
            }
        } else if (session.getKind() == SessionKind.TENANT
                || Boolean.TRUE.equals(session.getRestricted())) {
            throw new SessionRotationException("仅平台会话可切换商户");
        }
        return session;
    }

    /**
     * 轮换撤销（CAS）：WHERE = 未撤销 ∧ 执行时刻未过期——影响 0 行即拒绝，防一会话
     * 双换发（T6 complete 同型门闩）与过期源会话换发（Sol P1：「过滤器校验后恰过期
     * 」的窗口由本谓词原子收口，不能仅靠请求入口时点快照）。过期判定锚 = SQL 侧
     * clock_timestamp()（执行时刻逐次求值）：READ COMMITTED 下被行锁阻塞的 UPDATE
     * 在锁释放后经 EPQ 对最新行版本重评估 WHERE，Java 侧绑定参数冻结于语句发出
     * 时刻会误放行排队跨过期的语句（F6 实证，同 confirm CONFIRMED CAS 形态）。
     */
    private void revokeForRotation(Long sessionId) {
        int revoked = sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getId, sessionId)
                .eq(Session::getRevoked, false)
                .apply("expires_at > clock_timestamp()")
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));
        if (revoked == 0) {
            throw new SessionRotationException("会话已过期或已被并发换发或撤销");
        }
    }

    /** 换发事务内重验身份 ACTIVE（validateRow 的请求时刻判断与写入点之间 TOCTOU 收口，fail-closed）。 */
    private void requireActiveIdentity(Long identityId) {
        Identity identity = identityMapper.selectById(identityId);
        if (identity == null || identity.getStatus() != IdentityStatus.ACTIVE) {
            throw new SessionRotationException("身份状态不可签发会话");
        }
    }

    /**
     * 目标租户上的活跃商户角色（OWNER/FRONTDESK——MEMBER 不构成商户端入口资格，
     * §2 规则 3；Sol P1 修复）。v1 一人一商户角色为建模常态（§2 规则 4 角色分工），
     * 同租户双角色数据面不排除——防御性 OWNER 优先、否则取任意 active 行。
     */
    private Optional<Role> activeMerchantRoleFor(Long identityId, Long tenantId) {
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, identityId)
                .eq(Role::getTenantId, tenantId)
                .in(Role::getRoleType, RoleType.OWNER, RoleType.FRONTDESK)
                .eq(Role::getStatus, RoleStatus.ACTIVE));
        Optional<Role> owner = roles.stream()
                .filter(role -> role.getRoleType() == RoleType.OWNER).findFirst();
        return owner.isPresent() ? owner : roles.stream().findFirst();
    }
}
