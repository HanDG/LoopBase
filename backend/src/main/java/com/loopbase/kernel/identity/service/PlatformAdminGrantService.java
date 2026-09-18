package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AdminOperatorKind;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.domain.GrantorKind;
import com.loopbase.kernel.identity.domain.GrantStatus;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.IdentityStatus;
import com.loopbase.kernel.identity.domain.PlatformAdminGrant;
import com.loopbase.kernel.identity.domain.Role;
import com.loopbase.kernel.identity.domain.Session;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.PlatformAdminGrantMapper;
import com.loopbase.kernel.identity.mapper.RoleMapper;
import com.loopbase.kernel.identity.mapper.SessionMapper;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 平台管理员授权域服务（计划 T4 / §8 ② v5–v8 冻结项 + v9 单一权威源）：
 * bootstrap、授予、停用、在位判定全部只读写 platform_admin_grant——
 * 不写任何 role 表平台管理员行（§10 单一权威源断言）。
 *
 * <p>授权域全部写操作（bootstrap、授予、停用）共用 grant 域串行化：事务首句
 * {@code pg_advisory_xact_lock(920501)}——bootstrap 锁内「表空检查 + 写入」单事务
 * （并发至多一个成功，v7）；停用锁内「active 计数 &gt; 1 校验 + 置 REVOKED + 撤销该身份
 * 平台会话」单事务（并发互停至多一个提交，v8）。AdminGuard 在事务外校验操作人，
 * 存在 TOCTOU 窗口（操作人在 Guard 放行后被停用）：授予与停用在锁内重校验操作人
 * active grant 才变更——在途请求的操作人若已失效，必须在此闭合（§4a「只能由持
 * active grant 的既有管理员执行」）。bootstrap 一次性持久化消费条件 = 表空
 * （表内任何记录——含已停用——即永久拒绝，不依赖事后删除配置）。
 */
@Service
public class PlatformAdminGrantService {

    /** grant 域串行化锁键（计划 T4 指定）。 */
    static final long GRANT_DOMAIN_LOCK_KEY = 920501L;

    /** bootstrap / 授予结果视图。 */
    public record GrantView(Long grantId, Long identityId, String phone, GrantStatus status) {
    }

    private final PlatformAdminGrantMapper grantMapper;
    private final RoleMapper roleMapper;
    private final SessionMapper sessionMapper;
    private final IdentityMapper identityMapper;
    private final IdentityService identityService;
    private final AdminAuditService auditService;
    private final String bootstrapPhone;

    public PlatformAdminGrantService(PlatformAdminGrantMapper grantMapper, RoleMapper roleMapper,
                                     SessionMapper sessionMapper, IdentityMapper identityMapper,
                                     IdentityService identityService,
                                     AdminAuditService auditService,
                                     @Value("${loopbase.admin.bootstrap-phone:}") String bootstrapPhone) {
        this.grantMapper = grantMapper;
        this.roleMapper = roleMapper;
        this.sessionMapper = sessionMapper;
        this.identityMapper = identityMapper;
        this.identityService = identityService;
        this.auditService = auditService;
        this.bootstrapPhone = bootstrapPhone;
    }

    /**
     * grant 域串行化入口（T6 §8a 复审修复）：授权域外的写路径（登录确认换发 complete）
     * 进入与授予/停用互斥的临界区时调用——事务内先锁域、再重验 active grant，
     * 撤权并发窗口内不签发管理员会话。随事务提交/回滚自动释放。
     */
    public void lockGrantDomain() {
        grantMapper.advisoryXactLock(GRANT_DOMAIN_LOCK_KEY);
    }

