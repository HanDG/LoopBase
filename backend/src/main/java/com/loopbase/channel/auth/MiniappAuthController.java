package com.loopbase.channel.auth;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.kernel.identity.port.MiniappExchangeException;
import com.loopbase.kernel.identity.service.BindingRejectedException;
import com.loopbase.kernel.identity.service.BindingService;
import com.loopbase.kernel.identity.service.PlatformAlerts;
import com.loopbase.kernel.identity.service.UnboundException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 小程序会话端点（计划 T5 / 规格 §3 各端登录）：session（已绑定换会话）与
 * bind（绑定/重绑，§6.4 单请求单事务）。错误面三类：UNBOUND 403 引导绑定、
 * 分类拒绝统一 400（不泄露内部类别）、code 置换失败 401。FIRST_BIND 告警
 * （D8）在服务事务提交后落——日志失败不影响已提交数据。
 */
@RestController
public class MiniappAuthController {

    record SessionRequest(String code) {
    }

    record BindRequest(String code, String phone) {
    }

    record MerchantView(Long tenantId, String tenantName, String roleType) {
    }

    record SessionResponse(String token, String kind, boolean restricted, List<MerchantView> merchants) {
    }

    private final BindingService bindingService;

    public MiniappAuthController(BindingService bindingService) {
        this.bindingService = bindingService;
    }

    /** 已绑定微信换会话；未绑定 403 {code:"UNBOUND"}。 */
    @PostMapping("/api/auth/miniapp/session")
    public ResponseEntity<?> session(@RequestBody SessionRequest request) {
        if (request.code() == null || request.code().isBlank()) {
            return badRequest("code 必填");
        }
        try {
            return ResponseEntity.ok(toResponse(bindingService.loginByCode(request.code())));
        } catch (UnboundException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "UNBOUND", "message", "微信未绑定"));
        } catch (MiniappExchangeException e) {
            return exchangeFailure(e);
        }
    }

    /** 绑定 / 重绑：单请求单事务；分类拒绝统一 400，凭证零变化且不签发会话。 */
    @PostMapping("/api/auth/miniapp/bind")
    public ResponseEntity<?> bind(@RequestBody BindRequest request) {
        if (request.code() == null || request.code().isBlank()) {
            return badRequest("code 必填");
        }
        if (request.phone() == null || request.phone().isBlank()) {
            return badRequest("phone 必填");
        }
        try {
            BindingService.BindingResult result = bindingService.bindByCodeAndPhone(
                    request.code(), request.phone());
            if (result.firstBind()) {
                // 事务已提交（服务返回后）——D8 告警仅落日志，不回滚不影响响应
                PlatformAlerts.firstBindCompleted(result.identityId(), result.phone(), result.openid());
            }
            return ResponseEntity.ok(toResponse(result));
        } catch (BindingRejectedException e) {
            PlatformAlerts.bindRejected(e.getReason().name(), request.phone(), "<openid-withheld>");
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "bind_rejected", "message", BindingRejectedException.PUBLIC_MESSAGE));
        } catch (MiniappExchangeException e) {
            return exchangeFailure(e);
        }
    }

    private static ResponseEntity<Map<String, String>> badRequest(String message) {
        return ResponseEntity.badRequest().body(Map.of("error", "bad_request", "message", message));
    }

    private static ResponseEntity<ApiError> exchangeFailure(MiniappExchangeException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError("login_failed", "登录失败"));
    }

    private static SessionResponse toResponse(BindingService.BindingResult result) {
        List<MerchantView> merchants = result.merchants().stream()
                .map(m -> new MerchantView(m.tenantId(), m.tenantName(), m.roleType().name()))
                .toList();
        return new SessionResponse(result.token(), result.kind().name(), false, merchants);
    }
}
