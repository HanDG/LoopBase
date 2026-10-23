package com.loopbase.channel.auth;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.service.IdentityService;
import com.loopbase.kernel.identity.service.PhoneChangeException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 身份自助端点（计划 T12 / 规格 §8 会员换手机号）：换手机号——仅小程序渠道会话可调
 * （门是渠道非 kind：小程序进入租户的 TENANT 会话与小程序登录的管理员会话同为门内，
 * PC 渠道一律 403；受限会话已被过滤器挡在端点之外）。单事务换号 + 旧手机号 PENDING
 * 邀请失效（INVALIDATED(PHONE_CHANGED)），身份 id / 角色 / 会话 / 凭证不动。
 */
@RestController
public class IdentityController {

    /** 换手机号请求体（§3a 手机号 = 声明字段，无验证码）。 */
    record ChangePhoneRequest(String newPhone) {
    }

    private final IdentityService identityService;

    public IdentityController(IdentityService identityService) {
        this.identityService = identityService;
    }

    /** 换手机号：占用号拒绝并提示转平台处理（合并属 T15）；无 SMS / 验证码 / 人工核身。 */
    @PostMapping("/api/identity/phone")
    public ResponseEntity<?> changePhone(@RequestBody ChangePhoneRequest request,
                                         HttpServletRequest http) {
        if (request == null || request.newPhone() == null || request.newPhone().isBlank()) {
            return badRequest("newPhone 必填");
        }
        String channel = (String) http.getAttribute(AuthTokenFilter.ATTR_CHANNEL);
        if (!SessionChannel.MINIAPP.name().equals(channel)) {
            return forbidden("仅小程序会话可修改手机号");
        }
        Long identityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            identityService.changePhoneOwn(identityId, request.newPhone(),(Long)http.getAttribute(AuthTokenFilter.ATTR_SESSION_ID));
        } catch (PhoneChangeException e) {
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
