package com.example.realtime.fraud.service;

import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.repository.AuditLogRepository;
import com.example.realtime.transfer.domain.*;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.dto.TransferResultResponse.ResultStatus;
import com.example.realtime.transfer.exception.TransferResultException;
import com.example.realtime.transfer.service.TransferResultService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Uses the isolated PostgreSQL/Redis fixtures of the stage-9 suite; never local Compose data. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "app.fds.aggregation.enabled=true", "spring.autoconfigure.exclude=",
        "app.fds.recovery.enabled=true", "app.fds.recovery.scan-interval=1d",
        "app.fds.rules.frequency-threshold=2", "app.fds.rules.amount-threshold=5.00",
        "app.fds.rules.recipient-threshold=2"})
class FdsRecoveryIntegrationTest extends FdsIntegrationTest {
    @Autowired FdsRecoveryCandidates candidates;
    @Autowired FdsRecoveryScheduler scheduler;
    @Autowired TransferResultService results;
    @Autowired AuditLogRepository audits;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired com.example.realtime.fraud.aggregation.RedisFdsWindowStore windows;

    @AfterEach void removeStageTenReferences() {
        jdbc.update("DELETE FROM fds_manual_recovery");
        audits.deleteAll();
    }

    @Test void fullRedisHistoryPreservesSettlementAndKnownMatchesAtDatabaseLimit() {
        // Synthetic committed history in this suite's own PostgreSQL and Redis containers.
        jdbc.update("""
                INSERT INTO account_transfer(request_id, source_account_id, target_account_id, amount,
                                             status, fds_status, fds_attempt_count, completed_at)
                SELECT gen_random_uuid(), ?, ?, 1.00, 'COMPLETED', 'COMPLETED', 1,
                       statement_timestamp() - interval '1 minute'
                FROM generate_series(1, 9999)
                """, source.getId(), target.getId());
        var cached = jdbc.query("""
                SELECT id, request_id, amount, completed_at FROM account_transfer
                WHERE source_account_id = ? ORDER BY id LIMIT 1000
                """, (rs, index) -> new TransferCompletedEvent(UUID.randomUUID(), 1, rs.getLong("id"),
                rs.getObject("request_id", UUID.class), source.getId(), target.getId(),
                rs.getBigDecimal("amount"), rs.getTimestamp("completed_at").toInstant()), source.getId());
        cached.forEach(windows::recordAndSnapshot);

        var atLimit = settleTen();
        assertThat(atLimit.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(alerts.findByTransfer_IdAndRuleCode(atLimit.getId(), "HIGH_FREQUENCY").orElseThrow().getEvidence())
                .containsEntry("observedValue", "10000").containsEntry("historyStatus", "DATABASE_REBUILT");
        assertThat(alerts.findByTransfer_IdAndRuleCode(atLimit.getId(), "HIGH_AMOUNT_SUM").orElseThrow().getEvidence())
                .containsEntry("observedValue", "10009.00");

        var overflow = settleTen();
        assertThat(overflow.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(overflow.getFdsStatus()).isEqualTo(FdsStatus.FAILED);
        assertThat(overflow.getFdsFailureReason()).isEqualTo("FDS_INSUFFICIENT_HISTORY");
        assertThat(alerts.findByTransfer_IdAndRuleCode(overflow.getId(), "HIGH_FREQUENCY")).isEmpty();
        assertThat(alerts.findByTransfer_IdAndRuleCode(overflow.getId(), "HIGH_AMOUNT_SUM").orElseThrow().getEvidence())
                .containsEntry("observedValue", "10.00").containsEntry("historyStatus", "INCOMPLETE");
        assertThat(redis.opsForZSet().zCard("fds:{" + source.getId() + "}:transfers")).isEqualTo(1000);
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("80.00");
        assertThat(accounts.findById(target.getId()).orElseThrow().getBalance()).isEqualByComparingTo("20.00");
    }

    private AccountTransfer settleTen() {
        var request = UUID.randomUUID();
        settlement.handle(new TransferCommand(request, source.getId(), target.getId(), BigDecimal.TEN));
        return transfers.findByRequestId(request).orElseThrow();
    }

    @Test void pendingCandidateScanUsesRealSqlAndExistingRedisPipeline() {
        var due = aged(45);
        var recent = completed();
        var legacy = aged(50);
        jdbc.update("UPDATE account_transfer SET fds_status='PROCESSING' WHERE id=?", legacy.getId());
        assertThat(candidates.find()).contains(due.getId()).doesNotContain(recent.getId(), legacy.getId());
        scheduler.scan();
        // Count the earlier legacy transaction in this evaluation without claiming its missing lease.
        assertThat(transfers.findById(due.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(alerts.countByTransfer_Id(due.getId())).isEqualTo(2);
        assertThat(transfers.findById(legacy.getId()).orElseThrow().getFdsStartedAt()).isNull();
        scheduler.scan();
        assertThat(transfers.findById(due.getId()).orElseThrow().getFdsAttemptCount()).isEqualTo(1);
    }

    @Test void redisWrittenThenDatabaseFailureCanRetryWithoutDuplicateWindowOrAlert() {
        var t = aged(45);
        windows.recordAndSnapshot(event(t));
        redis.opsForHash().put("fds:{" + source.getId() + "}:meta", "started",
                Long.toString(java.time.Instant.now().minusSeconds(1200).toEpochMilli()));
        doThrow(new org.springframework.dao.CannotAcquireLockException("test fault", new java.sql.SQLException("test", "55P03")))
                .when(alerts).insertIfAbsent(anyLong(), anyLong(), anyString(), anyInt(), anyString());
        assertThatThrownBy(() -> processing.recover(t.getId())).isInstanceOf(RuntimeException.class);
        assertThat(transfers.findById(t.getId()).orElseThrow().getFdsFailureReason()).isEqualTo("FDS_DB_TRANSIENT");
        assertThat(alerts.count()).isZero();
        reset(alerts);
        makeDue(t.getId());
        processing.recover(t.getId());
        assertThat(transfers.findById(t.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(redis.opsForZSet().zCard("fds:{" + source.getId() + "}:transfers")).isEqualTo(1);
        assertThat(alerts.countByTransfer_Id(t.getId())).isEqualTo(1);
    }

    @Test void uncertainOutcomeKeepsCommittedStateUntilExpiryRecovery() {
        var t = aged(45);
        var attempt = states.begin(event(t)).orElseThrow();
        states.fail(attempt, FdsFailure.FDS_OUTCOME_UNKNOWN);
        assertThat(transfers.findById(t.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
        expire(t.getId());
        assertThat(states.beginRecovery(t.getId()).orElseThrow().number()).isEqualTo(2);
    }

    @Test void retryDueAndExpiredClaimsFencePreviousAttempt() {
        var t = aged(45);
        var first = states.begin(event(t)).orElseThrow();
        states.fail(first, FdsFailure.FDS_REDIS_UNAVAILABLE);
        assertThat(candidates.find()).doesNotContain(t.getId());
        makeDue(t.getId());
        assertThat(candidates.find()).contains(t.getId());
        var second = states.beginRecovery(t.getId()).orElseThrow();
        assertThat(second.number()).isEqualTo(2);
        expire(t.getId());
        var third = states.beginRecovery(t.getId()).orElseThrow();
        assertThat(third.number()).isEqualTo(3);
        assertThatThrownBy(() -> states.finish(second, snapshot(t, 2))).isInstanceOf(IllegalStateException.class);
        states.fail(second);
        assertThat(alerts.count()).isZero();
        states.finish(third, snapshot(t, 2));
        assertThat(results.find(t.getRequestId()).fds().status()).isEqualTo(FdsStatus.COMPLETED);
    }

    @Test void exhaustedAndOldProcessingCloseWithoutRedisAndLegacyIsPreserved() {
        var t = exhausted();
        jdbc.update("UPDATE account_transfer SET fds_status='PROCESSING', fds_failure_reason=NULL WHERE id=?", t.getId());
        expire(t.getId());
        assertThat(states.beginRecovery(t.getId())).isEmpty();
        assertThat(transfers.findById(t.getId()).orElseThrow().getFdsFailureReason()).isEqualTo("FDS_LEASE_EXPIRED");
        var old = aged(301);
        assertThat(states.beginRecovery(old.getId())).isEmpty();
        assertThat(transfers.findById(old.getId()).orElseThrow().getFdsFailureReason()).isEqualTo("FDS_EVENT_TOO_OLD");
        assertThat(alerts.count()).isZero();
    }

    @Test void heldRowIsSkippedAndConcurrentRecoveryHasOneWinner() throws Exception {
        var t = aged(45);
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var holding = pool.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                transfers.findForFdsUpdate(t.getId()).orElseThrow();
                locked.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("test lock timeout"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                return true;
            }));
            try {
                assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
                assertThat(pool.submit(() -> states.beginRecovery(t.getId())).get(3, TimeUnit.SECONDS)).isEmpty();
            } finally { release.countDown(); }
            holding.get(10, TimeUnit.SECONDS);
            var start = new CountDownLatch(1);
            Callable<Boolean> claim = () -> { start.await(); return states.beginRecovery(t.getId()).isPresent(); };
            var a = pool.submit(claim);
            var b = pool.submit(claim);
            start.countDown();
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test void manualStartAndCompletionAuditAreAtomicAndLifetimeLimited() {
        var t = exhausted();
        var request = manual(t);
        var attempt = states.beginManual(request).orElseThrow();
        assertThat(states.beginManual(request)).isEmpty();
        assertThat(transfers.findById(t.getId()).orElseThrow().isFdsManualUsed()).isTrue();
        assertThat(jdbc.queryForObject("SELECT outcome FROM fds_manual_recovery WHERE transfer_id=?", String.class, t.getId()))
                .isEqualTo("PROCESSING");
        states.finish(attempt, snapshot(t, 2));
        assertThat(jdbc.queryForObject("SELECT outcome FROM fds_manual_recovery WHERE transfer_id=?", String.class, t.getId()))
                .isEqualTo("COMPLETED");
        assertThat(results.find(t.getRequestId()).fds().attemptCount()).isEqualTo(4);
        assertThat(results.find(t.getRequestId()).alertCount()).isEqualTo(3);
        assertThat(states.beginManual(request)).isEmpty();
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("100");
    }

    @Test void missingResultAuditRollsBackAlertsAndFinalStatus() {
        var t = exhausted();
        var attempt = states.beginManual(manual(t)).orElseThrow();
        // Isolated fault injection; production must never delete audit rows.
        jdbc.update("DELETE FROM fds_manual_recovery WHERE transfer_id=?", t.getId());
        assertThatThrownBy(() -> states.finish(attempt, snapshot(t, 2))).isInstanceOf(IllegalStateException.class);
        assertThat(alerts.count()).isZero();
        assertThat(transfers.findById(t.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
    }

    @Test void conflictingStartAuditRollsBackManualMarkerAndAttempt() {
        var t = exhausted();
        jdbc.update("INSERT INTO fds_manual_recovery VALUES (?, 99, 'fixture', 'REDIS_RESTORED', 'FAILED', NULL, clock_timestamp(), clock_timestamp())", t.getId());
        assertThatThrownBy(() -> states.beginManual(manual(t))).isInstanceOf(RuntimeException.class);
        var stored = transfers.findById(t.getId()).orElseThrow();
        assertThat(stored.isFdsManualUsed()).isFalse();
        assertThat(stored.getFdsAttemptCount()).isEqualTo(3);
        assertThat(stored.getFdsStatus()).isEqualTo(FdsStatus.FAILED);
    }

    @Test void expiredManualIsClosedWithAuditNotReexecuted() {
        var t = exhausted();
        var attempt = states.beginManual(manual(t)).orElseThrow();
        expire(t.getId());
        scheduler.scan();
        assertThat(transfers.findById(t.getId()).orElseThrow().getFdsAttemptCount()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT failure_code FROM fds_manual_recovery WHERE transfer_id=?", String.class, t.getId()))
                .isEqualTo("FDS_LEASE_EXPIRED");
        assertThatThrownBy(() -> states.finish(attempt, snapshot(t, 2))).isInstanceOf(IllegalStateException.class);
        assertThat(states.beginManual(manual(t))).isEmpty();
    }

    @Test void databaseQueryUsesLatestMessageFailureButCompletedTransferWins() {
        var id = UUID.randomUUID();
        assertThatThrownBy(() -> results.find(id)).isInstanceOf(TransferResultException.class);
        var a = audits.saveAndFlush(AuditLog.record(null, id, "FINAL_FAILURE", "FAILED", "ACCOUNT_NOT_FOUND", "hidden"));
        var b = audits.saveAndFlush(AuditLog.record(null, id, "FINAL_FAILURE", "FAILED", "REQUEST_CONFLICT", "hidden"));
        jdbc.update("UPDATE audit_log SET created_at=TIMESTAMPTZ '2026-01-01 00:00:00Z' WHERE id IN (?, ?)", a.getId(), b.getId());
        assertThat(results.find(id).transferStatus()).isEqualTo(ResultStatus.UNKNOWN);
        assertThat(results.find(id).messageFailure().code()).isEqualTo("REQUEST_CONFLICT");
        var t = completed();
        jdbc.update("UPDATE account_transfer SET request_id=? WHERE id=?", id, t.getId());
        assertThat(results.find(id).transferStatus()).isEqualTo(ResultStatus.COMPLETED);
        assertThat(results.find(id).messageFailure()).isNull();
    }

    @Test void resultSnapshotDoesNotMixConcurrentFdsCompletionWithAlertCount() {
        var t = completed();
        var attempt = states.begin(event(t)).orElseThrow();
        doAnswer(call -> {
            // A separate thread commits while the result reader already has its transfer snapshot.
            try (var pool = Executors.newSingleThreadExecutor()) {
                pool.submit(() -> states.finish(attempt, snapshot(t, 2))).get(10, TimeUnit.SECONDS);
            }
            // The repository method is abstract; use the same transaction-bound connection for this interleaved read.
            return jdbc.queryForObject("SELECT count(*) FROM fraud_alert WHERE transfer_id=?", Long.class, t.getId());
        }).when(alerts).countByTransfer_Id(t.getId());
        var observed = results.find(t.getRequestId());
        assertThat(observed.fds().status()).isEqualTo(FdsStatus.PROCESSING);
        assertThat(observed.alertCount()).isZero();
        reset(alerts);
        assertThat(results.find(t.getRequestId()).alertCount()).isEqualTo(3);
    }

    @Test void v3UpgradePreservesLegacyRowsAndAddsConstraints() {
        String schema = "fds_upgrade_test";
        Flyway.configure().dataSource(jdbc.getDataSource()).schemas(schema).defaultSchema(schema).target("3").load().migrate();
        jdbc.update("INSERT INTO fds_upgrade_test.account(id,account_number,balance) VALUES (1,'s',10),(2,'t',0)");
        jdbc.update("""
                INSERT INTO fds_upgrade_test.account_transfer
                (request_id,source_account_id,target_account_id,amount,status,fds_status,fds_attempt_count,completed_at)
                VALUES (?,1,2,1,'COMPLETED','PROCESSING',2,clock_timestamp())
                """, UUID.randomUUID());
        Flyway.configure().dataSource(jdbc.getDataSource()).schemas(schema).defaultSchema(schema).load().migrate();
        var row = jdbc.queryForMap("SELECT fds_status,fds_attempt_count,fds_started_at,fds_lease_until,fds_manual_used FROM fds_upgrade_test.account_transfer");
        assertThat(row).containsEntry("fds_status", "PROCESSING").containsEntry("fds_attempt_count", 2)
                .containsEntry("fds_started_at", null).containsEntry("fds_lease_until", null).containsEntry("fds_manual_used", false);
        assertThatThrownBy(() -> jdbc.update("UPDATE fds_upgrade_test.account_transfer SET fds_started_at=clock_timestamp()"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    AccountTransfer aged(int seconds) {
        var t = completed();
        jdbc.update("UPDATE account_transfer SET completed_at=clock_timestamp() - (? * interval '1 second') WHERE id=?", seconds, t.getId());
        return transfers.findById(t.getId()).orElseThrow();
    }
    AccountTransfer exhausted() {
        var t = aged(45);
        jdbc.update("""
                UPDATE account_transfer SET fds_status='FAILED',fds_attempt_count=3,fds_failure_reason='FDS_REDIS_UNAVAILABLE',
                fds_started_at=clock_timestamp()-interval '20 seconds',fds_lease_until=clock_timestamp()+interval '40 seconds'
                WHERE id=?
                """, t.getId());
        return transfers.findById(t.getId()).orElseThrow();
    }
    void makeDue(long id) {
        jdbc.update("UPDATE account_transfer SET fds_started_at=clock_timestamp()-interval '20 seconds',fds_next_retry_at=clock_timestamp()-interval '1 second' WHERE id=?", id);
    }
    void expire(long id) {
        jdbc.update("UPDATE account_transfer SET fds_started_at=clock_timestamp()-interval '61 seconds',fds_lease_until=clock_timestamp()-interval '1 second' WHERE id=?", id);
    }
    FdsManualRequest manual(AccountTransfer t) {
        return new FdsManualRequest(t.getId(), "test-operator", FdsManualRequest.Reason.REDIS_RESTORED);
    }
}
