package com.loopbase.kernel.identity.port;

/** code2session 失败（无效 code / 微信侧 errcode）——控制器统一翻译 401 登录失败。 */
public class MiniappExchangeException extends RuntimeException {

    public MiniappExchangeException(String message) {
        super(message);
    }

    public MiniappExchangeException(String message, Throwable cause) {
        super(message, cause);
    }
}
