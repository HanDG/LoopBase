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
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 会话服务（计划 T2/§6.2/§6.3）：四类会话的签发、校验、续期、撤销。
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
            String openid) {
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
    private final Duration ttl;

    public SessionService(SessionMapper sessionMapper, IdentityMapper identityMapper,
                          RoleMapper roleMapper, TenantMapper tenantMapper,
                          PlatformAdminGrantMapper grantMapper, TokenGenerator tokenGenerator,
                          @Value("${loopbase.session.ttl-hours:12}") long ttlHours) {
        this.sessionMapper = sessionMapper;
        this.identityMapper = identityMapper;
        this.roleMapper = roleMapper;
        this.tenantMapper = tenantMapper;
        this.grantMapper = grantMapper;
        this.tokenGenerator = tokenGenerator;
        this.ttl = Duration.ofHours(ttlHours);
    }

    @Transactional
    public IssuedSession issue(IssueSpec spec) {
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
        row.setExpiresAt(expiresAt);
        row.setRevoked(false);
        sessionMapper.insert(row);
        return new IssuedSession(token, expiresAt, row.getId());
    }

    /** 按 Bearer 明文 token 校验（token_hash 唯一索引定位）；无效一律 empty（不区分原因，防探测）。 */
    public Optional<SessionView> validate(String token) {
        Session row = sessionMapper.selectOne(Wrappers.<Session>lambdaQuery()
                .eq(Session::getTokenHash, tokenGenerator.hash(token)));
        if (row == null) {
            return Optional.empty();
        }
        return validateRow(row);
    }

    /**
     * 续期（计划 §6.3）：单条 CAS UPDATE 承载完整有效性（撤销/过期/身份状态/kind 对应校验
     * 全部并入 WHERE 谓词），不存在「先校验后延展」的间隙；影响 0 行 = 已失效 → null（401）。
     */
    @Transactional
    public OffsetDateTime renew(Long sessionId) {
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
                Long grants = grantMapper.selectCount(Wrappers.<PlatformAdminGrant>lambdaQuery()
                        .eq(PlatformAdminGrant::getGranteeIdentityId, s.getIdentityId())
                        .eq(PlatformAdminGrant::getStatus, GrantStatus.ACTIVE));
                if (grants == null || grants == 0) {
                    return Optional.empty();
                }
            }
            case TENANT -> {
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
}
