package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.Tenant;
import com.loopbase.kernel.identity.domain.TenantStatus;
import com.loopbase.kernel.identity.mapper.TenantMapper;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 租户服务（计划 T8 / §4.1 开通 v1 唯一路径）：
 * 开租户 = 定位或创建老板身份（无凭证 = 可认领状态，§3a）+ 建 ACTIVE tenant（version 0）+
 * OWNER active 角色行直接物化（D17——老板角色唯一来源 = 管理员显式授予，永不经邀请）+
 * 审计（TENANT_CREATE，target_tenant_id），四写一事务。
 *
 * <p>「开租户」不执行启用语义（§10）：新租户直接 ACTIVE 建立，不触发任何
 * 旧会话/旧角色复活路径；businessType 现阶段仅作标注（业态包属后续步骤）。
 * 租户名不设唯一（小微场景重名合法）。
 * 授权 TOCTOU 闭合（复审 P1）：事务内先 grant 域锁、锁内重验操作人 active grant
 * （过滤与执行之间 grant 停用提交窗口，见 openTenant）。
 */
@Service
public class TenantService {

    /** 租户列表视图（GET /api/admin/tenants：名称/业态/状态/版本）。 */
    public record TenantView(Long id, String name, String businessType, TenantStatus status,
                             Long version) {
    }

    private final TenantMapper tenantMapper;
    private final IdentityService identityService;
    private final RoleService roleService;
    private final AdminAuditService auditService;
    private final PlatformAdminGrantService grantService;
    private final SessionService sessionService;

    public TenantService(TenantMapper tenantMapper, IdentityService identityService,
                         RoleService roleService, AdminAuditService auditService,
                         PlatformAdminGrantService grantService, SessionService sessionService) {
        this.tenantMapper = tenantMapper;
        this.identityService = identityService;
        this.roleService = roleService;
        this.auditService = auditService;
        this.grantService = grantService;
        this.sessionService = sessionService;
    }

    /**
     * 开租户（四写一事务）：返回新租户 id。
     *
     * <p>授权闭合（Sol 复审 P1 修复）：AdminGuard 过滤与事务执行之间 grant 可能被停用并
     * 提交（TOCTOU 窗口），故事务首行进 grant 域锁、锁内重验操作人仍持 active grant
     * （与 PlatformAdminGrantService.grant/revoke 同一闭合形态）；失败抛
     * AdminGrantException，四写零副作用。
     */
    @Transactional
    public Long openTenant(String name, String businessType, String ownerPhone,
                           Long operatorIdentityId) {
        if(name==null || name.isBlank() || name.trim().length()>100 || businessType==null
                || businessType.isBlank() || businessType.trim().length()>32)
            throw new TenantOperationException("诊所名称需为 1–100 个字符，业态需为 1–32 个字符");
        name=name.trim();businessType=businessType.trim();
        grantService.lockGrantDomain();
        grantService.requireActiveOperator(operatorIdentityId);
        Identity owner = identityService.locateOrCreateByPhone(ownerPhone);
        Tenant tenant = new Tenant();
        tenant.setName(name);
        tenant.setBusinessType(businessType);
        tenant.setStatus(TenantStatus.ACTIVE);
        tenant.setVersion(0L);
        tenantMapper.insert(tenant);
        roleService.materializeActive(owner.getId(), tenant.getId(), RoleType.OWNER);
        auditService.recordTenantTarget(AuditScope.TENANT,
                AdminAuditOpCode.TENANT_CREATE,
                operatorIdentityId, tenant.getId(), owner.getId(),
                "name=" + name + ",businessType=" + businessType + ",ownerPhone=" + ownerPhone);
        return tenant.getId();
    }

    /** 全部租户列表（id 升序）。 */
    public List<TenantView> list() {
        return tenantMapper.selectList(null).stream()
                .sorted(Comparator.comparing(Tenant::getId))
                .map(t -> new TenantView(t.getId(), t.getName(), t.getBusinessType(),
                        t.getStatus(), t.getVersion()))
                .toList();
    }

