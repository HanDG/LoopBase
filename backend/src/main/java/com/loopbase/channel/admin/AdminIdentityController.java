package com.loopbase.channel.admin;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.AdminGrantException;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员授权端点（计划 T4）：bootstrap（D19 免会话白名单，一次性）、
 * grants（授予）、grants/{id}/revoke（停用）。/api/admin/** 的形态与授权门
 * 由 AdminGuard 承载；服务拒绝（AdminGrantException）统一翻译 409。
 */
@RestController
public class AdminIdentityController {

    /** 授予请求体。 */
    record GrantPhoneRequest(String phone) {
    }

    private final PlatformAdminGrantService grantService;

    public AdminIdentityController(PlatformAdminGrantService grantService) {
        this.grantService = grantService;
    }

    /** 空库 bootstrap 首位管理员（免会话；表非空永久拒绝）。 */
    @PostMapping("/api/admin/bootstrap")
    public ResponseEntity<?> bootstrap() {
        try {
            return ResponseEntity.ok(grantService.bootstrap());
        } catch (AdminGrantException e) {
            return conflict(e);
        }
    }

    /** 授予他人管理员 grant（操作人 = 当前管理员身份）。空 / 畸形请求体在进方法前被
     * GlobalExceptionHandler 翻译 400——这里只做语义校验（phone 非空）。 */
    @PostMapping("/api/admin/grants")
    public ResponseEntity<?> grant(@RequestBody GrantPhoneRequest request, HttpServletRequest http) {
        if (request.phone() == null || request.phone().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(new ApiError("bad_request", "phone 必填"));
        }
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            return ResponseEntity.ok(grantService.grant(request.phone(), operatorIdentityId));
        } catch (AdminGrantException e) {
            return conflict(e);
        }
    }

    /** 停用 grant（至少一名在位 + 同事务撤会话）。 */
    @PostMapping("/api/admin/grants/{id}/revoke")
    public ResponseEntity<?> revoke(@PathVariable Long id, HttpServletRequest http) {
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            grantService.revoke(id, operatorIdentityId);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (AdminGrantException e) {
            return conflict(e);
        }
    }

    private static ResponseEntity<ApiError> conflict(AdminGrantException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("conflict", e.getMessage()));
    }
}
