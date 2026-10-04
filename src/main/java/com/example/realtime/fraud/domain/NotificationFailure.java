package com.example.realtime.fraud.domain;

/** Safe persisted codes, never an HTTP body, URL or exception message. */
public enum NotificationFailure {
    RATE_LIMITED(true),
    TRANSPORT_UNAVAILABLE(true),
    REMOTE_SERVER_ERROR(true),
    OUTCOME_UNKNOWN(true),
    INVALID_REQUEST(false),
    DESTINATION_REJECTED(false),
    INVALID_RETRY_AFTER(false),
    UNEXPECTED_RESPONSE(false);

    private final boolean retryable;
    NotificationFailure(boolean retryable) { this.retryable = retryable; }
    public boolean retryable() { return retryable; }
}
