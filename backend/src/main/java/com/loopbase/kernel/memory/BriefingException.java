package com.loopbase.kernel.memory;

public class BriefingException extends RuntimeException {
    private final int status;
    public BriefingException(int status,String message){super(message);this.status=status;}
    public int status(){return status;}
}
