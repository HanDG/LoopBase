package com.loopbase.kernel.identity.service;

/**
 * 凭证解绑拒绝（计划 T14）：凭证不存在、非 ACTIVE（含已 UNBOUND 留痕行）或目标身份
 * 已失效——当前状态与请求冲突（视图陈旧），通道层翻译为 409；内核不耦合 HTTP
 * （TenantOperationException 同构）。
 */
public class CredentialUnbindException extends RuntimeException {

    public CredentialUnbindException(String message) {
        super(message);
    }
}
