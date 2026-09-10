package com.loopbase.kernel.identity.service;

/**
 * PC 登录发起统一拒绝（§8a：身份不存在 / 无 active grant / 无 active 小程序凭证）。
 * 不携带失败原因——控制器对三种失败回同一文案同一状态码（防枚举）。
 */
public class PcLoginRejectedException extends RuntimeException {

    public PcLoginRejectedException() {
        super("PC 登录发起拒绝（统一文案，不区分原因）");
    }
}
