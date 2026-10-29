package com.loopbase.channel.auth;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.RoleService;
import com.loopbase.kernel.identity.service.SessionRotationException;
import com.loopbase.kernel.identity.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 会话端点（计划 T2/T9）：me（任意有效会话，会话形态/身份尾号）、renew（滑动延展或 401）、
 * logout（撤销本会话）、我的商户列表与商户切换回路（T9：me/tenants、select-tenant、
 * back-to-platform——轮换 = 撤旧签新单事务）。会话上下文由 {@link AuthTokenFilter} 注入请求属性。
 */
@RestController
public class SessionController {

    private final SessionService sessionService;
    private final RoleService roleService;
    private final PlatformAdminGrantService grantService;

    public SessionController(SessionService sessionService, RoleService roleService,
                             PlatformAdminGrantService grantService) {
        this.sessionService = sessionService;
        this.roleService = roleService;
        this.grantService = grantService;
    }

    @GetMapping("/api/me")
    public Map<String, Object> me(HttpServletRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kind", request.getAttribute(AuthTokenFilter.ATTR_KIND));
        body.put("identityId", request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID));
        body.put("restricted", request.getAttribute(AuthTokenFilter.ATTR_RESTRICTED));
        body.put("phoneTail", phoneTail((String) request.getAttribute(AuthTokenFilter.ATTR_PHONE)));
        body.put("canConfirmLogin", sessionService.miniappAdminEnabled() && grantService.hasActiveGrant(
                (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID)));
        if (request.getAttribute(AuthTokenFilter.ATTR_TENANT_ID) != null) {
            Long tenantId = (Long) request.getAttribute(AuthTokenFilter.ATTR_TENANT_ID);
            body.put("tenantId", tenantId);
            body.put("roleType", request.getAttribute(AuthTokenFilter.ATTR_ROLE_TYPE));
            body.put("tenantName", roleService.tenantName(tenantId));
        }
        return body;
    }

    @PostMapping("/api/session/renew")
    public ResponseEntity<?> renew(HttpServletRequest request) {
        Long sessionId = (Long) request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
        OffsetDateTime newExpiresAt = sessionService.renew(sessionId);
        if (newExpiresAt == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ApiError("unauthorized", "会话已失效，无法续期"));
        }
        return ResponseEntity.ok(Map.of("expiresAt", newExpiresAt));
    }

    @PostMapping("/api/session/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        Long sessionId = (Long) request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
        sessionService.revoke(sessionId);
        return Map.of("ok", true);
    }

    // ---------------------------------------------------------------- T9 商户切换回路

    /** select-tenant 请求体（target tenant 显式声明；缺省/类型错误 → 400）。 */
    private record SelectTenantRequest(Long tenantId) {
    }

    /** 我的商户列表（§2 规则 4 平台级会话边界）：PLATFORM 或 PLATFORM_ADMIN。 */
    @GetMapping("/api/me/tenants")
    public ResponseEntity<?> myTenants(HttpServletRequest request) {
        String kind = (String) request.getAttribute(AuthTokenFilter.ATTR_KIND);
        if (!SessionKind.PLATFORM.name().equals(kind)
                && !SessionKind.PLATFORM_ADMIN.name().equals(kind)) {
            return forbidden("该端点仅限平台会话");
        }
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        return ResponseEntity.ok(roleService.activeMerchantRoles(identityId).stream().map(e -> java.util.Map.of(
                "tenantId",Long.toString(e.tenantId()),"name",e.name(),"roleType",e.roleType())).toList());
    }

    /** 换发租户会话（D2 TENANT 唯一入口，接受 PLATFORM 与 PLATFORM_ADMIN，v3.1）。 */
    @PostMapping("/api/session/select-tenant")
    public ResponseEntity<?> selectTenant(HttpServletRequest request,
                                          @RequestBody SelectTenantRequest body) {
        if (body == null || body.tenantId() == null) {
            return badRequest("tenantId 必填");
        }
        Long sessionId = (Long) request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
        try {
            SessionService.IssuedSession issued = sessionService.selectTenant(sessionId, body.tenantId());
            return ResponseEntity.ok(Map.of("token", issued.token(), "expiresAt", issued.expiresAt(),
                    "kind", SessionKind.TENANT.name(), "tenantId", Long.toString(body.tenantId())));
        } catch (SessionRotationException e) {
            return forbidden(e.getMessage());
        }
    }

    /** 返回平台会话（D18 对称轮换；换发目标按 grant 动态判定，v3.1）。 */
    @PostMapping("/api/session/back-to-platform")
    public ResponseEntity<?> backToPlatform(HttpServletRequest request) {
        Long sessionId = (Long) request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
        try {
            SessionService.IssuedSession issued = sessionService.backToPlatform(sessionId);
            return ResponseEntity.ok(Map.of("token", issued.token(), "expiresAt", issued.expiresAt()));
        } catch (SessionRotationException e) {
            return forbidden(e.getMessage());
        }
    }

    private static ResponseEntity<ApiError> forbidden(String message) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiError("forbidden", message));
    }

    private static ResponseEntity<ApiError> badRequest(String message) {
        return ResponseEntity.badRequest()
                .body(new ApiError("bad_request", message));
    }

    private static String phoneTail(String phone) {
        if (phone == null || phone.length() <= 4) {
            return phone;
        }
        return phone.substring(phone.length() - 4);
    }
}
