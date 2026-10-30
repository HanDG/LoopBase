package com.loopbase.channel.admin;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.AdminGrantException;
import com.loopbase.kernel.identity.service.RoleService;
import com.loopbase.kernel.identity.service.TenantOperationException;
import com.loopbase.kernel.identity.service.TenantService;
import com.loopbase.kernel.identity.service.TenantService.TenantView;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户管理端点（计划 T8 / §4.1 开通 v1 唯一路径；T11 治理四操作）：开租户、租户列表、
 * 撤前台权（管理员面）、转让老板、停用/启用租户。`/api/admin/**` 的形态与授权门由
 * AdminGuard 承载（仅 PLATFORM_ADMIN 会话且 active grant 动态成立）；写操作另在
 * 服务层 grant 域锁内重验操作人（Guard 放行后 grant 被停用并提交的窗口 → 409）。
 */
@RestController
public class AdminTenantController {

    /** 开租户请求体（四写一事务的服务入参）。 */
    record OpenTenantRequest(String name, String businessType, String ownerPhone) {
    }

    /** 转让老板请求体。 */
    record TransferOwnerRequest(String newOwnerPhone) {
    }

    record RenameTenantRequest(String name) { }

    @PostMapping("/api/admin/tenants/{tenantId}/profile")
    public ResponseEntity<?> rename(@PathVariable long tenantId,@RequestBody RenameTenantRequest body,HttpServletRequest http) {
        try {
            tenantService.rename(tenantId,body.name(),(Long)http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID));
            return ResponseEntity.ok(Map.of("ok",true));
        } catch (TenantOperationException e) { return badRequest(e.getMessage()); }
        catch (AdminGrantException e) { return conflict(e.getMessage()); }
    }

    private final TenantService tenantService;
    private final RoleService roleService;

    public AdminTenantController(TenantService tenantService, RoleService roleService) {
        this.tenantService = tenantService;
        this.roleService = roleService;
    }

    /** 开租户：建 ACTIVE tenant + OWNER active 直接物化 + 审计（§4.1；「开租户」不执行启用语义）。 */
    @PostMapping("/api/admin/tenants")
    public ResponseEntity<?> openTenant(@RequestBody OpenTenantRequest request, HttpServletRequest http) {
        if (request.name() == null || request.name().isBlank()
                || request.businessType() == null || request.businessType().isBlank()
                || request.ownerPhone() == null || request.ownerPhone().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(new ApiError("bad_request", "name、businessType、ownerPhone 均必填"));
        }
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            Long tenantId = tenantService.openTenant(request.name(), request.businessType(),
                    request.ownerPhone(), operatorIdentityId);
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("tenantId", tenantId));
        } catch (TenantOperationException e) {
            return badRequest(e.getMessage());
        } catch (AdminGrantException e) {
            // 服务层锁内重验失败（Guard 放行后 grant 被停用并提交的窗口）→ 409，与授权端点同规
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiError("conflict", e.getMessage()));
        }
    }

    /** 租户列表（名称/业态/状态/版本；管理页展示，只读）。 */
    @GetMapping("/api/admin/tenants")
    public ResponseEntity<List<TenantView>> listTenants() {
        return ResponseEntity.ok(tenantService.list());
    }

    /**
     * 本租户在职角色列表（计划 T12 / §4a 管理查询显式 target）：active OWNER/FRONTDESK
     * 行（roleId 供撤前台权入口）；租户不存在 → 400。
     */
    @GetMapping("/api/admin/tenants/{tenantId}/roles")
    public ResponseEntity<?> listRoles(@PathVariable long tenantId) {
        try {
            return ResponseEntity.ok(roleService.activeStaffForAdmin(tenantId));
        } catch (TenantOperationException e) {
            return badRequest(e.getMessage());
        }
    }

    /**
     * 撤前台权·管理员面（计划 T11 / §8 v19）：与老板面（/api/tenant/staff/revoke）
     * 效果一致 + ROLE_REVOKE 审计。幂等（已停用再撤 = 200 + 审计照落）。
     */
    @PostMapping("/api/admin/tenants/{tenantId}/roles/{roleId}/revoke")
    public ResponseEntity<?> revokeRole(@PathVariable long tenantId, @PathVariable long roleId,
                                        HttpServletRequest http) {
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            roleService.revokeFrontdeskByAdmin(tenantId, roleId, operatorIdentityId);
        } catch (TenantOperationException e) {
            return badRequest(e.getMessage());
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        }
        return ResponseEntity.ok(Map.of("ok", true));
    }

    /**
     * 转让老板（计划 T11 / §8 v19）：仅能转给满足身份前提的用户（身份在 + 登录过
     * 小程序 + 非当前老板）；旧老板角色/邀请/会话立即失效，新老板 OWNER 直接物化。
     */
    @PostMapping("/api/admin/tenants/{tenantId}/transfer-owner")
    public ResponseEntity<?> transferOwner(@PathVariable long tenantId,
                                           @RequestBody TransferOwnerRequest body,
                                           HttpServletRequest http) {
        if (body == null || body.newOwnerPhone() == null || body.newOwnerPhone().isBlank()) {
            return badRequest("newOwnerPhone 必填");
        }
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            roleService.transferOwner(tenantId, body.newOwnerPhone(), operatorIdentityId);
        } catch (TenantOperationException e) {
            return badRequest(e.getMessage());
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        }
        return ResponseEntity.ok(Map.of("ok", true));
    }

    /** 停用租户（计划 T11 / §8 v4）：version+1 + 该租户全部会话立即撤销 + 审计；幂等。 */
    @PostMapping("/api/admin/tenants/{tenantId}/disable")
    public ResponseEntity<?> disableTenant(@PathVariable long tenantId, HttpServletRequest http) {
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            tenantService.disableTenant(tenantId, operatorIdentityId);
        } catch (TenantOperationException e) {
            return badRequest(e.getMessage());
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        }
        return ResponseEntity.ok(Map.of("ok", true));
    }

    /** 启用租户（计划 T11 / §8 v4）：仅翻状态——不递增版本、不复活已撤销会话；幂等。 */
    @PostMapping("/api/admin/tenants/{tenantId}/enable")
    public ResponseEntity<?> enableTenant(@PathVariable long tenantId, HttpServletRequest http) {
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            tenantService.enableTenant(tenantId, operatorIdentityId);
        } catch (TenantOperationException e) {
            return badRequest(e.getMessage());
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        }
        return ResponseEntity.ok(Map.of("ok", true));
    }

    private static ResponseEntity<ApiError> badRequest(String message) {
        return ResponseEntity.badRequest()
                .body(new ApiError("bad_request", message));
    }

    private static ResponseEntity<ApiError> conflict(String message) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("conflict", message));
    }
}
