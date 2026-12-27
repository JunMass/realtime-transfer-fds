package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.fraud.aggregation.FdsWindowCalculator;
import com.example.realtime.fraud.aggregation.FdsWindowCalculator.Entry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Detect missing transfers even after Redis warmup. Never patch Redis or re-run settlement here. */
public class FdsHistoryVerifier {
    /** Served by idx_account_transfer_source_completed_at (V8): source account, then a completed_at range. */
    // All aggregates are order-independent. Reject the entire result above the cap.
    static final String SQL = """
            SELECT id, completed_at, amount, target_account_id FROM account_transfer
            WHERE source_account_id = ? AND status = 'COMPLETED'
              AND completed_at >= ? AND completed_at < ?
            LIMIT ?
            """;
    // During saturation and refill, Redis lacks a complete history. Aggregate the same bounded input
    // in PostgreSQL. The outer aggregate must not hide truncation or a missing current row.
    static final String SUMMARY_SQL = """
            SELECT count(*) AS window_size,
                   count(*) FILTER (WHERE id = ? AND completed_at >= ?) AS current_rows,
                   count(*) FILTER (WHERE completed_at >= ?) AS frequency,
                   sum(amount) FILTER (WHERE completed_at >= ?) AS total,
                   count(DISTINCT target_account_id) FILTER (WHERE completed_at >= ?) AS recipients
            FROM (
            """ + SQL + ") AS bounded_history";

    static final RowMapper<Entry> ROW = (rs, index) -> new Entry(rs.getLong("id"),
            rs.getTimestamp("completed_at").toInstant().toEpochMilli(),
            rs.getBigDecimal("amount"), rs.getLong("target_account_id"));
    private final FdsWindowCalculator calculator = new FdsWindowCalculator();
    private final JdbcTemplate jdbc;
    private final int maxEntries;

    public FdsHistoryVerifier(JdbcTemplate jdbc, int maxEntries) {
        this.jdbc = Objects.requireNonNull(jdbc);
        if (maxEntries < 1) throw new IllegalArgumentException("maxEntries must be positive");
        this.maxEntries = maxEntries;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, readOnly = true, timeout = 5)
    public FdsWindowSnapshot verify(FdsWindowSnapshot snapshot) {
        long end = snapshot.evaluatedAt().toEpochMilli();
        long start = end - snapshot.largestWindow().toMillis();
        // Redis keeps millisecond scores and uses (start, end]; floor(completed_at) in that range is
        // completed_at >= start + 1ms and completed_at < end + 1ms.
        if (snapshot.historyStatus() == FdsWindowSnapshot.HistoryStatus.INCOMPLETE) {
            return rebuildAtCapacity(snapshot, start, end);
        }
        List<Entry> rows = jdbc.query(SQL, ROW, snapshot.sourceAccountId(), utc(start + 1), utc(end + 1),
                maxEntries + 1);
        if (rows.size() > maxEntries) return snapshot.incomplete();
        if (rows.stream().noneMatch(row -> row.transferId() == snapshot.transferId()
                && row.completedAtMillis() == end)) return snapshot.incomplete();
        // Matching IDs alone cannot verify amounts, recipients or subwindow membership.
        var authoritative = calculator.rebuild(snapshot, rows);
        if (!authoritative.windowTransferIds().equals(snapshot.windowTransferIds())
                || authoritative.frequencyCount() != snapshot.frequencyCount()
                || authoritative.amountSum().compareTo(snapshot.amountSum()) != 0
                || authoritative.distinctRecipients() != snapshot.distinctRecipients()) {
            return authoritative;
        }
        return snapshot.historyStatus() == FdsWindowSnapshot.HistoryStatus.WARMING_UP
                ? snapshot.databaseVerified() : snapshot;
    }

    private FdsWindowSnapshot rebuildAtCapacity(FdsWindowSnapshot snapshot, long start, long end) {
        // The shared upper bound excludes end + 1ms. The current row must fall in the last millisecond.
        return jdbc.queryForObject(SUMMARY_SQL, (rs, index) -> {
            if (rs.getInt("window_size") > maxEntries || rs.getInt("current_rows") != 1) {
                return snapshot.incomplete();
            }
            return new FdsWindowSnapshot(snapshot.transferId(), snapshot.sourceAccountId(), snapshot.evaluatedAt(),
                    snapshot.observedAt(), snapshot.historyStartedAt(), FdsWindowSnapshot.HistoryStatus.DATABASE_REBUILT,
                    rs.getInt("frequency"), rs.getBigDecimal("total"), rs.getInt("recipients"),
                    snapshot.frequencyWindow(), snapshot.amountWindow(), snapshot.recipientWindow(), Set.of());
        }, snapshot.transferId(), utc(end),
                utc(end - snapshot.frequencyWindow().toMillis() + 1),
                utc(end - snapshot.amountWindow().toMillis() + 1),
                utc(end - snapshot.recipientWindow().toMillis() + 1),
                snapshot.sourceAccountId(), utc(start + 1), utc(end + 1), maxEntries + 1);
    }

    private static OffsetDateTime utc(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).atOffset(ZoneOffset.UTC);
    }
}
