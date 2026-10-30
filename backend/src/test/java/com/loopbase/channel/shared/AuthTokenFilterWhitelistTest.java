package com.loopbase.channel.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 白名单常量单测（计划 T2 验收：白名单常量单测断言无通配符；D19 穷举）。
 * 纯 JUnit，无 PG 依赖——plain mvn test 内运行。
 */
class AuthTokenFilterWhitelistTest {

    /** 登录确认六端点（D19：全部需会话，各按对应凭证校验，均不得进入免会话白名单）。 */
    private static final List<String> LOGIN_CONFIRMATION_ENDPOINTS = List.of(
            "GET /api/auth/login-confirmation/pending",
            "POST /api/auth/login-confirmation/confirm",
            "POST /api/auth/login-confirmation/reject",
            "GET /api/auth/login-confirmation/status",
            "POST /api/auth/login-confirmation/cancel",
            "POST /api/auth/login-confirmation/complete");

    @Test
    void sessionFreeWhitelistIsExactEnumeration() {
        assertEquals(Set.of(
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
                "GET /adjudicate.js"), AuthTokenFilter.SESSION_FREE_WHITELIST);
    }

    @Test
    void noWildcardInAnyWhitelist() {
        for (String entry : AuthTokenFilter.SESSION_FREE_WHITELIST) {
            assertFalse(entry.contains("*") || entry.contains("?") || entry.contains("**"),
                    "免会话白名单不得含通配符: " + entry);
            assertTrue(entry.matches("[A-Z]+ /[^*?]*"), "白名单项须为 METHOD /path 精确形式: " + entry);
        }
        for (String entry : AuthTokenFilter.RESTRICTED_ONLY_WHITELIST) {
            assertFalse(entry.contains("*") || entry.contains("?") || entry.contains("**"),
                    "受限白名单不得含通配符: " + entry);
        }
        for (String entry : AuthTokenFilter.MINIAPP_FULL_SESSION_WHITELIST) {
            assertFalse(entry.contains("*") || entry.contains("?") || entry.contains("**"),
                    "小程序全权白名单不得含通配符: " + entry);
        }
    }

    @Test
    void loginConfirmationEndpointsRequireSession() {
        for (String endpoint : LOGIN_CONFIRMATION_ENDPOINTS) {
            assertFalse(AuthTokenFilter.SESSION_FREE_WHITELIST.contains(endpoint),
                    "登录确认端点不得免会话: " + endpoint);
        }
    }

    @Test
    void restrictedOnlyWhitelistIsExactlyStatusCancelComplete() {
        assertEquals(Set.of(
                "GET /api/auth/login-confirmation/status",
                "POST /api/auth/login-confirmation/cancel",
                "POST /api/auth/login-confirmation/complete"),
                AuthTokenFilter.RESTRICTED_ONLY_WHITELIST);
    }

    @Test
    void miniappFullSessionWhitelistIsExactlyPendingConfirmReject() {
        assertEquals(Set.of(
                "GET /api/auth/login-confirmation/pending",
                "POST /api/auth/login-confirmation/confirm",
                "POST /api/auth/login-confirmation/reject"),
                AuthTokenFilter.MINIAPP_FULL_SESSION_WHITELIST);
    }

    /** 六端点被受限专属与小程序全权两集合精确划分：无重叠、无遗漏。 */
    @Test
    void sixConfirmationEndpointsPartitionIntoTwoWhitelists() {
        Set<String> partition = new HashSet<>();
        partition.addAll(AuthTokenFilter.RESTRICTED_ONLY_WHITELIST);
        partition.addAll(AuthTokenFilter.MINIAPP_FULL_SESSION_WHITELIST);
        assertEquals(new HashSet<>(LOGIN_CONFIRMATION_ENDPOINTS), partition,
                "六登录确认端点须被两专属白名单精确划分（无重叠无遗漏）");
    }

    @Test
    void restrictedOnlyWhitelistDisjointFromSessionFree() {
        for (String entry : AuthTokenFilter.RESTRICTED_ONLY_WHITELIST) {
            assertFalse(AuthTokenFilter.SESSION_FREE_WHITELIST.contains(entry),
                    "受限专属端点不得同时免会话: " + entry);
        }
        for (String entry : AuthTokenFilter.MINIAPP_FULL_SESSION_WHITELIST) {
            assertFalse(AuthTokenFilter.SESSION_FREE_WHITELIST.contains(entry),
                    "小程序全权专属端点不得同时免会话: " + entry);
        }
    }
}
