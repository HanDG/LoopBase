package com.loopbase.kernel.identity.service;

/** PC 登录发起限流命中（§8a：同一身份 5 次/小时 → 429，不与三种统一拒绝混淆）。 */
public class PcLoginRateLimitedException extends RuntimeException {

    public PcLoginRateLimitedException() {
        super("PC 登录尝试过于频繁");
    }
}
