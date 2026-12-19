package com.example.realtime.audit.service;

import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.exception.AuditRecordConflictException;
import com.example.realtime.audit.repository.AuditLogRepository;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.domain.AccountTransfer;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class AuditLogServiceIntegrationTest {

    private static final String TOPIC_ID = "Zn5tlfAjmGDui5eJn-Eb2g";
    private static final String RECREATED_TOPIC_ID = "jZaovnNFmWr-jsXfRYg8Ig";

    @Autowired private AuditLogService service;
    @Autowired private AuditLogRepository repository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private DataSource dataSource;
    @Autowired private EntityManager entityManager;

    @BeforeEach
    @AfterEach
    void cleanAuditRecords() {
        repository.deleteAll();
    }

    @Test
    void storesAndFindsMessageWithoutBusinessReferences() {
        assertThat(service.findMessage("settlement", "transfer-command", TOPIC_ID, 0, 42L, "FINAL_FAILURE"))
                .isEmpty();
        AuditLog saved = service.saveMessage(message("FINAL_FAILURE", "BAD_MESSAGE", 1));
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getRequestId()).isNull();
        assertThat(saved.getTransfer()).isNull();
        assertThat(service.findMessage("settlement", "transfer-command", TOPIC_ID, 0, 42L, "FINAL_FAILURE"))
                .get().extracting(AuditLog::getId).isEqualTo(saved.getId());
        assertThat(service.findMessage("other-group", "transfer-command", TOPIC_ID, 0, 42L, "FINAL_FAILURE"))
                .isEmpty();
    }

    @Test
    void duplicateKeepsTheOriginalIdAndTimestamp() {
        AuditLog first = service.saveMessage(message("FINAL_FAILURE", "BAD_MESSAGE", 1));
        AuditLog duplicate = service.saveMessage(message("FINAL_FAILURE", "BAD_MESSAGE", 1));
        assertThat(duplicate.getId()).isEqualTo(first.getId());
        assertThat(duplicate.getCreatedAt()).isEqualTo(first.getCreatedAt());
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void allowsFailureAndDltConfirmationForTheSameMessageAndRepeatedRequestId() {
        UUID requestId = UUID.randomUUID();
        service.saveMessage(AuditLog.recordMessage(null, requestId, "FINAL_FAILURE", "FAILED",
                "BAD_MESSAGE", "Safe summary", "settlement", "transfer-command", TOPIC_ID, 0, 42L, 1));
        service.saveMessage(AuditLog.recordMessage(null, requestId, "DLT_PUBLISHED", "SENT",
                null, null, "settlement", "transfer-command", TOPIC_ID, 0, 42L, 1));
        service.saveMessage(AuditLog.recordMessage(null, requestId, "FINAL_FAILURE", "FAILED",
                "BAD_MESSAGE", "Safe summary", "settlement", "transfer-command", TOPIC_ID, 0, 43L, 1));
        assertThat(repository.count()).isEqualTo(3);
        assertThat(service.findMessage("settlement", "transfer-command", TOPIC_ID, 0, 42L, "DLT_PUBLISHED"))
                .get().extracting(AuditLog::getProcessingStatus).isEqualTo("SENT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"requestId", "status", "code", "summary", "attempts"})
    void rejectsConflictingDecisionWithoutOverwriting(String field) {
        AuditLog original = service.saveMessage(message("FINAL_FAILURE", "BAD_MESSAGE", 1));
        AuditLog conflict = AuditLog.recordMessage(null,
                field.equals("requestId") ? UUID.randomUUID() : null,
                "FINAL_FAILURE", field.equals("status") ? "OTHER" : "FAILED",
                field.equals("code") ? "OTHER_CODE" : "BAD_MESSAGE",
                field.equals("summary") ? "Different summary" : "Safe summary",
                "settlement", "transfer-command", TOPIC_ID, 0, 42L, field.equals("attempts") ? 2 : 1);
        assertThatThrownBy(() -> service.saveMessage(conflict))
                .isInstanceOf(AuditRecordConflictException.class);
        AuditLog stored = repository.findById(original.getId()).orElseThrow();
        assertThat(stored.getErrorCode()).isEqualTo("BAD_MESSAGE");
        assertThat(stored.getProcessingStatus()).isEqualTo("FAILED");
        assertThat(stored.getErrorMessage()).isEqualTo("Safe summary");
        assertThat(stored.getRequestId()).isNull();
        assertThat(stored.getAttemptCount()).isEqualTo(1);
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void auditCommitSurvivesOuterTransactionRollback() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.update("insert into audit_log(event_type, processing_status) values ('OUTER', 'FAILED')");
            service.saveMessage(message("FINAL_FAILURE", "BAD_MESSAGE", 1));
            status.setRollbackOnly();
        });
        assertThat(repository.count()).isEqualTo(1);
        assertThat(service.findMessage("settlement", "transfer-command", TOPIC_ID, 0, 42L, "FINAL_FAILURE"))
                .isPresent();
    }

    @Test
    void foreignKeyFailureRollsBackAndIsNotMistakenForADuplicate() {
        AccountTransfer missing = entityManager.getReference(AccountTransfer.class, Long.MAX_VALUE);
        AuditLog invalid = AuditLog.recordMessage(missing, null, "FINAL_FAILURE", "FAILED", null, null,
                "settlement", "transfer-command", TOPIC_ID, 0, 42L, 1);
        assertThatThrownBy(() -> service.saveMessage(invalid))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(repository.count()).isZero();
        assertThat(service.saveMessage(message("FINAL_FAILURE", "BAD_MESSAGE", 1)).getId()).isNotNull();
    }

    @Test
    void rejectsLegacyRecordOnTheMessageSavingPath() {
        assertThatThrownBy(() -> service.saveMessage(
                AuditLog.record(null, null, "LEGACY", "FAILED", null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void concurrentInsertWaitsForWinnerThenReturnsOrRejectsItsDecision(boolean conflicting) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        CountDownLatch inserted = new CountDownLatch(1);
        CountDownLatch commitWinner = new CountDownLatch(1);
        AtomicInteger winnerPid = new AtomicInteger();
        try {
            var winner = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                winnerPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                repository.insertMessageIfAbsent(message("FINAL_FAILURE", "BAD_MESSAGE", 1));
                inserted.countDown();
                try {
                    if (!commitWinner.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Test winner release timed out");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                return null;
            }));
            assertThat(inserted.await(5, TimeUnit.SECONDS)).isTrue();
            var contender = executor.submit(() -> {
                try {
                    return service.saveMessage(message("FINAL_FAILURE", conflicting ? "OTHER" : "BAD_MESSAGE", 1));
                } catch (AuditRecordConflictException exception) {
                    return exception;
                }
            });
            await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                    assertThat(jdbc.queryForObject("""
                            select count(*) from pg_stat_activity
                            where ? = any(pg_blocking_pids(pid))
                            """, Integer.class, winnerPid.get())).isGreaterThan(0));
            commitWinner.countDown();
            winner.get(5, TimeUnit.SECONDS);
            Object outcome = contender.get(5, TimeUnit.SECONDS);
            if (conflicting) {
                assertThat(outcome).isInstanceOf(AuditRecordConflictException.class);
            } else {
                assertThat(outcome).isInstanceOf(AuditLog.class);
                assertThat(((AuditLog) outcome).getId()).isEqualTo(repository.findAll().getFirst().getId());
            }
            assertThat(repository.count()).isEqualTo(1);
            assertThat(repository.findAll().getFirst().getErrorCode()).isEqualTo("BAD_MESSAGE");
        } finally {
            commitWinner.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void v2PreservesExistingV1Rows() {
        // Isolated schema in the disposable Testcontainer, never the local development database.
        String schema = "audit_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                .target("1").load().migrate();
        jdbc.update("insert into " + schema + ".audit_log(event_type, processing_status) values ('LEGACY', 'FAILED')");
        Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
        assertThat(jdbc.queryForObject("select count(*) from " + schema
                + ".audit_log where event_type='LEGACY' and consumer_group is null and source_topic is null"
                + " and source_partition is null and source_offset is null and attempt_count is null", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void databaseRejectsPartialMetadataAndNegativeOffset() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into audit_log(event_type, processing_status, consumer_group)
                values ('FINAL_FAILURE', 'FAILED', 'settlement')
                """)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                insert into audit_log(event_type, processing_status, consumer_group, source_topic,
                    source_topic_id, source_partition, source_offset, attempt_count)
                values ('FINAL_FAILURE', 'FAILED', 'settlement', 'transfer-command', ?, 0, -1, 1)
                """, TOPIC_ID)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "short", "Zn5tlfAjmGDui5eJn+Eb2g"})
    void databaseRequiresAKafkaTopicIdOnMessageAudits(String topicId) {
        assertThatThrownBy(() -> jdbc.update("""
                insert into audit_log(event_type, processing_status, consumer_group, source_topic,
                    source_partition, source_offset, attempt_count)
                values ('FINAL_FAILURE', 'FAILED', 'settlement', 'transfer-command', 0, 42, 1)
                """)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                insert into audit_log(event_type, processing_status, consumer_group, source_topic,
                    source_topic_id, source_partition, source_offset, attempt_count)
                values ('FINAL_FAILURE', 'FAILED', 'settlement', 'transfer-command', ?, 0, 42, 1)
                """, topicId)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                insert into audit_log(event_type, processing_status, source_topic_id) values ('OTHER', 'FAILED', ?)
                """, TOPIC_ID)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(repository.count()).isZero();
    }

    @Test
    void recreatedTopicKeepsItsOwnAuditsForTheSameCoordinates() {
        AuditLog old = service.saveMessage(message("FINAL_FAILURE", "BAD_MESSAGE", 1));
        AuditLog recreated = service.saveMessage(AuditLog.recordMessage(null, null, "FINAL_FAILURE", "FAILED",
                "OTHER_CODE", "Safe summary", "settlement", "transfer-command", RECREATED_TOPIC_ID, 0, 42L, 1));
        assertThat(recreated.getId()).isNotEqualTo(old.getId());
        assertThat(service.findMessage("settlement", "transfer-command", TOPIC_ID, 0, 42L, "FINAL_FAILURE"))
                .get().extracting(AuditLog::getErrorCode).isEqualTo("BAD_MESSAGE");
        assertThat(service.findMessage("settlement", "transfer-command", RECREATED_TOPIC_ID, 0, 42L, "FINAL_FAILURE"))
                .get().extracting(AuditLog::getErrorCode).isEqualTo("OTHER_CODE");
        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void v7GivesOldMessageAuditsTheReservedTopicIdAndLeavesOtherRowsAlone() {
        // Isolated schema in the disposable Testcontainer, never the local development database.
        String schema = "audit_v7_" + UUID.randomUUID().toString().replace("-", "");
        Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                .target("6").load().migrate();
        jdbc.update("insert into " + schema + ".audit_log(event_type, processing_status) values ('LEGACY', 'FAILED')");
        jdbc.update("insert into " + schema + ".audit_log(event_type, processing_status, consumer_group, source_topic,"
                + " source_partition, source_offset, attempt_count)"
                + " values ('FINAL_FAILURE', 'FAILED', 'settlement', 'transfer-command', 0, 42, 1)");
        Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
        assertThat(jdbc.queryForObject("select source_topic_id from " + schema
                + ".audit_log where event_type='FINAL_FAILURE'", String.class)).isEqualTo("AAAAAAAAAAAAAAAAAAAAAA");
        assertThat(jdbc.queryForObject("select count(*) from " + schema
                + ".audit_log where event_type='LEGACY' and source_topic_id is null", Integer.class)).isEqualTo(1);
        // A message from the live topic at the same coordinates is a different message.
        jdbc.update("insert into " + schema + ".audit_log(event_type, processing_status, consumer_group, source_topic,"
                + " source_topic_id, source_partition, source_offset, attempt_count)"
                + " values ('FINAL_FAILURE', 'FAILED', 'settlement', 'transfer-command', ?, 0, 42, 1)", TOPIC_ID);
        assertThat(jdbc.queryForObject("select count(*) from " + schema
                + ".audit_log where source_offset = 42", Integer.class)).isEqualTo(2);
    }

    private AuditLog message(String event, String code, int attempts) {
        return AuditLog.recordMessage(null, null, event, "FAILED", code, "Safe summary",
                "settlement", "transfer-command", TOPIC_ID, 0, 42L, attempts);
    }
}
