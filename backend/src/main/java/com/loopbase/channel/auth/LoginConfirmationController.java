package com.loopbase.channel.auth;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.LoginConfirmationService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录确认六端点（计划 T6 / 规格 §8a v19.1）。会话形态由 {@link AuthTokenFilter}
 * 三白名单裁决：pending/confirm/reject 仅小程序全权会话；status/cancel/complete
 * 仅受限会话。会话身份/会话 id 从过滤器注入的请求属性读取；status/cancel/complete
 * 除身份归属外均核对会话为该尝试的绑定发起方（M1 修复轮 2 Sol P1：在途竞态闭合）。
 */
@RestController
public class LoginConfirmationController {

    record ConfirmRequest(String code) {
    }

    record AttemptRequest(String attemptId) {
    }

    private final LoginConfirmationService loginConfirmationService;

    public LoginConfirmationController(LoginConfirmationService loginConfirmationService) {
        this.loginConfirmationService = loginConfirmationService;
    }

    /** 小程序确认页：本人名下当前待确认卡片；无待确认 → attemptId 空对象（非错误）。 */
    @GetMapping("/api/auth/login-confirmation/pending")
    public Map<String, Object> pending(HttpServletRequest request) {
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        return loginConfirmationService.pendingCard(identityId)
                .<Map<String, Object>>map(card -> {
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("attemptId", card.attemptId());
                    body.put("phoneTail", card.phoneTail());
                    body.put("createdAt", card.createdAt());
                    body.put("expiresAt", card.expiresAt());
                    return body;
                })
                .orElseGet(() -> Collections.singletonMap("attemptId", null));
    }

    /** 小程序确认：四项等值 + 码校验通过 → CONFIRMED（并发仅一笔成功）；否则 400。
     * 凭证由会话 openid 解析（过滤器注入，§8a v10）。 */
    @PostMapping("/api/auth/login-confirmation/confirm")
    public ResponseEntity<?> confirm(@RequestBody ConfirmRequest body, HttpServletRequest request) {
        if (body.code() == null || body.code().isBlank()) {
            return ResponseEntity.badRequest().body(new ApiError("bad_request", "code 必填"));
        }
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        String openid = (String) request.getAttribute(AuthTokenFilter.ATTR_OPENID);
        boolean confirmed = loginConfirmationService.confirm(identityId, openid, body.code());
        if (!confirmed) {
            return ResponseEntity.badRequest().body(
                    new ApiError("confirm_rejected", "确认失败：无可确认事务或校验未通过"));
        }
        return ResponseEntity.ok(Map.of("confirmed", true));
    }

    /** 小程序拒绝：本人当前 PENDING 置 VOIDED（无需输码）；无可拒绝项 → false 非错误。 */
    @PostMapping("/api/auth/login-confirmation/reject")
    public Map<String, Object> reject(HttpServletRequest request) {
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        String openid = (String) request.getAttribute(AuthTokenFilter.ATTR_OPENID);
        return Map.of("rejected", loginConfirmationService.reject(identityId, openid));
    }

    /** PC 状态轮询（受限会话）：PENDING 过期在此惰性收口；attemptId 不归属 → 404。 */
    @GetMapping("/api/auth/login-confirmation/status")
    public ResponseEntity<?> status(@RequestParam(value = "attemptId", required = false) String attemptId,
                                    HttpServletRequest request) {
        if (attemptId == null || attemptId.isBlank()) {
            return ResponseEntity.badRequest().body(new ApiError("bad_request", "attemptId 必填"));
        }
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        Long sessionId = (Long) request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
        return loginConfirmationService.statusOf(identityId, sessionId, attemptId)
                .<ResponseEntity<?>>map(status -> ResponseEntity.ok(Map.of(
                        "status", status.status(), "expiresAt", status.expiresAt())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ApiError("not_found", "登录确认事务不存在")));
    }

    /** PC 发起方取消（受限会话）：本人 PENDING 置 CANCELLED；幂等（false 非错误）。 */
    @PostMapping("/api/auth/login-confirmation/cancel")
    public ResponseEntity<?> cancel(@RequestBody AttemptRequest body, HttpServletRequest request) {
        if (body.attemptId() == null || body.attemptId().isBlank()) {
            return ResponseEntity.badRequest().body(new ApiError("bad_request", "attemptId 必填"));
        }
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        Long sessionId = (Long) request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
        boolean cancelled = loginConfirmationService.cancel(identityId, sessionId, body.attemptId());
        return ResponseEntity.ok(Map.of("cancelled", cancelled));
    }

    /** PC 换发（受限会话）：仅 CONFIRMED 放行，换发全权会话并撤销受限会话（重放即 401；
     * 并发/重放/授权失效均 400）。 */
    @PostMapping("/api/auth/login-confirmation/complete")
    public ResponseEntity<?> complete(@RequestBody AttemptRequest body, HttpServletRequest request) {
        if (body.attemptId() == null || body.attemptId().isBlank()) {
            return ResponseEntity.badRequest().body(new ApiError("bad_request", "attemptId 必填"));
        }
        Long identityId = (Long) request.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        Long sessionId = (Long) request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
        return loginConfirmationService.complete(identityId, sessionId, body.attemptId())
                .<ResponseEntity<?>>map(full -> {
                    Map<String, Object> responseBody = new LinkedHashMap<>();
                    responseBody.put("token", full.token());
                    responseBody.put("kind", "PLATFORM_ADMIN");
                    responseBody.put("expiresAt", full.expiresAt());
                    return ResponseEntity.ok(responseBody);
                })
                .orElseGet(() -> ResponseEntity.badRequest()
                        .body(new ApiError("not_confirmed", "换发失败：事务不存在、未确认或授权已失效")));
    }
}
