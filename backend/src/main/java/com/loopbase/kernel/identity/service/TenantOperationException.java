package com.loopbase.kernel.identity.service;

/**
 * 商户治理操作拒绝（计划 T11 / §8 v19 撤权·转让 + §8 v4 停启用）：角色不存在或非前台、
 * 转让前置不满足（新老板身份不存在/未登录过小程序/即当前老板/无在位老板/租户已停用）、
 * 租户不存在。forbidden = 授权面拒绝（仅本租户老板可撤权、跨租户角色拒绝），通道层
 * 翻译为 403；其余翻译为 400。内核不耦合 HTTP（InvitationOperationException 同构）。
 */
public class TenantOperationException extends RuntimeException {

    private final boolean forbidden;

    public TenantOperationException(String message) {
        this(message, false);
    }

    public TenantOperationException(String message, boolean forbidden) {
        super(message);
        this.forbidden = forbidden;
    }

    /** 授权面拒绝（通道层 403）；false = 请求/业务面拒绝（通道层 400）。 */
    public boolean isForbidden() {
        return forbidden;
    }
}
