package com.loopbase.channel.shared;

/** 统一错误响应体（HTTP 层，通道层关注）。 */
public record ApiError(String error, String message) {
}
