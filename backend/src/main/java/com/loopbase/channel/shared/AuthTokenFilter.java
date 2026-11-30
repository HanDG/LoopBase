package com.loopbase.channel.shared;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.service.SessionService;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.Set;

/**
 * 请求四分类过滤器的鉴权面（计划 T2/§1a/D19）：
 * 白名单外一切路径无有效会话一律 401；受限会话仅放行登录确认的 status/cancel/complete
 * 三端点（其余 403）；非受限会话访问受限三端点同样 403（D19「其余一律 403」）；
 * pending/confirm/reject 仅限小程序全权会话（channel=MINIAPP 且非受限，受限会话与其他
 * 形态——如 PC 端管理员会话——均 403，D19）。
 *
 * <p>免会话白名单逐项枚举 method + path（D19），不用 {@code /api/auth/**} 通配——
 * 白名单通配会把需会话端点错误暴露为免会话入口。静态资源 GET 逐项穷举
 * （根路径 + login.html/app.js/api.js/style.css/tenants.html/tenants.js/roles.html/roles.js；
 * T7/M1 修复随 PC 页落地扩充，后续页面同路扩充）。
 */
public class AuthTokenFilter implements Filter {

    /** 免会话白名单（D19 穷举；单测断言无通配符）。静态资源 GET 逐项枚举——
     * 根路径与 login.html/app.js/api.js/style.css/tenants.html/tenants.js/roles.html/roles.js
     * （T7 随 PC 页落地；M1 修复 Astra P1 补齐 api.js/tenants.html/tenants.js——
     * 登录页引用的共享封装与换发成功后的落地页须可匿名加载；T12 收口补齐
     * roles.html/roles.js——租户管理页链接直达的角色管理页须可匿名加载；T14 补齐
     * adjudicate.html/adjudicate.js——凭证解绑裁决页）。 */
    public static final Set<String> SESSION_FREE_WHITELIST = Set.of(
            "POST /api/member/authorize",
            "POST /api/auth/miniapp/session",
            "POST /api/auth/miniapp/bind",
            "POST /api/auth/login/pc",
            "POST /api/auth/admin/login",
            "POST /api/auth/admin/initial-password",
            "POST /api/admin/bootstrap",
            "GET /",
            "GET /login.html",
            "GET /app.js",
            "GET /admin-login.js",
            "GET /admin-login.css",
            "GET /api.js",
            "GET /style.css",
                "GET /admin-shell.js",
                "GET /admin-console.css",
                "GET /admin-console.js",
                "GET /dashboard.html",
                "GET /account.html",
            "GET /tenants.html",
            "GET /tenants.js",
            "GET /roles.html",
            "GET /roles.js",
            "GET /admins.html",
            "GET /admins.js",
            "GET /audit.html",
            "GET /audit.js",
            "GET /adjudicate.html",
            "GET /adjudicate.js");

    /** 受限会话专属端点（登录确认 status/cancel/complete，端点本体 T6 落地）。 */
    public static final Set<String> RESTRICTED_ONLY_WHITELIST = Set.of(
            "GET /api/auth/login-confirmation/status",
            "POST /api/auth/login-confirmation/cancel",
            "POST /api/auth/login-confirmation/complete");

    /** 小程序全权会话专属端点（D19：pending/confirm/reject 受限会话与其他形态均拒绝）。 */
    public static final Set<String> MINIAPP_FULL_SESSION_WHITELIST = Set.of(
            "GET /api/auth/login-confirmation/pending",
            "POST /api/auth/login-confirmation/confirm",
            "POST /api/auth/login-confirmation/reject");

    // 会话上下文请求属性（过滤器注入，端点读取；TENANT 租户上下文为 T9/T11 隔离断言打底）
    public static final String ATTR_SESSION_ID = "loopbase.sessionId";
    public static final String ATTR_IDENTITY_ID = "loopbase.identityId";
    public static final String ATTR_KIND = "loopbase.kind";
    public static final String ATTR_RESTRICTED = "loopbase.restricted";
    public static final String ATTR_PHONE = "loopbase.phone";
    public static final String ATTR_TENANT_ID = "loopbase.tenantId";
    public static final String ATTR_ROLE_TYPE = "loopbase.roleType";
    /** MINIAPP 会话签发时冻结的 openid（§8a v10 confirm/reject 凭证解析入口）；PC 会话为 null。 */
    public static final String ATTR_OPENID = "loopbase.openid";
    /** 会话渠道（T12 /api/identity/phone 渠道门读取：仅 MINIAPP 渠道会话可换手机号）。 */
    public static final String ATTR_CHANNEL = "loopbase.channel";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final SessionService sessionService;

