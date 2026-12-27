package com.example.realtime.fraud.aggregation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;

/** Calculates exact decimal totals over one atomic Redis snapshot; never uses double for money. */
public final class FdsWindowCalculator {
    public record Entry(long transferId, long completedAtMillis, BigDecimal amount, long recipientId) {
        public Entry {
            if (transferId <= 0 || completedAtMillis < 0 || recipientId <= 0) throw new IllegalArgumentException("Invalid entry");
            amount = canonicalAmount(amount);
        }
    }

    public static BigDecimal canonicalAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Positive amount required");
        if ((long) amount.precision() - amount.scale() > 17) throw new IllegalArgumentException("Amount exceeds NUMERIC(19,2)");
        BigDecimal canonical = amount.setScale(2, java.math.RoundingMode.UNNECESSARY);
        if (canonical.precision() > 19) throw new IllegalArgumentException("Amount exceeds NUMERIC(19,2)");
        return canonical;
    }

    public FdsWindowSnapshot calculate(long transferId, long sourceId, long time, long now, long historyStart,
                                       List<Entry> entries, FdsAggregationProperties policy) {
        var status = time - policy.largestWindowMillis() >= historyStart
                ? FdsWindowSnapshot.HistoryStatus.AVAILABLE : FdsWindowSnapshot.HistoryStatus.WARMING_UP;
        return aggregate(transferId, sourceId, time, now, historyStart, entries, status,
                policy.frequencyWindow(), policy.amountWindow(), policy.recipientWindow());
    }

    public FdsWindowSnapshot rebuild(FdsWindowSnapshot sample, List<Entry> rows) {
        return aggregate(sample.transferId(), sample.sourceAccountId(), sample.evaluatedAt().toEpochMilli(),
                sample.observedAt().toEpochMilli(), sample.historyStartedAt().toEpochMilli(), rows,
                FdsWindowSnapshot.HistoryStatus.DATABASE_REBUILT, sample.frequencyWindow(),
                sample.amountWindow(), sample.recipientWindow());
    }

    private FdsWindowSnapshot aggregate(long transferId, long sourceId, long time, long now, long historyStart,
                                        List<Entry> entries, FdsWindowSnapshot.HistoryStatus status,
                                        Duration frequency, Duration amount, Duration recipient) {
        long largest = Math.max(frequency.toMillis(), Math.max(amount.toMillis(), recipient.toMillis()));
        int count = 0;
        BigDecimal sum = new BigDecimal("0.00");
        var recipients = new HashSet<Long>();
        var seen = new HashSet<Long>();
        var windowIds = new HashSet<Long>();
        boolean currentPresent = false;
        for (Entry entry : entries) {
            if (!seen.add(entry.transferId())) throw new IllegalStateException("Duplicate snapshot member");
            if (entry.transferId() == transferId && entry.completedAtMillis() == time) currentPresent = true;
            long age = time - entry.completedAtMillis();
            if (age < 0) continue;
            if (age < largest) windowIds.add(entry.transferId());
            if (age < frequency.toMillis()) count++;
            if (age < amount.toMillis()) sum = sum.add(entry.amount());
            if (age < recipient.toMillis()) recipients.add(entry.recipientId());
        }
        if (!currentPresent) throw new IllegalStateException("Current transfer missing from snapshot");
        return new FdsWindowSnapshot(transferId, sourceId, Instant.ofEpochMilli(time), Instant.ofEpochMilli(now),
                Instant.ofEpochMilli(historyStart), status, count, sum, recipients.size(),
                frequency, amount, recipient, windowIds);
    }
}
