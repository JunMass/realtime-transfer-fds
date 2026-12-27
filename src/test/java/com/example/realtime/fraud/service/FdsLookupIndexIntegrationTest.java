package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.domain.FdsFailure;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V8 indexes against the real FDS statements: the planner picks them on its own over 50,000 finished
 * transfers, and the statements still return the same rows. Plans are checked, not timings.
 */
@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.application.name=fds-index-test", "spring.config.import=",
        "app.kafka.consumer.transfer-command.enabled=false", "app.fds.aggregation.enabled=false",
        "app.notification.enabled=false", "app.notification.dispatch.enabled=false"})
class FdsLookupIndexIntegrationTest {

    private static final OffsetDateTime WINDOW_END = OffsetDateTime.of(2026, 11, 1, 12, 10, 0, 0, ZoneOffset.UTC);

    @Autowired DataSource source;
    @Autowired PostgreSQLContainer postgres;
    JdbcTemplate jdbc;

    @BeforeEach
    void finishedHistoryWithAFewUnfinishedRows() throws Exception {
        try (var connection = source.getConnection()) {
            assertThat(connection.getMetaData().getURL()).isEqualTo(postgres.getJdbcUrl());
        }
        jdbc = new JdbcTemplate(source);
        jdbc.setQueryTimeout(60);
        // This test context owns the disposable database.
        jdbc.execute("TRUNCATE account RESTART IDENTITY CASCADE");
        jdbc.update("INSERT INTO account(id, account_number, balance) VALUES (1, 'busy', 1), (2, 'quiet', 1), (3, 'target', 1)");
        // 50,000 finished transfers, one every 10 seconds back from WINDOW_END; account 1 sends 9 of every 10.
        jdbc.update("""
                INSERT INTO account_transfer(request_id, source_account_id, target_account_id, amount, status,
                                             fds_status, fds_attempt_count, completed_at)
                SELECT md5('idx-' || g)::uuid, CASE WHEN g % 10 = 0 THEN 2 ELSE 1 END, 3, 1, 'COMPLETED',
                       'COMPLETED', 1, ? - g * interval '10 seconds'
                FROM generate_series(0, 49999) g
                """, WINDOW_END);
        // Finished failures with no retry time stay out of the recovery index.
        jdbc.update("""
                UPDATE account_transfer
                SET fds_status = 'FAILED', fds_failure_reason = 'FDS_ATTEMPTS_EXHAUSTED', fds_attempt_count = 3,
                    fds_started_at = completed_at + interval '1 second',
                    fds_lease_until = completed_at + interval '61 second'
                WHERE id % 100 = 7
                """);
        jdbc.execute("ANALYZE account_transfer");
    }

    @Test
    void v8ReplacesTheTwoFdsIndexes() {
        List<String> definitions = jdbc.queryForList(
                "SELECT indexdef FROM pg_indexes WHERE tablename = 'account_transfer' ORDER BY indexname", String.class);
        List<String> names = jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE tablename = 'account_transfer'", String.class);

        assertThat(names).contains("idx_account_transfer_source_completed_at", "idx_account_transfer_fds_unfinished")
                .doesNotContain("idx_account_transfer_source_account", "idx_account_transfer_fds_recovery");
        assertThat(definitions).anySatisfy(definition -> assertThat(definition)
                .contains("idx_account_transfer_fds_unfinished", "(completed_at, id)", "WHERE", "fds_next_retry_at"));
    }

    @Test
    void recoveryScanReadsTheUnfinishedIndexAndFindsTheSameRows() {
        long pending = unfinished("fds_status = 'PENDING', completed_at = statement_timestamp() - interval '1 hour'", 101);
        long recent = unfinished("fds_status = 'PENDING', completed_at = statement_timestamp()", 102);
        long retryDue = unfinished("""
                fds_status = 'FAILED', fds_failure_reason = 'FDS_REDIS_UNAVAILABLE', fds_attempt_count = 1,
                completed_at = statement_timestamp() - interval '2 hours',
                fds_started_at = statement_timestamp() - interval '2 hours',
                fds_lease_until = statement_timestamp() - interval '119 minutes',
                fds_next_retry_at = statement_timestamp() - interval '1 minute'
                """, 103);
        long retryLater = unfinished("""
                fds_status = 'FAILED', fds_failure_reason = 'FDS_DB_TRANSIENT', fds_attempt_count = 1,
                completed_at = statement_timestamp() - interval '3 hours',
                fds_started_at = statement_timestamp() - interval '3 hours',
                fds_lease_until = statement_timestamp() - interval '179 minutes',
                fds_next_retry_at = statement_timestamp() + interval '1 hour'
                """, 104);
        long leaseExpired = unfinished("""
                fds_status = 'PROCESSING', completed_at = statement_timestamp() - interval '30 minutes',
                fds_started_at = statement_timestamp() - interval '10 minutes',
                fds_lease_until = statement_timestamp() - interval '5 minutes'
                """, 105);
        jdbc.execute("ANALYZE account_transfer");
        Object[] arguments = {30_000L, FdsFailure.FDS_REDIS_UNAVAILABLE.name(), FdsFailure.FDS_DB_TRANSIENT.name(), 20};

        String plan = explain(FdsRecoveryCandidates.SQL, arguments);
        List<Long> found = jdbc.queryForList(FdsRecoveryCandidates.SQL, Long.class, arguments);

        assertThat(plan).contains("idx_account_transfer_fds_unfinished").doesNotContain("Seq Scan");
        // Oldest completed_at first; the recent PENDING row and the retry that is not due yet are left out.
        assertThat(found).containsExactly(retryDue, pending, leaseExpired).doesNotContain(recent, retryLater);
    }

