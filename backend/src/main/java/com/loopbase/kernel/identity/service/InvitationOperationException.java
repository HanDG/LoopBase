package com.loopbase.kernel.identity.service;

/**
 * 商户邀请操作拒绝（计划 T8 / §4 邀请生命周期·生成）：调用方非本租户老板（OWNER∧active）、
 * (租户, 手机号) 已有 PENDING 待消费邀请。内核不耦合 HTTP——
 * 通道层（T9 商户邀请端点）翻译为对应状态码。
 */
public class InvitationOperationException extends RuntimeException {

    public InvitationOperationException(String message) {
        super(message);
    }
}