    @Transactional
    public void rename(long tenantId,String name,long operatorIdentityId) {
        if (name==null || name.isBlank() || name.trim().length()>100)
            throw new TenantOperationException("诊所名称需为 1–100 个字符");
        grantService.lockGrantDomain();
        grantService.requireActiveOperator(operatorIdentityId);
        Tenant tenant=tenantMapper.selectById(tenantId);
        if (tenant==null) throw new TenantOperationException("该租户不存在");
        auditService.recordTenantTarget(AuditScope.TENANT,AdminAuditOpCode.TENANT_PROFILE_CHANGED,
                operatorIdentityId,tenantId,null,"诊所名称："+tenant.getName()+" → "+name.trim());
        tenantMapper.update(null,Wrappers.<Tenant>lambdaUpdate().eq(Tenant::getId,tenantId).set(Tenant::getName,name.trim()));
    }

    // ------------------------------------------------ T11 停用 / 启用（§8 v4 闭合）

    /**
     * 停用租户（计划 T11）：CAS ACTIVE→DISABLED + version+1 + disabled_at（同一
     * UPDATE 原子）→ 撤销该租户全部会话（撤销标记使启用不复活）→ TENANT_DISABLE 审计。
     * 幂等：已停用再停 = 200 + 审计照落，version 不再递增。grant 域锁内重验操作人
     * （TOCTOU 闭合，openTenant 同型）。停用与并发 selectTenant 签发交错时，停用提交后
     * 才提交的新 TENANT 会话由 tenant version 递增的版本等值校验兜底 401（validateRow
     * 双保险，无需显式租户行锁）。
     *
     * <p>审计前移事务首（对称扫描 F1 修复）：admin_audit 的 operator/target FK 使审计
     * INSERT 对 identity/tenant 行取 FOR KEY SHARE——排在前维持 identity → session
     * 全局锁序；排在尾（租户行 UPDATE + 会话扫除之后）则 operator == 并发轮换身份时
     * （backToPlatform 持 identity FOR UPDATE 等该租户会话行 CAS）反向成环，PG 死锁
     * 检测杀其一（500）。审计参数不依赖更新结果，重排零语义变化；租户存在性已验，
     * target FK 满足。enableTenant 不扫会话、行锁面（advisory + 租户行 NO KEY UPDATE）
     * 无并发轮换等待点（FOR KEY SHARE 与 NO KEY UPDATE 兼容），尾部审计无环——不动。
     */
    @Transactional
    public void disableTenant(Long tenantId, Long operatorIdentityId) {
        grantService.lockGrantDomain();
        grantService.requireActiveOperator(operatorIdentityId);
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new TenantOperationException("该租户不存在");
        }
        auditService.recordTenantTarget(AuditScope.TENANT,
                AdminAuditOpCode.TENANT_DISABLE,
                operatorIdentityId, tenantId, null, "tenantId=" + tenantId);
        tenantMapper.update(null, Wrappers.<Tenant>lambdaUpdate()
                .eq(Tenant::getId, tenantId)
                .eq(Tenant::getStatus, TenantStatus.ACTIVE)
                .set(Tenant::getStatus, TenantStatus.DISABLED)
                .setSql("version = version + 1")
                .set(Tenant::getDisabledAt, OffsetDateTime.now()));
        sessionService.revokeAllForTenant(tenantId);
    }

    /**
     * 启用租户（计划 T11）：CAS DISABLED→ACTIVE，仅翻状态——version 不递增、不动
     * disabled_at（保留最后一次停用时间）、不触碰会话：旧会话靠停用时落下的 revoked
     * 标记不复活（§8 v4），重新进入 = 重新登录/换发新会话。幂等：已启用再启 = 200 +
     * 审计照落。grant 域锁内重验操作人（同停用）。
     */
    @Transactional
    public void enableTenant(Long tenantId, Long operatorIdentityId) {
        grantService.lockGrantDomain();
        grantService.requireActiveOperator(operatorIdentityId);
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new TenantOperationException("该租户不存在");
        }
        // Acquire the audit operator FK before the tenant write lock (member paths lock identity first).
        auditService.recordTenantTarget(AuditScope.TENANT,
                AdminAuditOpCode.TENANT_ENABLE,
                operatorIdentityId, tenantId, null, "tenantId=" + tenantId);
        tenantMapper.update(null, Wrappers.<Tenant>lambdaUpdate()
                .eq(Tenant::getId, tenantId)
                .eq(Tenant::getStatus, TenantStatus.DISABLED)
                .set(Tenant::getStatus, TenantStatus.ACTIVE));
    }
}
