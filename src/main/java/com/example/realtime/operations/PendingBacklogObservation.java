package com.example.realtime.operations;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import com.fasterxml.jackson.annotation.JsonInclude;

/** Read-only PENDING snapshots, not actionable candidates or retry queues. */
public final class PendingBacklogObservation {
    static final int COUNT_CAP = 1_000;
    static final String FDS_SQL = sql("account_transfer", "completed_at",
            "status = 'COMPLETED' AND fds_status = 'PENDING'");
    static final String NOTIFICATION_SQL = sql("fraud_alert", "created_at",
            "notification_status = 'PENDING'");
    static final RowMapper<Measurement> MAPPER = (rs, row) -> {
        long count = rs.getLong("bounded_count");
        return new Measurement("AVAILABLE", Math.min(count, COUNT_CAP), count > COUNT_CAP,
                rs.getObject("oldest_age_seconds", Long.class),
                rs.getObject("observed_at", OffsetDateTime.class).toInstant());
    };

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Measurement(String status, Long count, Boolean countIsLowerBound,
                              Long oldestPendingAgeSeconds, Instant observedAt) {
        static Measurement unknown() { return new Measurement("UNKNOWN", null, null, null, null); }
    }

    private final Supplier<JdbcTemplate> jdbc;

    public PendingBacklogObservation(Supplier<JdbcTemplate> jdbc) { this.jdbc = jdbc; }

    public Measurement fds() { return read(FDS_SQL); }
    public Measurement notification() { return read(NOTIFICATION_SQL); }

    private Measurement read(String sql) {
        try {
            var template = jdbc.get();
            if (template == null) return Measurement.unknown();
            var result = template.queryForObject(sql, MAPPER);
            return result == null ? Measurement.unknown() : result;
        } catch (RuntimeException failure) {
            // Never expose connection strings, SQL diagnostics or a misleading zero on failure.
            return Measurement.unknown();
        }
    }

    private static String sql(String table, String timestamp, String predicate) {
        // All identifiers/predicates are fixed above, never caller input. LIMIT bounds the
        // aggregate input, not scan/sort cost; query timeout and plan review remain necessary.
        return """
                SELECT count(*) AS bounded_count,
                       CASE WHEN min(pending_at) IS NULL THEN NULL
                            ELSE greatest(0, floor(extract(epoch FROM
                                 (statement_timestamp() - min(pending_at)))))::bigint
                       END AS oldest_age_seconds,
                       statement_timestamp() AS observed_at
                FROM (
                    SELECT %s AS pending_at FROM %s
                    WHERE %s
                    ORDER BY %s ASC NULLS LAST, id ASC
                    LIMIT %d
                ) pending
                """.formatted(timestamp, table, predicate, timestamp, COUNT_CAP + 1);
    }
}
