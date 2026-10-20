package com.loopbase.kernel.memory;

public class PatientException extends RuntimeException {
    private final int status;
    private final Long patientId;

    public PatientException(int status, String message) { this(status, message, null); }
    public PatientException(int status, String message, Long patientId) {
        super(message);
        this.status = status;
        this.patientId = patientId;
    }
    public int status() { return status; }
    public Long patientId() { return patientId; }
}
