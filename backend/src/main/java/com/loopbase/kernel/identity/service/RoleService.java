package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.Role;
import com.loopbase.kernel.identity.domain.RoleStatus;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.Tenant;
import com.loopbase.kernel.identity.domain.TenantStatus;
import com.loopbase.kernel.identity.domain.WechatApplication;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.RoleMapper;
import com.loopbase.kernel.identity.mapper.TenantMapper;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商户角色物化接口（计划 T8 落位；T9 消费收口与 activeMerchantRoles 同文件扩展；
 * T11 撤权双操作面与老板转让同文件扩展）。
 *
 * <p>物化语义（§4 消费物化同口径）：仅当该身份在该租户无 active 同角色行时插入新 active
 * 行——幂等跳过既有 active；永不重新激活已停用（DISABLED）角色行（重新授权 = 新行，
 * 不是旧行复活）。同一 (身份, 租户, 角色类型) 的 active 唯一性由 uk_role_identity_tenant_role_active
 * 部分唯一索引承载。
 *
 * <p>撤权（T11 / §8 v19）锁序：grant 域锁（T11 修复轮 P1-3：两操作面统一先入域锁——
 * 老板面 OWNER 校验重验与并发转让串行，管理员面操作人重验同型）→ 目标身份行锁
 * （{@link IdentityMapper#lockStatusById}，与绑定/消费/轮换同一串行化点）→ 失效未消费
 * 邀请（{@link InvitationService#invalidatePendingFrontdeskFor} 条件 UPDATE）→ 三元组
 * CAS 停 active 角色（identity 级语义：旧 roleId 亦停当前 active 行）→ 撤该身份该租户
 * 会话；管理员面落 ROLE_REVOKE 审计，老板面无管理审计（双操作面语义）。
 *
 * <p>转让（T11 / §8 v19）：grant 域锁串行化并发转让（全部读取发生在先到者提交后，
 * 结构性无双 OWNER）→ 前置校验（租户 ACTIVE、新老板身份在、在位老板在、非本人、
 * 持 MINIAPP 凭证）→ 锁 {旧, 新} 身份行（id 升序，与绑定单锁无环）→ 停旧老板
 * OWNER 行 + 无条件停新老板 FRONTDESK 行（0 行 = 非前台）+ 物化新老板 OWNER +
 * 撤双方该租户会话 + 失效旧老板手机号 PENDING 邀请 + OWNER_TRANSFER 审计。
 */
@Service
public class RoleService {

    /** 我的商户条目（T9 /api/me/tenants 响应；仅 active 商户角色 OWNER/FRONTDESK × active 租户，§10 平台级会话边界）。 */
    public record MerchantEntry(Long tenantId, String name, RoleType roleType) {
    }

    /** 在职员工条目（T10 员工页；仅老板与前台，不包含会员角色）。 */
    public record StaffEntry(Long roleId, String phone, RoleType roleType) {
    }

    /** 管理端角色条目（T12 roles 页；roleId 供撤前台权入口）。 */
    public record AdminStaffEntry(Long roleId, String phone, RoleType roleType) {
    }

    private final RoleMapper roleMapper;
    private final TenantMapper tenantMapper;
    private final IdentityMapper identityMapper;
    private final IdentityService identityService;
    private final CredentialService credentialService;
    private final SessionService sessionService;
    private final InvitationService invitationService;
    private final AdminAuditService auditService;
    private final PlatformAdminGrantService grantService;

    public RoleService(RoleMapper roleMapper, TenantMapper tenantMapper, IdentityMapper identityMapper,
                       IdentityService identityService, CredentialService credentialService,
                       SessionService sessionService, InvitationService invitationService,
                       AdminAuditService auditService, PlatformAdminGrantService grantService) {
        this.roleMapper = roleMapper;
        this.tenantMapper = tenantMapper;
        this.identityMapper = identityMapper;
        this.identityService = identityService;
        this.credentialService = credentialService;
        this.sessionService = sessionService;
        this.invitationService = invitationService;
        this.auditService = auditService;
        this.grantService = grantService;
    }

    /**
     * 物化一条 active 商户角色行：已有 active 同角色行 → 幂等跳过返回 false；
     * 否则插入新行返回 true。
     */
    public boolean materializeActive(Long identityId, Long tenantId, RoleType roleType) {
        Long existing = roleMapper.selectCount(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, identityId)
                .eq(Role::getTenantId, tenantId)
                .eq(Role::getRoleType, roleType)
                .eq(Role::getStatus, RoleStatus.ACTIVE));
        if (existing != null && existing > 0) {
            return false;
        }
        Role role = new Role();
        role.setIdentityId(identityId);
        role.setTenantId(tenantId);
        role.setRoleType(roleType);
        role.setStatus(RoleStatus.ACTIVE);
        roleMapper.insert(role);
        return true;
    }

    /**
     * 我的商户列表（T9 平台会话）：身份全部 active 商户角色（OWNER/FRONTDESK——MEMBER
     * 不构成商户端入口资格，§2 规则 3「商户小程序端校验商户角色，H5 会员端校验会员关系」；
     * Sol P1 修复）× 租户仍 ACTIVE（停用角色、停用租户均不可见，§10「我的商户不含
     * DISABLED 租户/停用角色」），按租户 id 升序。
     */
    public List<MerchantEntry> activeMerchantRoles(Long identityId) {
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, identityId)
                .in(Role::getRoleType, RoleType.OWNER, RoleType.FRONTDESK)
                .eq(Role::getStatus, RoleStatus.ACTIVE)
                .orderByAsc(Role::getTenantId));
        List<MerchantEntry> entries = new ArrayList<>(roles.size());
        for (Role role : roles) {
            Tenant tenant = tenantMapper.selectById(role.getTenantId());
            if (tenant != null && tenant.getStatus() == TenantStatus.ACTIVE) {
                entries.add(new MerchantEntry(tenant.getId(), tenant.getName(), role.getRoleType()));
            }
        }
        return entries;
    }

    /** 本租户在职员工（active OWNER / FRONTDESK），按角色创建顺序返回。 */
    public List<StaffEntry> activeStaff(Long tenantId) {
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getTenantId, tenantId)
                .in(Role::getRoleType, RoleType.OWNER, RoleType.FRONTDESK)
                .eq(Role::getStatus, RoleStatus.ACTIVE)
                .orderByAsc(Role::getId));
        List<StaffEntry> entries = new ArrayList<>(roles.size());
        for (Role role : roles) {
            var identity = identityMapper.selectById(role.getIdentityId());
            if (identity != null) {
                entries.add(new StaffEntry(role.getId(), identity.getPhone(), role.getRoleType()));
            }
        }
        return entries;
    }

    /**
     * 本租户在职角色（T12 管理端 roles 页）：active OWNER / FRONTDESK 行，按角色行序；
     * roleId 供管理员面撤前台权入口。租户不存在 → TenantOperationException（管理查询
     * 显式 target，不静默空列表，§4a）。
     */
    public List<AdminStaffEntry> activeStaffForAdmin(Long tenantId) {
        if (tenantMapper.selectById(tenantId) == null) {
            throw new TenantOperationException("该租户不存在");
        }
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getTenantId, tenantId)
                .in(Role::getRoleType, RoleType.OWNER, RoleType.FRONTDESK)
                .eq(Role::getStatus, RoleStatus.ACTIVE)
                .orderByAsc(Role::getId));
        List<AdminStaffEntry> entries = new ArrayList<>(roles.size());
        for (Role role : roles) {
            var identity = identityMapper.selectById(role.getIdentityId());
            if (identity != null) {
                entries.add(new AdminStaffEntry(role.getId(), identity.getPhone(), role.getRoleType()));
            }
        }
        return entries;
    }

    /** 已由会话校验为 active 的租户名称，供 TENANT 会话的 /api/me 如实返回。 */
    public String tenantName(Long tenantId) {
        Tenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? null : tenant.getName();
    }

    // ------------------------------------------------ T11 撤权（§8 v19 双操作面）

    /**
     * 老板面撤前台权（计划 T11）：同一事务内停用该前台 active 角色、失效其未消费邀请、
     * 撤其该租户全部会话；无管理审计（双操作面语义）。锁序（T11 修复轮 P1-3）：先入
     * 转让共用 grant 域锁再校验调用方 OWNER∧active——请求过检后若阻塞在前台身份行锁上，
     * 并发转让（同域锁）必排队其后，老板校验因「转让必然晚于本事务提交」而成立；修复前
     * 纯读校验不进域锁（generateFrontdesk 同型，F2 修复起统一进域锁），旧 OWNER 请求
     * 可在转让提交后仍完成撤权。
     * 其后 identity → session 与管理员面/转让同序无环。
     */
    @Transactional
    public void revokeFrontdeskByOwner(Long tenantId, Long roleId, Long callerIdentityId) {
        grantService.lockGrantDomain();
        requireActiveOwner(tenantId, callerIdentityId);
        Role role = requireFrontdeskRole(roleId);
        if (!tenantId.equals(role.getTenantId())) {
            throw new TenantOperationException("跨租户角色拒绝", true);
        }
        revokeFrontdeskCore(tenantId, role);
    }

    /**
     * 管理员面撤前台权（计划 T11）：效果与老板面一致 + ROLE_REVOKE 审计（target
     * tenant/identity、受影响租户清单、参数摘要）。grant 域锁内重验操作人
     * （Guard 放行后 grant 被停用并提交的窗口 → AdminGrantException，openTenant 同型）。
     * 幂等：对已停用角色再撤 = 200 + 审计照落（version 不再递增）。
     */
    @Transactional
    public void revokeFrontdeskByAdmin(Long tenantId, Long roleId, Long operatorIdentityId) {
        grantService.lockGrantDomain();
        grantService.requireActiveOperator(operatorIdentityId);
        Role role = requireFrontdeskRole(roleId);
        if (!tenantId.equals(role.getTenantId())) {
            throw new TenantOperationException("角色不存在或非本租户前台角色");
        }
        Identity target = revokeFrontdeskCore(tenantId, role);
        auditService.recordTenantTarget(AuditScope.TENANT,
                AdminAuditOpCode.ROLE_REVOKE,
                operatorIdentityId, tenantId, target == null ? null : target.getId(),
                "roleId=" + roleId + ",phone="
                        + (target == null ? "unknown" : target.getPhone()));
    }

    /**
     * 撤权核心（两操作面共用）：目标身份行锁 → 失效未消费邀请 → 三元组 CAS 停 active
     * 行 → 撤该身份该租户会话。CAS 按 (identity, tenant, FRONTDESK, ACTIVE) 而非行 id
     * ——identity 级撤权语义：调用方持有的旧 roleId 亦停掉该身份当前 active 行（防
     * 「旧行已停、新行存活」复活洞）。身份行锁与绑定/消费（consumePendingFor 前持
     * 同一锁）串行：先提交者生效，全交错无角色复活中间态。
     */
    private Identity revokeFrontdeskCore(Long tenantId, Role role) {
        identityMapper.lockStatusById(role.getIdentityId());
        Identity target = identityMapper.selectById(role.getIdentityId());
        if (target != null) {
            invitationService.invalidatePendingFrontdeskFor(tenantId, target.getPhone());
        }
        roleMapper.update(null, Wrappers.<Role>lambdaUpdate()
                .eq(Role::getIdentityId, role.getIdentityId())
                .eq(Role::getTenantId, tenantId)
                .eq(Role::getRoleType, RoleType.FRONTDESK)
                .eq(Role::getStatus, RoleStatus.ACTIVE)
                .set(Role::getStatus, RoleStatus.DISABLED)
                .setSql("version = version + 1")
                .set(Role::getDisabledAt, OffsetDateTime.now()));
        sessionService.revokeForIdentityTenant(role.getIdentityId(), tenantId);
        return target;
    }

    /** 老板面调用方校验：本租户 active OWNER 行（纯读，generateFrontdesk 同款）。 */
    private void requireActiveOwner(Long tenantId, Long callerIdentityId) {
        Role ownerRole = roleMapper.selectOne(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, callerIdentityId)
                .eq(Role::getTenantId, tenantId)
                .eq(Role::getRoleType, RoleType.OWNER)
                .eq(Role::getStatus, RoleStatus.ACTIVE));
        if (ownerRole == null) {
            throw new TenantOperationException("仅本租户老板可撤权", true);
        }
    }

    /** 撤权目标定位：roleId 存在且为前台角色（不校验行状态——旧/停用行同样可作撤权入口）。 */
    private Role requireFrontdeskRole(Long roleId) {
        if (roleId == null) {
            throw new TenantOperationException("roleId 必填");
        }
        Role role = roleMapper.selectById(roleId);
        if (role == null || role.getRoleType() != RoleType.FRONTDESK) {
            throw new TenantOperationException("角色不存在或非前台角色");
        }
        return role;
    }

    // ------------------------------------------------ T11 转让（§8 v19）

    /**
     * 转让老板（计划 T11，管理员操作）：grant 域锁（串行化并发转让，全部读取发生在
     * 先到者提交后——结构性无双 OWNER）→ 前置校验（§10 明确提示 + 零副作用）→
     * 锁 {旧, 新} 身份行（id 升序，与绑定单锁无环）→ 停旧老板 OWNER 行、无条件停
     * 新老板 FRONTDESK 行（0 行 = 非前台，免前置读 TOCTOU）、物化新老板 OWNER
     * （D17 直接物化，不经邀请）→ 撤双方该租户会话、失效旧老板手机号 PENDING 邀请
     * → OWNER_TRANSFER 审计。
     */
    @Transactional
    public void transferOwner(Long tenantId, String newOwnerPhone, Long operatorIdentityId) {
        grantService.lockGrantDomain();
        grantService.requireActiveOperator(operatorIdentityId);
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null || tenant.getStatus() != TenantStatus.ACTIVE) {
            throw new TenantOperationException("该租户不存在或已停用");
        }
        Identity newOwner = identityService.locateActiveByPhone(newOwnerPhone)
                .orElseThrow(() -> new TenantOperationException("新老板身份不存在"));
        Role currentOwner = activeOwnerRole(tenantId);
        if (currentOwner == null) {
            throw new TenantOperationException("该租户无在位老板");
        }
        Long oldOwnerId = currentOwner.getIdentityId();
        if (oldOwnerId.equals(newOwner.getId())) {
            throw new TenantOperationException("新老板即当前老板，无需转让");
        }
        if (credentialService.findActiveByIdentityAndApp(newOwner.getId(),
                WechatApplication.MINIAPP).isEmpty()) {
            throw new TenantOperationException("新老板未登录过小程序，无法转让");
        }
        // {旧, 新} 身份行锁（id 升序）：与绑定/撤权的单身份锁无环；advisory 已排除转让互斥
        identityMapper.lockStatusById(Math.min(oldOwnerId, newOwner.getId()));
        identityMapper.lockStatusById(Math.max(oldOwnerId, newOwner.getId()));
        // 停旧老板 OWNER 行（域锁内读到的在位行即当前行——OWNER 行仅本方法与开租户写）
        roleMapper.update(null, Wrappers.<Role>lambdaUpdate()
                .eq(Role::getIdentityId, oldOwnerId)
                .eq(Role::getTenantId, tenantId)
                .eq(Role::getRoleType, RoleType.OWNER)
                .eq(Role::getStatus, RoleStatus.ACTIVE)
                .set(Role::getStatus, RoleStatus.DISABLED)
                .setSql("version = version + 1")
                .set(Role::getDisabledAt, OffsetDateTime.now()));
        // 无条件停新老板前台行（升老板即卸前台；0 行 = 非前台）
        roleMapper.update(null, Wrappers.<Role>lambdaUpdate()
                .eq(Role::getIdentityId, newOwner.getId())
                .eq(Role::getTenantId, tenantId)
                .eq(Role::getRoleType, RoleType.FRONTDESK)
                .eq(Role::getStatus, RoleStatus.ACTIVE)
                .set(Role::getStatus, RoleStatus.DISABLED)
                .setSql("version = version + 1")
                .set(Role::getDisabledAt, OffsetDateTime.now()));
        materializeActive(newOwner.getId(), tenantId, RoleType.OWNER);
        sessionService.revokeForIdentityTenant(oldOwnerId, tenantId);
        sessionService.revokeForIdentityTenant(newOwner.getId(), tenantId);
        Identity oldOwner = identityMapper.selectById(oldOwnerId);
        if (oldOwner != null) {
            invitationService.invalidatePendingFrontdeskFor(tenantId, oldOwner.getPhone());
        }
        auditService.recordTenantTarget(AuditScope.TENANT,
                AdminAuditOpCode.OWNER_TRANSFER,
                operatorIdentityId, tenantId, newOwner.getId(),
                "newOwnerPhone=" + newOwnerPhone + ",oldOwnerIdentityId=" + oldOwnerId
                        + ",newOwnerIdentityId=" + newOwner.getId());
    }

    /** 本租户在位老板行（active OWNER；uk 不约束跨身份，域锁内至多一条，LIMIT 1 防御）。 */
    private Role activeOwnerRole(Long tenantId) {
        return roleMapper.selectOne(Wrappers.<Role>lambdaQuery()
                .eq(Role::getTenantId, tenantId)
                .eq(Role::getRoleType, RoleType.OWNER)
                .eq(Role::getStatus, RoleStatus.ACTIVE)
                .last("LIMIT 1"));
    }
}
