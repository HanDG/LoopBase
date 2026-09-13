package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.Role;
import com.loopbase.kernel.identity.domain.RoleStatus;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.Tenant;
import com.loopbase.kernel.identity.domain.TenantStatus;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.RoleMapper;
import com.loopbase.kernel.identity.mapper.TenantMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 商户角色物化接口（计划 T8 落位；T9 消费收口与 activeMerchantRoles 同文件扩展）。
 *
 * <p>物化语义（§4 消费物化同口径）：仅当该身份在该租户无 active 同角色行时插入新 active
 * 行——幂等跳过既有 active；永不重新激活已停用（DISABLED）角色行（重新授权 = 新行，
 * 不是旧行复活）。同一 (身份, 租户, 角色类型) 的 active 唯一性由 uk_role_identity_tenant_role_active
 * 部分唯一索引承载。
 */
@Service
public class RoleService {

    /** 我的商户条目（T9 /api/me/tenants 响应；仅 active 角色 × active 租户，§10 平台级会话边界）。 */
    public record MerchantEntry(Long tenantId, String name, RoleType roleType) {
    }

    /** 在职员工条目（T10 员工页；仅老板与前台，不包含会员角色）。 */
    public record StaffEntry(String phone, RoleType roleType) {
    }

    private final RoleMapper roleMapper;
    private final TenantMapper tenantMapper;
    private final IdentityMapper identityMapper;

    public RoleService(RoleMapper roleMapper, TenantMapper tenantMapper, IdentityMapper identityMapper) {
        this.roleMapper = roleMapper;
        this.tenantMapper = tenantMapper;
        this.identityMapper = identityMapper;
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
     * 我的商户列表（T9 平台会话）：身份全部 active 商户角色 × 租户仍 ACTIVE（停用角色、
     * 停用租户均不可见，§10「我的商户不含 DISABLED 租户/停用角色」），按租户 id 升序。
     */
    public List<MerchantEntry> activeMerchantRoles(Long identityId) {
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, identityId)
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
                entries.add(new StaffEntry(identity.getPhone(), role.getRoleType()));
            }
        }
        return entries;
    }

    /** 已由会话校验为 active 的租户名称，供 TENANT 会话的 /api/me 如实返回。 */
    public String tenantName(Long tenantId) {
        Tenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? null : tenant.getName();
    }
}
