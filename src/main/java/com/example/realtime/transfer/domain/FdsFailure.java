package com.example.realtime.transfer.domain;

/** Persisted safe codes. Unknown failures are deliberately not retryable. */
public enum FdsFailure {
    FDS_REDIS_UNAVAILABLE(true), FDS_DB_TRANSIENT(true),
    FDS_PROCESSING_FAILED(false), FDS_OUTCOME_UNKNOWN(false),
    FDS_EVENT_TOO_OLD(false), FDS_EVENT_IN_FUTURE(false),
    FDS_INSUFFICIENT_HISTORY(false), FDS_HISTORY_INVALID(false),
    FDS_CAPACITY_EXCEEDED(false), FDS_LEASE_EXPIRED(false), FDS_ATTEMPTS_EXHAUSTED(false);

    private final boolean retryable;
    FdsFailure(boolean retryable) { this.retryable = retryable; }
    public boolean retryable() { return retryable; }

    public static boolean isRetryableCode(String code) {
        return FDS_REDIS_UNAVAILABLE.name().equals(code) || FDS_DB_TRANSIENT.name().equals(code);
    }
}
