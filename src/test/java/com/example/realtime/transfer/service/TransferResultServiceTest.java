package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.repository.AuditLogRepository;
import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.transfer.domain.*;
import com.example.realtime.transfer.dto.TransferResultResponse.ResultStatus;
import com.example.realtime.transfer.exception.TransferResultException;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransferResultServiceTest {
    final UUID id = UUID.randomUUID();
    final AccountTransferRepository transfers = mock(AccountTransferRepository.class);
    final AuditLogRepository audits = mock(AuditLogRepository.class);
    final FraudAlertRepository alerts = mock(FraudAlertRepository.class);
    final TransferResultService service = new TransferResultService(transfers, audits, alerts);

    @ParameterizedTest @EnumSource(FdsStatus.class)
    void completedTransferWinsAndFdsDoesNotChangeTransferResult(FdsStatus status) {
        var t = completed();
        ReflectionTestUtils.setField(t, "fdsStatus", status);
        when(transfers.findByRequestId(id)).thenReturn(Optional.of(t));
        when(alerts.countByTransfer_Id(1L)).thenReturn(2L);
        var result = service.find(id);
        assertThat(result.transferStatus()).isEqualTo(ResultStatus.COMPLETED);
        assertThat(result.transferId()).isEqualTo(1L);
        assertThat(result.fds().status()).isEqualTo(status);
        assertThat(result.alertCount()).isEqualTo(2L);
        assertThat(result.messageFailure()).isNull();
        verifyNoInteractions(audits);
        verify(transfers).findByRequestId(id);
        verifyNoMoreInteractions(transfers);
    }

    @Test void returnsOnlySafeFdsCodeAndRetryMetadata() {
        var t = completed();
        var now = java.time.Instant.now();
        t.beginFds(now, java.time.Duration.ofSeconds(60));
        t.finishFds(1, now, "FDS_REDIS_UNAVAILABLE", now.plusSeconds(30));
        when(transfers.findByRequestId(id)).thenReturn(Optional.of(t));
        var result = service.find(id);
        assertThat(result.fds().failureCode()).isEqualTo("FDS_REDIS_UNAVAILABLE");
        assertThat(result.fds().nextRetryAt()).isEqualTo(now.plusSeconds(30));
        assertThat(result.fds().attemptCount()).isEqualTo(1);
        ReflectionTestUtils.setField(t, "fdsFailureReason", "secret URL");
        assertThat(service.find(id).fds().failureCode()).isEqualTo("FDS_PROCESSING_FAILED");
    }

    @Test void messageFailureWithoutTransferIsUnknownNotFailed() {
        when(audits.findFirstByRequestIdAndEventTypeAndProcessingStatusOrderByCreatedAtDescIdDesc(id, "FINAL_FAILURE", "FAILED"))
                .thenReturn(Optional.of(AuditLog.record(null, id, "FINAL_FAILURE", "FAILED", "INSUFFICIENT_BALANCE", "secret")));
        var result = service.find(id);
        assertThat(result.transferStatus()).isEqualTo(ResultStatus.UNKNOWN);
        assertThat(result.transferId()).isNull();
        assertThat(result.fds()).isNull();
        assertThat(result.alertCount()).isNull();
        assertThat(result.messageFailure().scope()).isEqualTo("MESSAGE");
        assertThat(result.messageFailure().code()).isEqualTo("INSUFFICIENT_BALANCE");
        verifyNoInteractions(alerts);
    }

    @Test void unknownAuditCodeIsNotLeaked() {
        when(audits.findFirstByRequestIdAndEventTypeAndProcessingStatusOrderByCreatedAtDescIdDesc(id, "FINAL_FAILURE", "FAILED"))
                .thenReturn(Optional.of(AuditLog.record(null, id, "FINAL_FAILURE", "FAILED", "secret URL", "secret")));
        assertThat(service.find(id).messageFailure().code()).isEqualTo("MESSAGE_PROCESSING_FAILED");
    }

    @Test void missingResultIsNotAvailable() {
        assertThatThrownBy(() -> service.find(id)).isInstanceOfSatisfying(TransferResultException.class,
                failure -> assertThat(failure.kind()).isEqualTo(TransferResultException.Kind.NOT_AVAILABLE));
        verifyNoInteractions(alerts);
    }

    @ParameterizedTest @EnumSource(value = TransferStatus.class, names = {"REQUESTED", "FAILED"})
    void unexpectedStoredStateIsUnavailable(TransferStatus status) {
        var t = completed();
        ReflectionTestUtils.setField(t, "status", status);
        when(transfers.findByRequestId(id)).thenReturn(Optional.of(t));
        assertThatThrownBy(() -> service.find(id)).isInstanceOfSatisfying(TransferResultException.class,
                failure -> assertThat(failure.kind()).isEqualTo(TransferResultException.Kind.UNAVAILABLE));
        verifyNoInteractions(audits, alerts);
    }

    @Test void databaseFailuresAreNotConvertedToNotFound() {
        var failure = new DataAccessResourceFailureException("secret");
        when(transfers.findByRequestId(id)).thenThrow(failure);
        assertThatThrownBy(() -> service.find(id)).isSameAs(failure);
        verifyNoInteractions(audits, alerts);
    }

    @Test void snapshotTransactionContract() throws Exception {
        var tx = TransferResultService.class.getMethod("find", UUID.class).getAnnotation(Transactional.class);
        assertThat(tx.readOnly()).isTrue();
        assertThat(tx.isolation()).isEqualTo(Isolation.REPEATABLE_READ);
        assertThat(tx.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(tx.timeout()).isEqualTo(10);
    }

    AccountTransfer completed() {
        var t = AccountTransfer.request(id, Account.create("source-secret", BigDecimal.TEN),
                Account.create("target-secret", BigDecimal.ZERO), BigDecimal.ONE);
        t.complete(java.time.Instant.EPOCH);
        ReflectionTestUtils.setField(t, "id", 1L);
        return t;
    }
}
