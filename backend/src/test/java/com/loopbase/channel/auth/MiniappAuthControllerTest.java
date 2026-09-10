package com.loopbase.channel.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.kernel.identity.port.MiniappExchangeException;
import com.loopbase.kernel.identity.service.BindingService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/**
 * code 置换失败 → 401 login_failed 映射回归（Sol 复审 P2）：适配器包装修复后，
 * 控制器对 MiniappExchangeException 的两端点映射必须成立（fake 模式 IT 触达不了该分支）。
 */
class MiniappAuthControllerTest {

    @Test
    void sessionExchangeFailureMapsTo401LoginFailed() {
        BindingService binding = mock(BindingService.class);
        when(binding.loginByCode("bad")).thenThrow(new MiniappExchangeException("code2session 传输失败"));
        ResponseEntity<?> response = new MiniappAuthController(binding)
                .session(new MiniappAuthController.SessionRequest("bad"));
        assertEquals(401, response.getStatusCode().value());
        ApiError body = (ApiError) response.getBody();
        assertEquals("login_failed", body.error());
        assertEquals("登录失败", body.message());
    }

    @Test
    void bindExchangeFailureMapsTo401LoginFailed() {
        BindingService binding = mock(BindingService.class);
        when(binding.bindByCodeAndPhone("bad", "13800000001"))
                .thenThrow(new MiniappExchangeException("code2session 传输失败"));
        ResponseEntity<?> response = new MiniappAuthController(binding)
                .bind(new MiniappAuthController.BindRequest("bad", "13800000001"));
        assertEquals(401, response.getStatusCode().value());
        assertEquals("login_failed", ((ApiError) response.getBody()).error());
    }
}
