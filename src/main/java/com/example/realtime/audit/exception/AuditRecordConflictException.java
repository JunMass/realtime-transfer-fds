package com.example.realtime.audit.exception;

public class AuditRecordConflictException extends IllegalStateException {

    public AuditRecordConflictException() {
        super("Conflicting audit decision for the same message and event type");
    }
}
