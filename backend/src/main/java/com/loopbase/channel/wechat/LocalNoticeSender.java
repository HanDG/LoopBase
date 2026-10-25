package com.loopbase.channel.wechat;

import com.loopbase.kernel.notification.OutboundSender;

/** Explicit local simulation only; it never calls WeChat. */
public class LocalNoticeSender implements OutboundSender {
    private final Outcome outcome;
    public LocalNoticeSender(Outcome outcome){this.outcome=outcome;}
    public Result send(Message message){return new Result(outcome,"SIMULATED");}
}
