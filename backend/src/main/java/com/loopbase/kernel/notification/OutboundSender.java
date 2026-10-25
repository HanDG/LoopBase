package com.loopbase.kernel.notification;

/** Provider acceptance is not evidence of delivery. Network exceptions have an unknown outcome. */
public interface OutboundSender {
    record Message(long attemptId,long identityId,String account,String content) { }
    enum Outcome { ACCEPTED, REJECTED, UNKNOWN }
    record Result(Outcome outcome,String code) { }
    Result send(Message message);
}
