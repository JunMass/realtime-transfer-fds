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
    final FdsStateService service = new FdsStateService(transfers, alerts);
    final Instant time = Instant.parse("2026-09-26T00:10:00Z");
    AccountTransfer transfer;
    TransferCompletedEvent event;

    @BeforeEach void prepare() {
        var source = Account.create("source", BigDecimal.TEN);
        var target = Account.create("target", BigDecimal.ZERO);
        ReflectionTestUtils.setField(source, "id", 2L);
        ReflectionTestUtils.setField(target, "id", 3L);
        transfer = AccountTransfer.request(UUID.randomUUID(), source, target, BigDecimal.TEN);
        ReflectionTestUtils.setField(transfer, "id", 1L);
        transfer.complete();
        ReflectionTestUtils.setField(transfer, "completedAt", time);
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
        assertThatThrownBy(transfer::beginFds).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> service.begin(event)).isInstanceOf(IllegalStateException.class);
        ReflectionTestUtils.setField(transfer, "status", TransferStatus.COMPLETED);
        var attempt = service.begin(event).orElseThrow();
        assertThatThrownBy(() -> transfer.finishFds(attempt.number(), "password=secret"))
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

    FdsWindowSnapshot snapshot(boolean warmup) {
        return new FdsWindowSnapshot(1, 2, time, time, time.minusSeconds(warmup ? 0 : 600),
                warmup ? FdsWindowSnapshot.HistoryStatus.WARMING_UP : FdsWindowSnapshot.HistoryStatus.AVAILABLE,
                5, BigDecimal.TEN, 1, Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10));
    }
}
