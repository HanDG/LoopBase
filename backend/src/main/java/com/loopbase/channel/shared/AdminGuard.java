package com.loopbase.channel.shared;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 管理守卫（计划 T4 / §4a 平台级第 3 项）：{@code /api/admin/**} 仅 PLATFORM_ADMIN 会话
 * 且 active grant 动态成立可访问——role 表行不构成任何管理权限（v9 单一权威源）。
 * 注册于 AuthTokenFilter 之后（见 WebConfig）：无会话请求已被过滤器 401，
 * 本守卫只裁决「有会话但是否管理员」。
 *
 * <p>例外：{@code POST /api/admin/bootstrap} 是 D19 免会话白名单成员
 * （一次性消费条件由服务层在锁内裁决），守卫同样放行。
 */
public class AdminGuard implements Filter {

    private static final String BOOTSTRAP_ENTRY = "POST /api/admin/bootstrap";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final PlatformAdminGrantService grantService;

    public AdminGuard(PlatformAdminGrantService grantService) {
        this.grantService = grantService;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest http = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        if (BOOTSTRAP_ENTRY.equals(http.getMethod() + " " + http.getRequestURI())) {
            chain.doFilter(request, response);
            return;
        }

        Object kind = http.getAttribute(AuthTokenFilter.ATTR_KIND);
        if (!SessionKind.PLATFORM_ADMIN.name().equals(kind)) {
            reject(httpResponse, "仅平台管理员可访问管理端点");
            return;
        }
        Long identityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        if (identityId == null || !grantService.hasActiveGrant(identityId)) {
            // 动态校验：会话过滤器校验后 grant 仍可能在此窗口被停用——守卫不信任过滤器时点
            reject(httpResponse, "管理授权已失效");
            return;
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        JSON.writeValue(response.getWriter(), new ApiError("forbidden", message));
    }
}
