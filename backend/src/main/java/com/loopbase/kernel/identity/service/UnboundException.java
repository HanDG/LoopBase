package com.loopbase.kernel.identity.service;

/** 会话签发路径：该微信尚未绑定任何身份——控制器翻译 403 {code:"UNBOUND"} 引导进绑定流。 */
public class UnboundException extends RuntimeException {

    public UnboundException(String message) {
        super(message);
    }
}
