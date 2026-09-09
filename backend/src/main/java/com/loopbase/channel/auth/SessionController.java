package com.loopbase.channel.auth;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 会话端点（计划 T2）：me（任意有效会话，会话形态/身份尾号）、renew（滑动延展或 401）、
 * logout（撤销本会话）。会话上下文由 {@link AuthTokenFilter} 注入请求属性。
 */
@RestController
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @GetMapping("/api/me")
    public Map<String, Object> me(HttpServletRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kind", request.getAttribute(AuthTokenFilter.ATTR_KIND));
        body.put("restricted", request.getAttribute(AuthTokenFilter.ATTR_RESTRICTED));
        body.put("phoneTail", phoneTail((String) request.getAttribute(AuthTokenFilter.ATTR_PHONE)));
        if (request.getAttribute(AuthTokenFilter.ATTR_TENANT_ID) != null) {
            body.put("tenantId", request.getAttribute(AuthTokenFilter.ATTR_TENANT_ID));
            body.put("roleType", request.getAttribute(AuthTokenFilter.ATTR_ROLE_TYPE));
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

    private static String phoneTail(String phone) {
        if (phone == null || phone.length() <= 4) {
            return phone;
        }
        return phone.substring(phone.length() - 4);
    }
}
