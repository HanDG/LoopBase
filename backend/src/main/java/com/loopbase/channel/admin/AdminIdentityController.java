package com.loopbase.channel.admin;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.AdminGrantException;
import com.loopbase.kernel.identity.service.CredentialUnbindException;
import com.loopbase.kernel.identity.service.CredentialUnbindService;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.TenantOperationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员授权端点（计划 T4）：bootstrap（D19 免会话白名单，一次性）、
 * grants（授予）、grants/{id}/revoke（停用）；T14 凭证解绑裁决：identities（按手机号
 * 查询身份及其凭证）、credentials/{id}/unbind（解绑裁决）。/api/admin/** 的形态与授权门
 * 由 AdminGuard 承载；服务拒绝统一翻译：AdminGrantException / CredentialUnbindException
 * → 409，TenantOperationException → 400。
 */
@RestController
public class AdminIdentityController {

    /** 授予请求体。 */
    record GrantPhoneRequest(String phone) {
    }

    /** 解绑裁决请求体（证据契约校验在服务层信任边界）。 */
    record UnbindRequest(String evidenceType, String description) {
    }

    private final PlatformAdminGrantService grantService;
    private final CredentialUnbindService unbindService;

    public AdminIdentityController(PlatformAdminGrantService grantService,
                                   CredentialUnbindService unbindService) {
        this.grantService = grantService;
        this.unbindService = unbindService;
    }

    /** 空库 bootstrap 首位管理员（免会话；表非空永久拒绝）。 */
    @PostMapping("/api/admin/bootstrap")
    public ResponseEntity<?> bootstrap() {
        try {
            return ResponseEntity.ok(grantService.bootstrap());
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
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
            return conflict(e.getMessage());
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
            return conflict(e.getMessage());
        }
    }

    /**
     * 按手机号查询身份及其凭证（T14 解绑裁决的显式 target 定位；只读，不落审计）。
     * 手机号缺失 / 无该手机号平台身份 → 400。
     */
    @GetMapping("/api/admin/identities")
    public ResponseEntity<?> viewByIdentity(@RequestParam(value = "phone", required = false) String phone) {
        try {
            return ResponseEntity.ok(unbindService.viewByPhone(phone));
        } catch (TenantOperationException e) {
            return badRequest(e);
        }
    }

    /**
     * 解绑裁决（T14）：凭证置 UNBOUND + 撤该身份 MINIAPP 会话 + 平台审计（证据类型与描述）。
     * 证据契约 → 400；凭证不存在 / 非 ACTIVE / 操作人授权失效 → 409。
     */
    @PostMapping("/api/admin/credentials/{id}/unbind")
    public ResponseEntity<?> unbind(@PathVariable Long id, @RequestBody UnbindRequest request,
                                    HttpServletRequest http) {
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            unbindService.unbind(id, request.evidenceType(), request.description(), operatorIdentityId);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (TenantOperationException e) {
            return badRequest(e);
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        } catch (CredentialUnbindException e) {
            return conflict(e.getMessage());
        }
    }

    private static ResponseEntity<ApiError> conflict(String message) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("conflict", message));
    }

    private static ResponseEntity<ApiError> badRequest(TenantOperationException e) {
        return ResponseEntity.badRequest().body(new ApiError("bad_request", e.getMessage()));
    }
}
