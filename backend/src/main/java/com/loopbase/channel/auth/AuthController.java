package com.loopbase.channel.auth;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.kernel.identity.service.LoginConfirmationService;
import com.loopbase.kernel.identity.service.PcLoginRateLimitedException;
import com.loopbase.kernel.identity.service.PcLoginRejectedException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * PC 管理员登录发起端点（计划 T6 / 规格 §8a v19.1）：仅手机号声明，不构成认证。
 * 三种失败（身份不存在 / 无 active grant / 无 active 小程序凭证）统一 401 同文案
 * （防枚举）；限流 429。成功返回受限会话 token + attemptId + 确认码明文（仅此一次）。
 */
@RestController
public class AuthController {

    /** 统一拒绝文案（§8a 冻结：三种失败不可区分）。 */
    static final String LOGIN_REJECTED_MESSAGE =
            "登录失败：请确认手机号正确且已完成小程序绑定";

    record PcLoginRequest(String phone) {
    }

    private final LoginConfirmationService loginConfirmationService;

    public AuthController(LoginConfirmationService loginConfirmationService) {
        this.loginConfirmationService = loginConfirmationService;
    }

    @PostMapping("/api/auth/login/pc")
    public ResponseEntity<?> loginPc(@RequestBody PcLoginRequest request) {
        if (request.phone() == null || request.phone().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(new ApiError("bad_request", "phone 必填"));
        }
        try {
            LoginConfirmationService.PcLoginInitiation initiation =
                    loginConfirmationService.initiatePcLogin(request.phone());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("token", initiation.token());
            body.put("attemptId", initiation.attemptId());
            body.put("confirmCode", initiation.confirmCode());
            body.put("phoneTail", initiation.phoneTail());
            body.put("expiresAt", initiation.expiresAt());
            return ResponseEntity.ok(body);
        } catch (PcLoginRejectedException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ApiError("login_failed", LOGIN_REJECTED_MESSAGE));
        } catch (PcLoginRateLimitedException e) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(new ApiError("rate_limited", "尝试过于频繁，请稍后再试"));
        }
    }
}
