package com.example.realtime.operations;

import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;
import javax.sql.DataSource;
import java.nio.file.*;
import static org.assertj.core.api.Assertions.*;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.application.name=stage12-backlog-test", "spring.config.import=",
        "app.kafka.consumer.transfer-command.enabled=false", "app.fds.aggregation.enabled=false",
        "app.notification.enabled=false", "app.notification.dispatch.enabled=false"})
class PendingBacklogIntegrationTest {
    @Autowired DataSource source;
    @Autowired PostgreSQLContainer postgres;
    JdbcTemplate setup;
    PendingBacklogObservation observation;

    @BeforeEach void isolatedFixture() throws Exception {
        try (var connection = source.getConnection()) {
            assertThat(connection.getMetaData().getURL().equals(postgres.getJdbcUrl())).isTrue();
        }
        setup = new JdbcTemplate(source);
        setup.setQueryTimeout(30);
        // Unique test application context owns this disposable database; never a supplied URL.
        setup.execute("TRUNCATE account RESTART IDENTITY CASCADE");
        setup.update("INSERT INTO account(id,account_number,balance) VALUES (1,'s12-source',100000),(2,'s12-target',100000)");
        var query = new JdbcTemplate(source);
        query.setQueryTimeout(2);
        observation = new PendingBacklogObservation(() -> query);
    }

    @ParameterizedTest @ValueSource(ints = {0, 1, 1000, 1001})
    void realPostgresCountsOldestAndCap(int count) {
        seed(count, 0, "PENDING");
        setup.update("""
                INSERT INTO fraud_alert(transfer_id,account_id,rule_code,risk_score,evidence,status,notification_status,created_at)
                SELECT id,1,'HIGH_FREQUENCY',40,'{}','OPEN','PENDING',statement_timestamp()-interval '30 seconds'
                FROM account_transfer
                """);
        for (var value : new PendingBacklogObservation.Measurement[]{observation.fds(), observation.notification()}) {
            assertThat(value.status()).isEqualTo("AVAILABLE");
            assertThat(value.count()).isEqualTo(Math.min(count, 1000));
            assertThat(value.countIsLowerBound()).isEqualTo(count > 1000);
            assertThat(value.observedAt()).isNotNull();
            if (count == 0) assertThat(value.oldestPendingAgeSeconds()).isNull();
            else assertThat(value.oldestPendingAgeSeconds()).isBetween(29L, 60L);
        }
        assertThat(setup.queryForObject("SELECT count(*) FROM account_transfer", Integer.class)).isEqualTo(count);
    }

    @Test void excludesOtherStatesAndNonCompletedTransfers() {
        seed(1, 0, "PENDING"); seed(1, 1, "FAILED"); seed(1, 2, "PROCESSING"); seed(1, 3, "COMPLETED");
        setup.update("UPDATE account_transfer SET status='REQUESTED' WHERE fds_status='PENDING'");
        assertThat(observation.fds().count()).isZero();
        setup.update("""
                INSERT INTO fraud_alert(transfer_id,account_id,rule_code,risk_score,evidence,status,notification_status)
                SELECT id,1,'HIGH_FREQUENCY',40,'{}','OPEN','FAILED' FROM account_transfer
                """);
        assertThat(observation.notification().count()).isZero();
    }

    @Test void realSqlTimeoutIsUnknownAndIndependentQueryAndRecoveryStillWork() throws Exception {
        seed(1, 0, "PENDING");
        try (var connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try (var lock = connection.createStatement()) { lock.execute("LOCK TABLE account_transfer IN ACCESS EXCLUSIVE MODE"); }
            try {
                long begin = System.nanoTime();
                assertThat(observation.fds().status()).isEqualTo("UNKNOWN");
                assertThat((System.nanoTime() - begin) / 1_000_000_000.0).isBetween(1.5, 10.0);
                assertThat(observation.notification().status()).isEqualTo("AVAILABLE");
            } finally { connection.rollback(); }
        }
        assertThat(observation.fds().count()).isEqualTo(1);
    }

    @Test void recordsActualPlansWithHundredThousandBackgroundRows() throws Exception {
        seed(100000, 0, "COMPLETED");
        seed(1001, 100000, "PENDING");
        setup.update("""
                INSERT INTO fraud_alert(transfer_id,account_id,rule_code,risk_score,evidence,status,notification_status)
                SELECT id,1,'HIGH_FREQUENCY',40,'{}','OPEN',CASE WHEN fds_status='PENDING' THEN 'PENDING' ELSE 'SENT' END
                FROM account_transfer
                """);
        setup.execute("ANALYZE account_transfer"); setup.execute("ANALYZE fraud_alert");
        // V8: only rows with FDS work left are in this partial index, so finished history is not read.
        assertThat(String.join("\n", setup.queryForList("EXPLAIN " + PendingBacklogObservation.FDS_SQL, String.class)))
                .contains("idx_account_transfer_fds_unfinished").doesNotContain("Seq Scan");
        var directory = Path.of("build", "stage12-evidence");
        Files.createDirectories(directory);
        Files.write(directory.resolve("pending-query-plans.txt"), java.util.List.of(
                "FDS: 100000 completed background + 1001 pending",
                String.join("\n", setup.queryForList("EXPLAIN (ANALYZE, BUFFERS) " + PendingBacklogObservation.FDS_SQL, String.class)),
                "Notification: 100000 sent background + 1001 pending",
                String.join("\n", setup.queryForList("EXPLAIN (ANALYZE, BUFFERS) " + PendingBacklogObservation.NOTIFICATION_SQL, String.class))));
        assertThat(observation.fds().countIsLowerBound()).isTrue();
        assertThat(observation.notification().countIsLowerBound()).isTrue();
    }

    private void seed(int count, int offset, String state) {
        setup.update("""
                INSERT INTO account_transfer(request_id,source_account_id,target_account_id,amount,status,fds_status,completed_at)
                SELECT md5('s12-' || g::text)::uuid,1,2,1,'COMPLETED',?,statement_timestamp()-interval '30 seconds'
                FROM generate_series(?, ?) g
                """, state, offset + 1, offset + count);
    }
}
