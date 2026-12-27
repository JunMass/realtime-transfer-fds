package com.example.realtime.fraud.aggregation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Duration;
import java.util.Set;

/**
 * Evaluation window from Redis or a bounded database rebuild, with its source recorded in historyStatus.
 * windowTransferIds contains the IDs for row-level comparison in (t - largest, t], current included.
 * A DATABASE_REBUILT summary after Redis saturation has no materialized IDs (empty set).
 * Use the rule aggregates for evaluation, never the size of this set.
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
        // DATABASE_REBUILT replaces a partial Redis sample with the full bounded DB window.
        // INCOMPLETE indicates that the DB could not confirm a bounded window.
        WARMING_UP, AVAILABLE, DATABASE_VERIFIED, DATABASE_REBUILT, INCOMPLETE;

        public boolean complete() {
            return this != WARMING_UP && this != INCOMPLETE;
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

    public FdsWindowSnapshot incomplete() {
        return withHistory(HistoryStatus.INCOMPLETE);
    }

    /** The database confirmed the short Redis history is complete for this window; aggregates do not change. */
    public FdsWindowSnapshot databaseVerified() {
        if (historyStatus != HistoryStatus.WARMING_UP) {
            throw new IllegalStateException("Only a warming-up history can be verified by the database");
        }
        return withHistory(HistoryStatus.DATABASE_VERIFIED);
    }

    private FdsWindowSnapshot withHistory(HistoryStatus status) {
        return new FdsWindowSnapshot(transferId, sourceAccountId, evaluatedAt, observedAt, historyStartedAt,
                status, frequencyCount, amountSum, distinctRecipients,
                frequencyWindow, amountWindow, recipientWindow, windowTransferIds);
    }
}
