package com.loopbase.kernel.identity.service;

public class MemberAccessException extends RuntimeException {
    private final int status;
    private final String code;
    public MemberAccessException(int status, String code, String message) {
        super(message); this.status=status; this.code=code;
    }
    public MemberAccessException(int status, String message) { this(status,"member_rejected",message); }
    public int status() { return status; }
    public String code() { return code; }
}
