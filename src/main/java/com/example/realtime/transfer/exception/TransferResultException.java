package com.example.realtime.transfer.exception;

public class TransferResultException extends RuntimeException {
    public enum Kind { NOT_AVAILABLE, UNAVAILABLE }
    private final Kind kind;
    public TransferResultException(Kind kind) {
        super("Transfer result " + kind.name());
        this.kind = kind;
    }
    public Kind kind() { return kind; }
}
