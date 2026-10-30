package com.loopbase.channel.admin;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.AdminAuditService;
import com.loopbase.kernel.identity.service.TenantOperationException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员审计查询端点（计划 T13 / §4a）：显式 target 二选一——tenantId（租户域）或
 * scope=PLATFORM（平台域）；缺 target / 双 target / 非法 scope / 非数字参数 / 负页码
 * 一律 400，不得静默全量返回。`/api/admin/**` 的形态与授权门由 AdminGuard 承载
 * （仅 PLATFORM_ADMIN 会话且 active grant 动态成立；只读路径，无 grant 域锁重验——
 * 与 GET /api/admin/tenants 同规）。查询自身在服务层同事务先落 AUDIT_QUERY 留痕。
 */
@RestController
public class AdminAuditController {

    private final AdminAuditService auditService;

    public AdminAuditController(AdminAuditService auditService) {
        this.auditService = auditService;
    }

    /** 审计查询：`GET /api/admin/audit?tenantId=&page=`（TENANT 域）/ `?scope=PLATFORM&page=`（平台域）。 */
    @GetMapping("/api/admin/audit")
    public ResponseEntity<?> query(@RequestParam(required = false) Long tenantId,
                                   @RequestParam(required = false) String scope,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(required = false) String operation,
                                   @RequestParam(required = false) java.time.LocalDate from,
                                   @RequestParam(required = false) java.time.LocalDate through,
                                   HttpServletRequest http) {
        if (page < 0) {
            return badRequest("page 不能为负数");
        }
        boolean tenantScope = tenantId != null;
        boolean platformScope = scope != null;
        if (tenantScope && platformScope) {
            return badRequest("tenantId 与 scope=PLATFORM 不能同时提供");
        }
        if (platformScope && !"PLATFORM".equals(scope)) {
            return badRequest("scope 仅支持 PLATFORM");
        }
        if (!tenantScope && !platformScope) {
            return badRequest("必须显式指定查询目标：tenantId 或 scope=PLATFORM");
        }
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            return ResponseEntity.ok(auditService.filtered(operatorIdentityId,tenantId,operation,from,through,page));
        } catch (TenantOperationException e) {
            return badRequest(e.getMessage());
        }
    }

    private static ResponseEntity<ApiError> badRequest(String message) {
        return ResponseEntity.badRequest().body(new ApiError("bad_request", message));
    }
}
