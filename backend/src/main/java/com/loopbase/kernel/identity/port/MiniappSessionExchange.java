package com.loopbase.kernel.identity.port;

/** 小程序会话交换端口（计划 T5）：code → (openid, unionid)。真实微信适配器在 T16 验证。 */
public interface MiniappSessionExchange {

    /** code2session 结果：openid 必非空，unionid 可空（未关联开放平台）。 */
    record Session(String openid, String unionid) {
    }

    /** 交换指定 js_code。失败（code 无效 / 微信侧错误）抛 {@link MiniappExchangeException}。 */
    Session exchange(String code);
}
