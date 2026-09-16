package com.loopbase.kernel.identity.service;

/**
 * 会员换手机号拒绝（计划 T12 / §8 会员换手机号）：会话/身份前提不成立（身份非 ACTIVE、
 * 无 active MINIAPP 凭证）为 forbidden（通道层 403）；请求面拒绝（newPhone 必填、同号、
 * 被其他账号占用）翻译为 400。内核不耦合 HTTP（TenantOperationException 同构）。
 */
public class PhoneChangeException extends RuntimeException {

    private final boolean forbidden;

    public PhoneChangeException(String message, boolean forbidden) {
        super(message);
        this.forbidden = forbidden;
    }

    /** 前提面拒绝（通道层 403）；false = 请求/占用面拒绝（通道层 400）。 */
    public boolean isForbidden() {
        return forbidden;
    }
}
