package com.loopbase.kernel.identity.service;

/**
 * 身份合并拒绝（计划 T15）：keep 已 MERGED、from 已 MERGED、from 持 active 管理授权、
 * 同应用双 ACTIVE 凭证冲突——当前状态与请求冲突（预检视图陈旧或并发交错），通道层翻译
 * 为 409；内核不耦合 HTTP（TenantOperationException 同构）。参数校验类（缺失/相同/无
 * 平台身份）走 400 的 {@link TenantOperationException}。
 */
public class MergeException extends RuntimeException {

    public MergeException(String message) {
        super(message);
    }
}