    /** 空库 bootstrap 首位管理员（授予人 = system-bootstrap，表示空间分离）。 */
    @Transactional
    public GrantView bootstrap() {
        if (bootstrapPhone == null || bootstrapPhone.isBlank()) {
            throw new AdminGrantException("bootstrap 手机号未配置（loopbase.admin.bootstrap-phone）");
        }
        grantMapper.advisoryXactLock(GRANT_DOMAIN_LOCK_KEY);
        Long rows = grantMapper.selectCount(null);
        if (rows != null && rows > 0) {
            throw new AdminGrantException("bootstrap 已消费：管理授权表非空，永久拒绝");
        }
        Identity grantee = identityService.locateOrCreateByPhone(bootstrapPhone);
        PlatformAdminGrant grant = insertGrant(grantee.getId(), GrantorKind.SYSTEM_BOOTSTRAP, null);
        auditService.record(AuditScope.PLATFORM,
                AdminAuditOpCode.ADMIN_BOOTSTRAP,
                AdminOperatorKind.SYSTEM_BOOTSTRAP, null,
                grantee.getId(), affectedTenantsOf(grantee.getId()), "phone=" + bootstrapPhone);
        return new GrantView(grant.getId(), grantee.getId(), grantee.getPhone(), grant.getStatus());
    }

    /**
     * 既有管理员授予他人（被授予身份可无凭证——可认领状态，§3a）。
     *
     * <p>锁序（P1 第二轮修复——复审实证 40P01 后定稿，本轮画图）：grant 域 advisory →
     * 操作人在位重验（域内）→ 定位被授予身份 → ADMIN_GRANT 审计 INSERT（operator /
     * target / tenant FK 对被授予身份、操作人、受影响租户取 FOR KEY SHARE——审计先行，
     * revoke F3 同型位置交换；参数不依赖锁后结果，重排零语义）→ 被授予身份行 FOR UPDATE
     * （v3.1 协议）→ insert grant（FK KEY SHARE 自持）→ commit。锁内重验：grantee 仍
     * ACTIVE（P1：并发合并提交后不得向 MERGED 身份插入 ACTIVE grant——僵尸 grant 污染
     * 「至少一名在位」计数且 bootstrap 永久拒绝）。非 ACTIVE → 拒绝，同事务回滚：零
     * grant、零 ADMIN_GRANT 审计、零会话副作用。操作人在位由 requireActiveOperator 在
     * 域 advisory 内闭合（并发 revoke 同域串行化；并发合并以操作人为 keep 不触碰其
     * grant、以操作人为 from 因持 active grant 被合并锁内拒绝）——操作人身份行不取
     * FOR UPDATE。
     *
     * <p>与合并逐交错评估（合并不取 grant 域 advisory——行锁是唯一互斥手段；「同一管理员
     * 并发授予与合并」是必须覆盖的重叠，P1 第二轮实证边）：
     * (1) grantee 恰为合并 from：授予对 from 行取审计 KEY SHARE 与随后的 FOR UPDATE，
     *     合并对 from 行取 FOR UPDATE——同点串行化：先得者推进完整，后得者锁内重验见
     *     对方提交的新状态而拒绝（授予见 MERGED 拒；合并见 from 持 active grant 拒）
     *     ——单向等待无环。
     * (2) 操作人恰为合并 keep（keep 可为在位管理员；操作人持 active grant，合并锁内已
     *     拒 from 持 active grant，操作人不可能出现在 from 侧）：授予的审计 KEY SHARE
     *     排在 grantee 行锁之前 → 双方对 keep 行按序串行化，授予持 grantee 行锁时不
     *     再等 keep 行——无环。
     * (3) 合并操作人恰为授予操作人（第二轮实证死锁边）：合并尾部审计对操作人行取
     *     KEY SHARE——授予对操作人行至多持审计 KEY SHARE，KEY SHARE × KEY SHARE 兼容
     *     共享、互不等待；授予独占足迹只剩 grantee 行 FOR UPDATE，与合并 from 锁同点
     *     串行化——无环。首轮修法（操作人 + grantee 双行 FOR UPDATE、id 升序）在此重叠
     *     上实证 40P01：授予持操作人行等 grantee 行 × 合并持 from/keep 至尾部审计对
     *     操作人行 KEY SHARE 互等成环（PG 杀其一 → 500）——审计先行 + 仅 grantee 行锁
     *     即闭合此边（双行锁回退为单锁，操作人行降至兼容的 KEY SHARE）。
     * (4) 与绑定 / 换手机号 / 登录确认 / 会话轮换等单身份行锁路径：共享行串行化，互持
     *     另一行不可能；与全部取域 advisory 的授权域写路径（revoke / bootstrap /
     *     unbind CredentialUnbindService:122 / invitation 失效 InvitationService:65 /
     *     登录确认换发 LoginConfirmationService:402 / 角色撤权转让 RoleService:188,205,280 /
     *     租户开通停用 TenantService:66,112,138）同域串行化。总图无环。
     */
    @Transactional
    public GrantView grant(String phone, Long operatorIdentityId) {
        grantMapper.advisoryXactLock(GRANT_DOMAIN_LOCK_KEY);
        // 锁内重校验操作人在位：Guard 事务外校验后操作人可能已被停用（TOCTOU 闭合点）
        requireActiveOperator(operatorIdentityId);
        Identity grantee = identityService.locateOrCreateByPhone(phone);
        long granteeId = grantee.getId();
        // 审计先行（revoke F3 同型位置交换，锁序图见 javadoc）：ADMIN_GRANT 审计 INSERT
        // 的 operator/target FK KEY SHARE 排到 grantee 行锁之前——授予对操作人行至多持
        // KEY SHARE（与合并审计的 operator KEY SHARE 兼容共享，40P01 边不可达），独占
        // 足迹只剩 grantee 行 FOR UPDATE（与合并 from 锁同点串行化）。参数不依赖锁后
        // 结果，重排零语义；拒绝 / 重复授予时同事务回滚 → 零审计原样。
        auditService.record(AuditScope.PLATFORM,
                AdminAuditOpCode.ADMIN_GRANT,
                AdminOperatorKind.IDENTITY, operatorIdentityId,
                granteeId, affectedTenantsOf(granteeId), "phone=" + phone);
        // v3.1 身份行锁（P1）：grantee 行 FOR UPDATE，锁内重验仍 ACTIVE——并发合并已提交
        // 的 MERGED 必在此拒绝（零 grant / 零审计 / 零会话副作用——同事务回滚）
        String granteeStatus = identityMapper.lockStatusById(granteeId);
        if (!IdentityStatus.ACTIVE.name().equals(granteeStatus)) {
            throw new AdminGrantException("被授予身份已合并，不可授予管理授权");
        }
        PlatformAdminGrant grant;
        try {
            grant = insertGrant(granteeId, GrantorKind.NATURAL_IDENTITY, operatorIdentityId);
        } catch (DuplicateKeyException e) {
            // uk_grant_grantee_active：该身份已有 active 行（重复授予）；locateOrCreate 未新建身份，回滚零损失
            throw new AdminGrantException("该身份已有在位管理授权");
        }
        return new GrantView(grant.getId(), granteeId, grantee.getPhone(), grant.getStatus());
    }