    @Test
    void historyCheckReadsOnlyTheWindowOfTheBusyAccount() {
        Object[] arguments = {1L, WINDOW_END.minusMinutes(10).plusNanos(1_000_000), WINDOW_END.plusNanos(1_000_000), 1001};

        String summaryPlan = explain(FdsHistoryVerifier.SUMMARY_SQL, 1L, WINDOW_END,
                WINDOW_END.minusMinutes(5), WINDOW_END.minusMinutes(10), WINDOW_END.minusMinutes(10),
                arguments[0], arguments[1], arguments[2], 10001);
        assertThat(summaryPlan).contains("idx_account_transfer_source_completed_at", "Limit", "Aggregate")
                .doesNotContain("Seq Scan");

        String plan = explain(FdsHistoryVerifier.SQL, arguments);
        List<Long> found = jdbc.query(FdsHistoryVerifier.SQL, FdsHistoryVerifier.ROW, arguments).stream()
                .map(row -> row.transferId()).toList();

        assertThat(plan).contains("idx_account_transfer_source_completed_at").doesNotContain("Seq Scan");
        assertThat(plan).containsPattern("Index Cond: .*completed_at >=");
        // 10 minutes hold 60 transfers, account 1 sends 9 of every 10: g = 0..59 without the multiples of 10.
        assertThat(found).hasSize(54);
        assertThat(found).containsExactlyInAnyOrderElementsOf(jdbc.queryForList("""
                SELECT id FROM account_transfer
                WHERE source_account_id = 1 AND completed_at > ? - interval '10 minutes' AND completed_at <= ?
                ORDER BY id
                """, Long.class, WINDOW_END, WINDOW_END));
    }

    @Test
    void saturatedSummaryMatchesRowRebuildAndHonoursSubmillisecondBoundaries() {
        jdbc.update("INSERT INTO account(id, account_number, balance) VALUES (4, 'saturated', 1)");
        jdbc.update("""
                INSERT INTO account_transfer(request_id, source_account_id, target_account_id, amount, status,
                                             fds_status, fds_attempt_count, completed_at)
                SELECT gen_random_uuid(), 4, recipient, amount, 'COMPLETED', 'COMPLETED', 1,
                       ?::timestamptz + delta * interval '1 microsecond'
                FROM (VALUES
                    (1,  8.00, -599999001),  -- floor to -10m, outside all windows
                    (3,  0.01, -599999000),  -- amount only
                    (2,  2.02, -299999001),  -- outside frequency, inside recipient
                    (1,  3.03, -299999000),
                    (1,  4.04,        999),  -- current, same millisecond
                    (3, 16.00,       1000)   -- future
                ) AS sample(recipient, amount, delta)
                """, WINDOW_END);
        long current = jdbc.queryForObject(
                "SELECT id FROM account_transfer WHERE source_account_id=4 AND amount=4.04", Long.class);
        var end = WINDOW_END.toInstant();
        var sample = new FdsWindowSnapshot(current, 4, end, end, end, FdsWindowSnapshot.HistoryStatus.WARMING_UP,
                1, new BigDecimal("4.04"), 1, Duration.ofMinutes(5), Duration.ofMinutes(10),
                Duration.ofMinutes(7), Set.of(current));
        var verifier = new FdsHistoryVerifier(jdbc, 4);
        var summary = verifier.verify(sample.incomplete());
        assertThat(summary.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.DATABASE_REBUILT);
        assertThat(summary.frequencyCount()).isEqualTo(2);
        assertThat(summary.amountSum()).isEqualByComparingTo("9.10");
        assertThat(summary.distinctRecipients()).isEqualTo(2);
        assertThat(summary.windowTransferIds()).isEmpty();
        assertThat(summary).usingRecursiveComparison().ignoringFields("windowTransferIds")
                .isEqualTo(verifier.verify(sample));

        // The extra row must be detected before aggregation, even if the current row is in the limit.
        assertThat(new FdsHistoryVerifier(jdbc, 3).verify(sample.incomplete())).isEqualTo(sample.incomplete());
        jdbc.update("UPDATE account_transfer SET completed_at = ? WHERE id = ?", WINDOW_END.minusSeconds(1), current);
        assertThat(verifier.verify(sample.incomplete())).isEqualTo(sample.incomplete());
        jdbc.update("UPDATE account_transfer SET completed_at = ? WHERE id = ?", WINDOW_END.plusSeconds(1), current);
        assertThat(verifier.verify(sample.incomplete())).isEqualTo(sample.incomplete());
    }

    private long unfinished(String assignments, long id) {
        jdbc.update("UPDATE account_transfer SET fds_failure_reason = NULL, fds_started_at = NULL, fds_lease_until = NULL, "
                + "fds_next_retry_at = NULL WHERE id = ?", id);
        jdbc.update("UPDATE account_transfer SET " + assignments + " WHERE id = ?", id);
        return id;
    }

    private String explain(String sql, Object... arguments) {
        return String.join("\n", jdbc.queryForList("EXPLAIN " + sql, String.class, arguments));
    }
}
