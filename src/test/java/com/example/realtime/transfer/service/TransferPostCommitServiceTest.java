package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferPostCommitServiceTest {

    @Mock
    private AccountTransferRepository accountTransferRepository;

    @Mock
    private AccountTransfer transfer;

    @Mock
    private Account sourceAccount;

    @Mock
    private Account targetAccount;

    @InjectMocks
    private TransferPostCommitService postCommitService;

    @Test
    void verifiesCompletedTransferLoadedFromDatabase() {
        TransferCompletedEvent event = completedEvent();
        stubMatchingTransfer(event);

        assertThatCode(() -> postCommitService.process(event))
                .doesNotThrowAnyException();

        verify(accountTransferRepository).findById(event.transferId());
    }

    @Test
    void rejectsEventWhenCompletedTransferIsMissing() {
        TransferCompletedEvent event = completedEvent();
        when(accountTransferRepository.findById(event.transferId()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> postCommitService.process(event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("completed transfer not found: " + event.transferId());
    }

    @Test
    void rejectsEventWhenStoredTransferDoesNotMatch() {
        TransferCompletedEvent event = completedEvent();
        when(accountTransferRepository.findById(event.transferId()))
                .thenReturn(Optional.of(transfer));
        when(transfer.getStatus()).thenReturn(TransferStatus.COMPLETED);
        when(transfer.getCompletedAt()).thenReturn(event.completedAt());
        when(transfer.getRequestId()).thenReturn(event.requestId());
        when(transfer.getSourceAccount()).thenReturn(sourceAccount);
        when(sourceAccount.getId()).thenReturn(event.sourceAccountId());
        when(transfer.getTargetAccount()).thenReturn(targetAccount);
        when(targetAccount.getId()).thenReturn(event.targetAccountId());
        when(transfer.getAmount()).thenReturn(new BigDecimal("999.00"));

        assertThatThrownBy(() -> postCommitService.process(event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("completed transfer does not match event: " + event.transferId());
    }

    @Test
    void processStartsReadOnlyRequiresNewTransaction() throws NoSuchMethodException {
        Method process = TransferPostCommitService.class.getMethod(
                "process",
                TransferCompletedEvent.class
        );
        Transactional transactional = AnnotatedElementUtils.findMergedAnnotation(
                process,
                Transactional.class
        );

        assertThat(transactional).isNotNull();
        assertThat(transactional.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transactional.readOnly()).isTrue();
    }

    private void stubMatchingTransfer(TransferCompletedEvent event) {
        when(accountTransferRepository.findById(event.transferId()))
                .thenReturn(Optional.of(transfer));
        when(transfer.getStatus()).thenReturn(TransferStatus.COMPLETED);
        when(transfer.getCompletedAt()).thenReturn(event.completedAt());
        when(transfer.getRequestId()).thenReturn(event.requestId());
        when(transfer.getSourceAccount()).thenReturn(sourceAccount);
        when(sourceAccount.getId()).thenReturn(event.sourceAccountId());
        when(transfer.getTargetAccount()).thenReturn(targetAccount);
        when(targetAccount.getId()).thenReturn(event.targetAccountId());
        when(transfer.getAmount()).thenReturn(event.amount());
    }

    private TransferCompletedEvent completedEvent() {
        return new TransferCompletedEvent(
                UUID.randomUUID(),
                TransferCompletedEvent.CURRENT_VERSION,
                100L,
                UUID.randomUUID(),
                1L,
                2L,
                new BigDecimal("1000.00"),
                Instant.parse("2026-09-08T00:00:00Z")
        );
    }
}
