package com.loopbase.kernel.identity.service;

/**
 * 绑定分类拒绝（规格 §5）：OPENID_CONFLICT / REPLACE / ADD / MERGED_IDENTITY 一律本类，
 * 对外统一文案「绑定未完成，请联系平台管理员」——不泄露内部类别（防探测）。
 * 类别仅留服务端日志与测试断言。
 */
public class BindingRejectedException extends RuntimeException {

    /** 拒绝类别（§5 D6；仅日志/测试用，不出 API）。RETRY_EXHAUSTED = 锁后重验重试用尽（持续并发交错）。 */
    public enum Reason {OPENID_CONFLICT, REPLACE, ADD, MERGED_IDENTITY, RETRY_EXHAUSTED}

    /** 对外统一文案。 */
    public static final String PUBLIC_MESSAGE = "绑定未完成，请联系平台管理员";

    private final Reason reason;

    public BindingRejectedException(Reason reason, String detail) {
        super(detail);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
