package com.example.realtime.fraud.aggregation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Duration;
import java.util.Set;

/**
 * Observed Redis history, not a claim that all completed DB transfers have arrived.
 * windowTransferIds are the transfers observed in the largest window (t - largest, t], current included.
 */
public record FdsWindowSnapshot(long transferId, long sourceAccountId, Instant evaluatedAt,
                                Instant observedAt, Instant historyStartedAt, HistoryStatus historyStatus,
                                int frequencyCount, BigDecimal amountSum, int distinctRecipients,
                                Duration frequencyWindow, Duration amountWindow, Duration recipientWindow,
                                Set<Long> windowTransferIds) {
    /**
     * AVAILABLE: Redis has observed the account for at least the largest window.
     * DATABASE_VERIFIED: the Redis history is shorter, but PostgreSQL shows every completed transfer of the
     * account in the largest window is already in this snapshot (for example its keys expired while idle).
     * WARMING_UP: neither holds, so a below-threshold value must not be read as "not matched".
     */
    public enum HistoryStatus {
        WARMING_UP, AVAILABLE, DATABASE_VERIFIED;

        public boolean complete() {
            return this != WARMING_UP;
        }
    }

    public FdsWindowSnapshot {
        windowTransferIds = Set.copyOf(windowTransferIds);
    }

    public Duration largestWindow() {
        Duration largest = frequencyWindow;
        if (amountWindow.compareTo(largest) > 0) largest = amountWindow;
        if (recipientWindow.compareTo(largest) > 0) largest = recipientWindow;
        return largest;
    }

    /** The database confirmed the short Redis history is complete for this window; aggregates do not change. */
    public FdsWindowSnapshot databaseVerified() {
        if (historyStatus != HistoryStatus.WARMING_UP) {
            throw new IllegalStateException("Only a warming-up history can be verified by the database");
        }
        return new FdsWindowSnapshot(transferId, sourceAccountId, evaluatedAt, observedAt, historyStartedAt,
                HistoryStatus.DATABASE_VERIFIED, frequencyCount, amountSum, distinctRecipients,
                frequencyWindow, amountWindow, recipientWindow, windowTransferIds);
    }
}