    /**
     * 停用 grant：至少一名在位不变量 + 同事务撤销该身份平台会话（v8）。
     *
     * <p>审计前移到平台会话扫除之前（对称扫描 F3 修复，F1 同型位置交换）：admin_audit 的
     * grantee FK 使审计 INSERT 对 grantee identity 行取 FOR KEY SHARE——排在前维持
     * advisory → identity（含 FK KEY SHARE）→ session 全局锁序；排在尾（平台会话扫除
     * 之后）则与不取域锁但持 identity FOR UPDATE 的路径（selectTenant 轮换、
     * initiatePcLogin）互等成环：停用持扫除的平台会话行等审计 KEY SHARE × 轮换持
     * identity 行等该会话行 CAS，PG 死锁检测杀其一（500）。审计参数不依赖扫除结果，
     * 重排零语义变化（advisory 已串行并发 revoke，CAS=0 在校验后不可达，success-only
     * 审计语义不变）。
     */
    @Transactional
    public void revoke(Long grantId, Long operatorIdentityId) {
        grantMapper.advisoryXactLock(GRANT_DOMAIN_LOCK_KEY);
        // 锁内重校验操作人在位（TOCTOU 闭合点）：自停场景不受影响——校验先于变更，
        // 自身 grant 此刻仍 ACTIVE；在途停用他人者若已被停用则在此拒绝
        requireActiveOperator(operatorIdentityId);
        PlatformAdminGrant grant = grantMapper.selectById(grantId);
        if (grant == null || grant.getStatus() != GrantStatus.ACTIVE) {
            throw new AdminGrantException("授权不存在或已停用");
        }
        Long active = grantMapper.selectCount(Wrappers.<PlatformAdminGrant>lambdaQuery()
                .eq(PlatformAdminGrant::getStatus, GrantStatus.ACTIVE));
        if (active == null || active <= 1) {
            throw new AdminGrantException("至少一名在位平台管理员，拒绝停用最后一名");
        }
        int updated = grantMapper.update(null, Wrappers.<PlatformAdminGrant>lambdaUpdate()
                .eq(PlatformAdminGrant::getId, grantId)
                .eq(PlatformAdminGrant::getStatus, GrantStatus.ACTIVE)
                .set(PlatformAdminGrant::getStatus, GrantStatus.REVOKED)
                .set(PlatformAdminGrant::getRevokedAt, OffsetDateTime.now()));
        if (updated == 0) {
            throw new AdminGrantException("授权不存在或已停用");
        }
        // 审计先于平台会话扫除（javadoc：F3 锁序）——grantee FK KEY SHARE 先行
        auditService.record(AuditScope.PLATFORM,
                AdminAuditOpCode.ADMIN_REVOKE,
                AdminOperatorKind.IDENTITY, operatorIdentityId,
                grant.getGranteeIdentityId(), affectedTenantsOf(grant.getGranteeIdentityId()),
                "grantId=" + grantId);
        // 同一事务撤销该身份全部平台级会话（PLATFORM/PLATFORM_ADMIN；TENANT 会话是商户角色，不随 grant 停用）
        sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getIdentityId, grant.getGranteeIdentityId())
                .in(Session::getKind, SessionKind.PLATFORM, SessionKind.PLATFORM_ADMIN)
                .eq(Session::getRevoked, false)
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));
    }

    /** 锁内重校验操作人在位（§4a：授权域写操作只能由持 active grant 的既有管理员执行）。
     * T8 复审修复起公开：grant 域外写路径（租户开通）进同一域锁后复用既有重验语义。 */
    public void requireActiveOperator(Long operatorIdentityId) {
        if (!hasActiveGrant(operatorIdentityId)) {
            throw new AdminGrantException("操作人管理授权已失效");
        }
    }

    /** 在位判定（AdminGuard 动态校验 + 会话校验共用权威源）。 */
    public boolean hasActiveGrant(Long identityId) {
        Long count = grantMapper.selectCount(Wrappers.<PlatformAdminGrant>lambdaQuery()
                .eq(PlatformAdminGrant::getGranteeIdentityId, identityId)
                .eq(PlatformAdminGrant::getStatus, GrantStatus.ACTIVE));
        return count != null && count > 0;
    }

    private PlatformAdminGrant insertGrant(Long granteeIdentityId, GrantorKind grantorKind,
                                           Long grantorIdentityId) {
        PlatformAdminGrant grant = new PlatformAdminGrant();
        grant.setGranteeIdentityId(granteeIdentityId);
        grant.setGrantorKind(grantorKind);
        grant.setGrantorIdentityId(grantorIdentityId);
        grant.setStatus(GrantStatus.ACTIVE);
        grantMapper.insert(grant);
        return grant;
    }

    /** 受影响租户清单 = 该身份全部商户角色关系所在租户（§4a；含停用留痕行，去重升序）。
     * T14 解绑裁决复用（与授予/停用同一计算，避免复制）。 */
    public Long[] affectedTenantsOf(Long identityId) {
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, identityId));
        return roles.stream().map(Role::getTenantId).distinct().sorted().toArray(Long[]::new);
    }
}
