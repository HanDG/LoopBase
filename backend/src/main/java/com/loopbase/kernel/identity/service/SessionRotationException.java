package com.loopbase.kernel.identity.service;

/**
 * 会话语义内换发拒绝（计划 T9 / D2 / D18）：来源会话形态不允许、identity 非 ACTIVE、
 * 目标租户无活跃角色或已停用、会话已被并发换发或撤销。内核不耦合 HTTP——
 * 通道层（SessionController）翻译为 403。
 */
public class SessionRotationException extends RuntimeException {

    public SessionRotationException(String message) {
        super(message);
    }
}