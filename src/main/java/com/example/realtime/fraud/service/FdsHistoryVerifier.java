package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

/**
 * Tells "no earlier transfers" apart from "Redis lost them" when the Redis history is shorter than the window.
 * PostgreSQL is the source of completed transfers: if every completed transfer of the source account in the
 * largest window is already in the snapshot, the short history is complete (for example idle keys expired).
 * Any unobserved transfer, including one whose FDS has not run yet, keeps WARMING_UP.
 */
public class FdsHistoryVerifier {
    /** Served by idx_account_transfer_source_completed_at (V8): source account, then a completed_at range. */
    static final String SQL = """
            SELECT id FROM account_transfer
            WHERE source_account_id = ? AND status = 'COMPLETED'
              AND completed_at >= ? AND completed_at < ?
            ORDER BY id
            LIMIT ?
            """;
    private final JdbcTemplate jdbc;
    private final int maxEntries;

    public FdsHistoryVerifier(JdbcTemplate jdbc, int maxEntries) {
        this.jdbc = Objects.requireNonNull(jdbc);
        if (maxEntries < 1) throw new IllegalArgumentException("maxEntries must be positive");
        this.maxEntries = maxEntries;
    }

    /** Returns the same snapshot unless it is WARMING_UP and the database proves the window is fully observed. */
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, readOnly = true, timeout = 5)
    public FdsWindowSnapshot verify(FdsWindowSnapshot snapshot) {
        if (snapshot.historyStatus() != FdsWindowSnapshot.HistoryStatus.WARMING_UP) return snapshot;
        long end = snapshot.evaluatedAt().toEpochMilli();
        long start = end - snapshot.largestWindow().toMillis();
        // Redis keeps millisecond scores and uses (start, end]; floor(completed_at) in that range is
        // completed_at >= start + 1ms and completed_at < end + 1ms.
        List<Long> ids = jdbc.queryForList(SQL, Long.class, snapshot.sourceAccountId(), utc(start + 1), utc(end + 1),
                maxEntries + 1);
        boolean complete = ids.size() <= maxEntries
                && ids.contains(snapshot.transferId())
                && snapshot.windowTransferIds().containsAll(ids);
        return complete ? snapshot.databaseVerified() : snapshot;
    }

    private static OffsetDateTime utc(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).atOffset(ZoneOffset.UTC);
    }
}
