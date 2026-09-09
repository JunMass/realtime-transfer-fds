package com.example.realtime.transfer.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record TransferCompletedEvent(
        UUID eventId,
        int eventVersion,
        long transferId,
        UUID requestId,
        long sourceAccountId,
        long targetAccountId,
        BigDecimal amount,
        Instant completedAt
) {

    public static final int CURRENT_VERSION = 1;

    public TransferCompletedEvent {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(requestId, "requestId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(completedAt, "completedAt must not be null");

        if (eventVersion != CURRENT_VERSION) {
            throw new IllegalArgumentException("eventVersion must be current version");
        }
        if (transferId <= 0 || sourceAccountId <= 0 || targetAccountId <= 0) {
            throw new IllegalArgumentException("ids must be positive");
        }
        if (sourceAccountId == targetAccountId) {
            throw new IllegalArgumentException("sourceAccountId and targetAccountId must be different");
        }
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }
}
