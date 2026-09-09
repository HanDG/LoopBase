package com.loopbase.kernel.identity.service;

/**
 * 管理授权域操作拒绝（计划 T4）：bootstrap 已消费、重复授予、停用最后一名在位管理员、
 * 授权不存在或已停用、bootstrap 手机号未配置。内核不耦合 HTTP——
 * 通道层（AdminIdentityController）统一翻译为 409。
 */
public class AdminGrantException extends RuntimeException {

    public AdminGrantException(String message) {
        super(message);
    }
}
