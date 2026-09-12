package com.loopbase.channel.admin;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.AdminGrantException;
import com.loopbase.kernel.identity.service.TenantService;
import com.loopbase.kernel.identity.service.TenantService.TenantView;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户管理端点（计划 T8 / §4.1 开通 v1 唯一路径）：开租户、租户列表。
 * `/api/admin/**` 的形态与授权门由 AdminGuard 承载（仅 PLATFORM_ADMIN 会话且
 * active grant 动态成立）。
 */
@RestController
public class AdminTenantController {

    /** 开租户请求体（四写一事务的服务入参）。 */
    record OpenTenantRequest(String name, String businessType, String ownerPhone) {
    }

    private final TenantService tenantService;

    public AdminTenantController(TenantService tenantService) {
        this.tenantService = tenantService;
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
}