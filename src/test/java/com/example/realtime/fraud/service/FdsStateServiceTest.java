package com.example.realtime.fraud.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.transfer.domain.*;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FdsStateServiceTest {
    final AccountTransferRepository transfers = mock(AccountTransferRepository.class);
    final FraudAlertService alerts = mock(FraudAlertService.class);
    final org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    final FdsStateService service = new FdsStateService(transfers, alerts, jdbc,
            new FdsRecoveryProperties(false, Duration.ofSeconds(30), 20, Duration.ofSeconds(30),
                    Duration.ofSeconds(60), 3, java.util.List.of(Duration.ofSeconds(30), Duration.ofSeconds(60))), Duration.ofMinutes(5));
    final Instant time = Instant.parse("2026-09-26T00:10:00Z");
    AccountTransfer transfer;
    TransferCompletedEvent event;

    @BeforeEach void prepare() {
        when(jdbc.queryForObject(eq("SELECT clock_timestamp()"), org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Instant>>any()))
                .thenReturn(time);
        var source = Account.create("source", BigDecimal.TEN);
        var target = Account.create("target", BigDecimal.ZERO);
        ReflectionTestUtils.setField(source, "id", 2L);
        ReflectionTestUtils.setField(target, "id", 3L);
        transfer = AccountTransfer.request(UUID.randomUUID(), source, target, BigDecimal.TEN);
        ReflectionTestUtils.setField(transfer, "id", 1L);
        transfer.complete(time);
        event = new TransferCompletedEvent(UUID.randomUUID(), 1, 1, transfer.getRequestId(), 2, 3,
                BigDecimal.TEN, time.minusSeconds(1));
        when(transfers.findForFdsUpdate(1L)).thenReturn(Optional.of(transfer));
    }

    @Test void claimsPendingOnlyAndUsesDatabaseTime() {
        var attempt = service.begin(event).orElseThrow();
        assertThat(attempt.event().completedAt()).isEqualTo(time);
        assertThat(attempt.number()).isEqualTo(1);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
        assertThat(service.begin(event)).isEmpty();
        assertThat(transfer.getFdsAttemptCount()).isEqualTo(1);
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
    }

    @Test void finishedEvaluationIsCompleteEvenWithNoAlerts() {
        var attempt = service.begin(event).orElseThrow();
        var snapshot = snapshot(false);
        service.finish(attempt, snapshot);
        verify(alerts).saveMatchesInCurrentTransaction(snapshot);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(transfer.getFdsFailureReason()).isNull();
        assertThat(service.begin(event)).isEmpty();
    }

    @Test void warmupPersistsMatchesButRemainsFailedWithReason() {
        var attempt = service.begin(event).orElseThrow();
        var snapshot = snapshot(true);
        service.finish(attempt, snapshot);
        verify(alerts).saveMatchesInCurrentTransaction(snapshot);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.FAILED);
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_INSUFFICIENT_HISTORY");
        assertThat(service.begin(event)).isEmpty();
    }

    @Test void databaseVerifiedShortHistoryCompletesWithoutFailureReason() {
        var attempt = service.begin(event).orElseThrow();
        var snapshot = snapshot(true).databaseVerified();
        service.finish(attempt, snapshot);
        verify(alerts).saveMatchesInCurrentTransaction(snapshot);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(transfer.getFdsFailureReason()).isNull();
    }

    @Test void failureDoesNotChangeSettlementOrReenterAutomatically() {
        var attempt = service.begin(event).orElseThrow();
        service.fail(attempt);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.FAILED);
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_PROCESSING_FAILED");
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(transfer.getSourceAccount().getBalance()).isEqualByComparingTo("10");
        assertThat(service.begin(event)).isEmpty();
    }

    @Test void lateFailureDoesNotOverwriteCommittedResult() {
        var attempt = service.begin(event).orElseThrow();
        service.finish(attempt, snapshot(false));
        service.fail(attempt);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
    }

    @Test void staleAttemptCannotSaveOrChangeState() {
        var attempt = service.begin(event).orElseThrow();
        var stale = new FdsStateService.Attempt(attempt.event(), 0);
        assertThatThrownBy(() -> service.finish(stale, snapshot(false))).isInstanceOf(IllegalStateException.class);
        service.fail(stale);
        verifyNoInteractions(alerts);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
    }

    @Test void alertFailureDoesNotMarkComplete() {
        var attempt = service.begin(event).orElseThrow();
        var snapshot = snapshot(false);
        when(alerts.saveMatchesInCurrentTransaction(snapshot)).thenThrow(new IllegalStateException("save"));
        assertThatThrownBy(() -> service.finish(attempt, snapshot)).isInstanceOf(IllegalStateException.class);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
    }

    @Test void mismatchedEventCannotClaim() {
        var wrong = new TransferCompletedEvent(event.eventId(), 1, 1, event.requestId(), 2, 3,
                new BigDecimal("99"), time);
        assertThatThrownBy(() -> service.begin(wrong)).isInstanceOf(IllegalStateException.class);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PENDING);
    }

    @Test void rejectsUncompletedTransferAndInvalidFailureCode() {
        ReflectionTestUtils.setField(transfer, "status", TransferStatus.REQUESTED);
        assertThatThrownBy(() -> transfer.beginFds(time, Duration.ofSeconds(60))).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> service.begin(event)).isInstanceOf(IllegalStateException.class);
        ReflectionTestUtils.setField(transfer, "status", TransferStatus.COMPLETED);
        var attempt = service.begin(event).orElseThrow();
        assertThatThrownBy(() -> transfer.finishFds(attempt.number(), time, "password=secret", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
    }

    @Test void transactionContractsAreDeclared() throws Exception {
        var tx = FdsStateService.class.getAnnotation(Transactional.class);
        assertThat(tx.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(tx.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(tx.timeout()).isEqualTo(10);
        assertThat(FraudAlertService.class.getMethod("saveMatchesInCurrentTransaction", FdsWindowSnapshot.class)
                .getAnnotation(Transactional.class).propagation()).isEqualTo(Propagation.MANDATORY);
    }

    @Test void expiredAttemptCannotWriteAlertsOrFailure() {
        var attempt = service.begin(event).orElseThrow();
        when(jdbc.queryForObject(eq("SELECT clock_timestamp()"), org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Instant>>any()))
                .thenReturn(time.plusSeconds(60));
        assertThatThrownBy(() -> service.finish(attempt, snapshot(false))).isInstanceOf(IllegalStateException.class);
        service.fail(attempt);
        verifyNoInteractions(alerts);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
    }

    @Test void expiryDuringAlertWriteRejectsFinalState() {
        var attempt = service.begin(event).orElseThrow();
        when(jdbc.queryForObject(eq("SELECT clock_timestamp()"), org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Instant>>any()))
                .thenReturn(time.plusSeconds(59), time.plusSeconds(60));
        assertThatThrownBy(() -> service.finish(attempt, snapshot(false))).isInstanceOf(IllegalStateException.class);
        verify(alerts).saveMatchesInCurrentTransaction(snapshot(false));
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
        // Actual rollback of the Alert write is reserved for stage-10 integration tests.
    }

    @Test void transientFailureSchedulesRetryAndUnknownOutcomePreservesProcessing() {
        var attempt = service.begin(event).orElseThrow();
        service.fail(attempt, FdsFailure.FDS_OUTCOME_UNKNOWN);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
        service.fail(attempt, FdsFailure.FDS_REDIS_UNAVAILABLE);
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_REDIS_UNAVAILABLE");
        assertThat(transfer.getFdsNextRetryAt()).isEqualTo(time.plusSeconds(30));
        service.fail(attempt, FdsFailure.FDS_DB_TRANSIENT);
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_REDIS_UNAVAILABLE");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {269, 270, 271, 281})
    void retryMustFitInsideInclusiveWindow(int seconds) {
        Instant failed = time.plusSeconds(seconds);
        when(jdbc.queryForObject(eq("SELECT clock_timestamp()"), org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Instant>>any()))
                .thenReturn(failed.minusSeconds(1), failed);
        var attempt = service.begin(event).orElseThrow();
        service.fail(attempt, FdsFailure.FDS_REDIS_UNAVAILABLE);
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_REDIS_UNAVAILABLE");
        assertThat(transfer.getFdsNextRetryAt()).isEqualTo(seconds <= 270 ? failed.plusSeconds(30) : null);
    }

    @Test void lastAttemptFailureHasNoRetryAndWarmupIsTerminal() {
        service.begin(event).orElseThrow();
        ReflectionTestUtils.setField(transfer, "fdsAttemptCount", 3);
        service.fail(new FdsStateService.Attempt(event, 3), FdsFailure.FDS_DB_TRANSIENT);
        assertThat(transfer.getFdsNextRetryAt()).isNull();
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_DB_TRANSIENT");
    }

    @Test void recoveryIsDisabledByDefaultWithoutRepositoryAccess() {
        assertThat(service.beginRecovery(1)).isEmpty();
        verify(transfers, never()).findForFdsRecovery(anyLong());
    }

    @Test void recoverySkipsLockedOrMissingAndClaimsCanonicalTransaction() {
        var recovery = new FdsStateService(transfers, alerts, jdbc,
                new FdsRecoveryProperties(true, Duration.ofSeconds(30), 20, Duration.ofSeconds(30),
                        Duration.ofSeconds(60), 3, java.util.List.of(Duration.ofSeconds(30), Duration.ofSeconds(60))),
                Duration.ofMinutes(5));
        when(transfers.findForFdsRecovery(1)).thenReturn(Optional.empty());
        assertThat(recovery.beginRecovery(1)).isEmpty();
        when(transfers.findForFdsRecovery(1)).thenReturn(Optional.of(transfer));
        assertThat(recovery.beginRecovery(1)).isEmpty();
        when(jdbc.queryForObject(eq("SELECT clock_timestamp()"), org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Instant>>any()))
                .thenReturn(time.plusSeconds(30));
        var attempt = recovery.beginRecovery(1).orElseThrow();
        assertThat(attempt.event().requestId()).isEqualTo(transfer.getRequestId());
        assertThat(attempt.event().completedAt()).isEqualTo(time);
        assertThat(attempt.number()).isEqualTo(1);
        assertThat(recovery.beginRecovery(1)).isEmpty();
        verifyNoInteractions(alerts);
    }

    @Test void oldListenerEventIsClosedWithoutProcessing() {
        when(jdbc.queryForObject(eq("SELECT clock_timestamp()"), org.mockito.ArgumentMatchers.<org.springframework.jdbc.core.RowMapper<Instant>>any()))
                .thenReturn(time.plusSeconds(301));
        assertThat(service.begin(event)).isEmpty();
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_EVENT_TOO_OLD");
        assertThat(transfer.getFdsAttemptCount()).isZero();
        verifyNoInteractions(alerts);
    }

    @Test void manualClaimRecordsStartAndFailureWithoutAutomaticRetry() {
        when(jdbc.update(contains("INSERT INTO fds_manual_recovery"), anyLong(), anyInt(), anyString(), anyString(), any(java.sql.Timestamp.class))).thenReturn(1);
        when(jdbc.update(contains("UPDATE fds_manual_recovery"), anyString(), anyString(), anyLong(), anyInt())).thenReturn(1);
        var initial = service.begin(event).orElseThrow();
        ReflectionTestUtils.setField(transfer, "fdsAttemptCount", 3);
        service.fail(new FdsStateService.Attempt(initial.event(), 3), FdsFailure.FDS_REDIS_UNAVAILABLE);
        var manual = service.beginManual(new FdsManualRequest(1, "operator", FdsManualRequest.Reason.REDIS_RESTORED)).orElseThrow();
        assertThat(manual.number()).isEqualTo(4);
        assertThat(transfer.isFdsManualUsed()).isTrue();
        service.fail(manual, FdsFailure.FDS_REDIS_UNAVAILABLE);
        assertThat(transfer.getFdsNextRetryAt()).isNull();
        verify(jdbc).update(contains("INSERT INTO fds_manual_recovery"), eq(1L), eq(4), eq("operator"), eq("REDIS_RESTORED"), any(java.sql.Timestamp.class));
        verify(jdbc).update(contains("UPDATE fds_manual_recovery"), eq("FAILED"), eq("FDS_REDIS_UNAVAILABLE"), eq(1L), eq(4));
        assertThat(service.beginManual(new FdsManualRequest(1, "operator", FdsManualRequest.Reason.REDIS_RESTORED))).isEmpty();
    }

    FdsWindowSnapshot snapshot(boolean warmup) {
        return new FdsWindowSnapshot(1, 2, time, time, time.minusSeconds(warmup ? 0 : 600),
                warmup ? FdsWindowSnapshot.HistoryStatus.WARMING_UP : FdsWindowSnapshot.HistoryStatus.AVAILABLE,
                5, BigDecimal.TEN, 1, Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10),
                java.util.Set.of(1L));
    }
}