    public AuthTokenFilter(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest http = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        if(http.getRequestURI().startsWith("/api/clinic/access-grants") || http.getRequestURI().startsWith("/api/clinic/followup-drafts") || http.getRequestURI().startsWith("/api/clinic/contacts") || http.getRequestURI().startsWith("/api/clinic/followups") || http.getRequestURI().startsWith("/api/clinic/briefing") || http.getRequestURI().startsWith("/api/clinic/referral-statistics") || http.getRequestURI().startsWith("/api/clinic/patients") || http.getRequestURI().contains("/plans") || http.getRequestURI().startsWith("/api/clinic/visit-templates") || http.getRequestURI().startsWith("/api/member/") || http.getRequestURI().startsWith("/api/clinic/appointment") || http.getRequestURI().startsWith("/api/clinic/opening") || http.getRequestURI().contains("/appointments") || http.getRequestURI().startsWith("/api/clinic/notice") || http.getRequestURI().startsWith("/api/clinic/exchange-") || http.getRequestURI().contains("/redemptions") || http.getRequestURI().endsWith("/exchange-context"))
            httpResponse.setHeader("Cache-Control","private, no-store");
        String entry = http.getMethod() + " " + http.getRequestURI();

        if (SESSION_FREE_WHITELIST.contains(entry)) {
            chain.doFilter(request, response);
            return;
        }

        String token = bearerToken(http);
        Optional<SessionService.SessionView> view =
                token == null ? Optional.empty() : sessionService.validate(token);
        if (view.isEmpty()) {
            reject(httpResponse, HttpServletResponse.SC_UNAUTHORIZED,
                    new ApiError("unauthorized", "需要有效会话"));
            return;
        }

        var session = view.get();
        if (!sessionService.miniappAdminEnabled() && (RESTRICTED_ONLY_WHITELIST.contains(entry)
                || MINIAPP_FULL_SESSION_WHITELIST.contains(entry))) {
            reject(httpResponse, HttpServletResponse.SC_FORBIDDEN,
                    new ApiError("forbidden", "平台管理仅支持网页账号登录"));
            return;
        }
        boolean restrictedOnly = RESTRICTED_ONLY_WHITELIST.contains(entry);
        if (session.restricted() && !restrictedOnly) {
            reject(httpResponse, HttpServletResponse.SC_FORBIDDEN,
                    new ApiError("forbidden", "受限会话仅可访问登录确认端点"));
            return;
        }
        if (!session.restricted() && restrictedOnly) {
            reject(httpResponse, HttpServletResponse.SC_FORBIDDEN,
                    new ApiError("forbidden", "该端点仅限登录确认受限会话"));
            return;
        }
        boolean miniappOnly = MINIAPP_FULL_SESSION_WHITELIST.contains(entry);
        if (miniappOnly && (session.restricted() || session.channel() != SessionChannel.MINIAPP)) {
            reject(httpResponse, HttpServletResponse.SC_FORBIDDEN,
                    new ApiError("forbidden", "该端点仅限小程序全权会话"));
            return;
        }

        http.setAttribute(ATTR_SESSION_ID, session.sessionId());
        http.setAttribute(ATTR_IDENTITY_ID, session.identityId());
        http.setAttribute(ATTR_KIND, session.kind().name());
        http.setAttribute(ATTR_RESTRICTED, session.restricted());
        http.setAttribute(ATTR_PHONE, session.phone());
        http.setAttribute(ATTR_TENANT_ID, session.tenantId());
        http.setAttribute(ATTR_ROLE_TYPE, session.roleType() == null ? null : session.roleType().name());
        http.setAttribute(ATTR_OPENID, session.openid());
        http.setAttribute(ATTR_CHANNEL, session.channel() == null ? null : session.channel().name());
        chain.doFilter(request, response);
    }

    private static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        String token = header.substring("Bearer ".length()).trim();
        return token.isEmpty() ? null : token;
    }

    private static void reject(HttpServletResponse response, int status, ApiError error)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        JSON.writeValue(response.getWriter(), error);
    }
}
