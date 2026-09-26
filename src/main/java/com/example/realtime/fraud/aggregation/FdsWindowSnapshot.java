package com.example.realtime.fraud.aggregation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Duration;

/** Observed Redis history, not a claim that all completed DB transfers have arrived. */
public record FdsWindowSnapshot(long transferId, long sourceAccountId, Instant evaluatedAt,
                                Instant observedAt, Instant historyStartedAt, HistoryStatus historyStatus,
                                int frequencyCount, BigDecimal amountSum, int distinctRecipients,
                                Duration frequencyWindow, Duration amountWindow, Duration recipientWindow) {
    public enum HistoryStatus { WARMING_UP, AVAILABLE }
}
