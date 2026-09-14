package com.loopbase.channel.tenant;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.InvitationOperationException;
import com.loopbase.kernel.identity.service.InvitationService;
import com.loopbase.kernel.identity.service.RoleService;
import com.loopbase.kernel.identity.service.TenantOperationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户角色端点（计划 T9，§4 邀请生命周期·生成；T11 撤权）：老板员工管理——邀请与
 * 撤销前台（FRONTDESK）。会话上下文由 {@link AuthTokenFilter} 注入——owner 判定取自
 * TENANT 会话携带的角色（非请求体声称）：仅 kind = TENANT ∧ roleType = OWNER 放行，
 * 前台会话 403。目标租户只取会话冻结的 tenantId；请求体可携带 tenantId，但与租户
 * 上下文不一致即拒，roleId 指向他租户角色行亦拒（§10 多租户隔离：拿 A 租户会话
 * 访问 B 租户资源 → 拒绝）。
 */
@RestController
public class TenantRoleController {

    /** 请求体：phone 必填；tenantId 可选——提供时必须与会话租户一致（跨租户参数拒绝）。 */
    record InviteStaffRequest(Long tenantId, String phone) {
    }

    /** 撤权请求体：roleId 必填；tenantId 可选——提供时必须与会话租户一致（跨租户参数拒绝）。 */
    record RevokeStaffRequest(Long tenantId, Long roleId) {
    }

    private final InvitationService invitationService;
    private final RoleService roleService;

    public TenantRoleController(InvitationService invitationService, RoleService roleService) {
        this.invitationService = invitationService;
        this.roleService = roleService;
    }

    /** 员工与待加入邀请（仅本租户老板；租户归属只取冻结会话）。 */
    @GetMapping("/api/tenant/staff")
    public ResponseEntity<?> staff(HttpServletRequest request) {
        if (!SessionKind.TENANT.name().equals(request.getAttribute(AuthTokenFilter.ATTR_KIND))) {
            return forbidden("仅租户会话可调用");
        }
        if (!RoleType.OWNER.name().equals(request.getAttribute(AuthTokenFilter.ATTR_ROLE_TYPE))) {
            return forbidden("仅本租户老板可管理员工");
        }
        Long tenantId = (Long) request.getAttribute(AuthTokenFilter.ATTR_TENANT_ID);
        return ResponseEntity.ok(Map.of(
                "staff", roleService.activeStaff(tenantId),
                "pendingInvitations", invitationService.pendingFrontdesk(tenantId)));
    }

    /** 邀请前台（仅本租户老板；重复 (租户, 手机号) PENDING 由唯一索引拒绝 → 400）。 */
    @PostMapping("/api/tenant/staff/invite")
    public ResponseEntity<?> inviteStaff(HttpServletRequest request,
                                         @RequestBody InviteStaffRequest body) {
        String kind = (String) request.getAttribute(AuthTokenFilter.ATTR_KIND);
        if (!SessionKind.TENANT.name().equals(kind)) {
            return forbidden("仅租户会话可调用");
        }
        String roleType = (String) request.getAttribute(AuthTokenFilter.ATTR_ROLE_TYPE);
        if (!RoleType.OWNER.name().equals(roleType)) {
            return forbidden("仅本租户老板可邀请员工");
        }
        Long tenantId = (Long) request.getAttribute(AuthTokenFilter.ATTR_TENANT_ID);
        if (body == null || body.phone() == null || body.phone().isBlank()) {
            return badRequest("phone 必填");
        }
        if (body.tenantId() != null && !body.tenantId().equals(tenantId)) {
            return forbidden("跨租户参数拒绝");
        }
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            // 服务层重验 OWNER∧active（会话携带角色之外的第二道权威，§4 生成仅本租户老板）
            invitationService.generateFrontdesk(tenantId, body.phone(), identityId);
        } catch (InvitationOperationException e) {
            return badRequest(e.getMessage());
        }
        return ResponseEntity.ok(Map.of("ok", true));
    }

    /**
     * 撤前台权（计划 T11 / §8 v19 老板操作面）：同一事务内停用该前台 active 角色、
     * 失效其未消费邀请、撤其该租户全部会话；无管理审计（双操作面语义——管理员面走
     * /api/admin/tenants/{id}/roles/{roleId}/revoke 并落 ROLE_REVOKE 审计）。
     */
    @PostMapping("/api/tenant/staff/revoke")
    public ResponseEntity<?> revokeStaff(HttpServletRequest request,
                                         @RequestBody RevokeStaffRequest body) {
        String kind = (String) request.getAttribute(AuthTokenFilter.ATTR_KIND);
        if (!SessionKind.TENANT.name().equals(kind)) {
            return forbidden("仅租户会话可调用");
        }
        String roleType = (String) request.getAttribute(AuthTokenFilter.ATTR_ROLE_TYPE);
        if (!RoleType.OWNER.name().equals(roleType)) {
            return forbidden("仅本租户老板可撤权");
        }
        Long tenantId = (Long) request.getAttribute(AuthTokenFilter.ATTR_TENANT_ID);
        if (body == null || body.roleId() == null) {
            return badRequest("roleId 必填");
        }
        if (body.tenantId() != null && !body.tenantId().equals(tenantId)) {
            return forbidden("跨租户参数拒绝");
        }
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            // 服务层重验 OWNER∧active + 目标行归属（roleId 指向他租户角色 → 403）
            roleService.revokeFrontdeskByOwner(tenantId, body.roleId(), identityId);
        } catch (TenantOperationException e) {
            return e.isForbidden() ? forbidden(e.getMessage()) : badRequest(e.getMessage());
        }
        return ResponseEntity.ok(Map.of("ok", true));
    }

    private static ResponseEntity<ApiError> forbidden(String message) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiError("forbidden", message));
    }

    private static ResponseEntity<ApiError> badRequest(String message) {
        return ResponseEntity.badRequest()
                .body(new ApiError("bad_request", message));
    }
}
