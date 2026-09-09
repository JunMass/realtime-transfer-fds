package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.account.exception.InsufficientBalanceException;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.FdsStatus;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.exception.InvalidTransferStateException;
import com.example.realtime.transfer.exception.TransferRequestConflictException;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SettlementServiceTest {

    private static final long TRANSFER_ID = 100L;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private AccountTransferRepository accountTransferRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private Account sourceAccount;

    @Mock
    private Account targetAccount;

    @InjectMocks
    private SettlementService settlementService;

    @Test
    void settlesTransferWhenSourceAccountIdIsSmaller() {
        TransferCommand command = command(1L, 2L);
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.empty());
        when(sourceAccount.getId()).thenReturn(1L);
        when(targetAccount.getId()).thenReturn(2L);
        when(accountRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(sourceAccount));
        when(accountRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(targetAccount));
        stubSavedTransferId();

        settlementService.handle(command);

        InOrder lockOrder = inOrder(accountRepository);
        lockOrder.verify(accountRepository).findByIdForUpdate(1L);
        lockOrder.verify(accountRepository).findByIdForUpdate(2L);
        verify(sourceAccount).withdraw(command.amount());
        verify(targetAccount).deposit(command.amount());
        verify(accountTransferRepository, times(2))
                .findByRequestId(command.requestId());

        ArgumentCaptor<AccountTransfer> transferCaptor = ArgumentCaptor.forClass(AccountTransfer.class);
        ArgumentCaptor<TransferCompletedEvent> eventCaptor =
                ArgumentCaptor.forClass(TransferCompletedEvent.class);
        InOrder saveAndPublishOrder = inOrder(accountTransferRepository, eventPublisher);
        saveAndPublishOrder.verify(accountTransferRepository)
                .saveAndFlush(transferCaptor.capture());
        saveAndPublishOrder.verify(eventPublisher).publishEvent(eventCaptor.capture());

        AccountTransfer savedTransfer = transferCaptor.getValue();
        assertThat(savedTransfer.getRequestId()).isEqualTo(command.requestId());
        assertThat(savedTransfer.getSourceAccount()).isSameAs(sourceAccount);
        assertThat(savedTransfer.getTargetAccount()).isSameAs(targetAccount);
        assertThat(savedTransfer.getAmount()).isEqualByComparingTo(command.amount());
        assertThat(savedTransfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(savedTransfer.getFdsStatus()).isEqualTo(FdsStatus.PENDING);
        assertThat(savedTransfer.getCompletedAt()).isNotNull();

        TransferCompletedEvent event = eventCaptor.getValue();
        assertThat(event.eventId()).isNotNull();
        assertThat(event.eventVersion()).isEqualTo(TransferCompletedEvent.CURRENT_VERSION);
        assertThat(event.transferId()).isEqualTo(TRANSFER_ID);
        assertThat(event.requestId()).isEqualTo(command.requestId());
        assertThat(event.sourceAccountId()).isEqualTo(command.sourceAccountId());
        assertThat(event.targetAccountId()).isEqualTo(command.targetAccountId());
        assertThat(event.amount()).isEqualByComparingTo(command.amount());
        assertThat(event.completedAt()).isEqualTo(savedTransfer.getCompletedAt());
    }

    @Test
    void locksAccountsInAscendingOrderWhenSourceAccountIdIsLarger() {
        TransferCommand command = command(20L, 10L);
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.empty());
        when(sourceAccount.getId()).thenReturn(20L);
        when(targetAccount.getId()).thenReturn(10L);
        when(accountRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(targetAccount));
        when(accountRepository.findByIdForUpdate(20L))
                .thenReturn(Optional.of(sourceAccount));
        stubSavedTransferId();

        settlementService.handle(command);

        InOrder lockOrder = inOrder(accountRepository);
        lockOrder.verify(accountRepository).findByIdForUpdate(10L);
        lockOrder.verify(accountRepository).findByIdForUpdate(20L);
        verify(sourceAccount).withdraw(command.amount());
        verify(targetAccount).deposit(command.amount());
    }

    @Test
    void completedDuplicateCommandIsIgnoredBeforeLockingAccounts() {
        TransferCommand command = command(1L, 2L);
        when(sourceAccount.getId()).thenReturn(1L);
        when(targetAccount.getId()).thenReturn(2L);
        AccountTransfer existingTransfer = existingTransfer(
                sourceAccount,
                targetAccount,
                command.amount()
        );
        when(existingTransfer.getStatus()).thenReturn(TransferStatus.COMPLETED);
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.of(existingTransfer));

        settlementService.handle(command);

        verifyNoInteractions(accountRepository);
        verify(sourceAccount, never()).withdraw(any(BigDecimal.class));
        verify(targetAccount, never()).deposit(any(BigDecimal.class));
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void sameRequestIdWithDifferentAmountIsRejected() {
        TransferCommand command = command(1L, 2L);
        when(sourceAccount.getId()).thenReturn(1L);
        when(targetAccount.getId()).thenReturn(2L);
        AccountTransfer existingTransfer = existingTransfer(
                sourceAccount,
                targetAccount,
                new BigDecimal("9999.00")
        );
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.of(existingTransfer));

        assertThatThrownBy(() -> settlementService.handle(command))
                .isInstanceOf(TransferRequestConflictException.class)
                .hasMessage("동일한 요청 식별자에 다른 이체 정보가 존재합니다.");

        verifyNoInteractions(accountRepository);
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
    }

    @Test
    void sameRequestIdWithDifferentAccountsIsRejected() {
        TransferCommand command = command(1L, 2L);
        Account differentSourceAccount = mock(Account.class);
        Account differentTargetAccount = mock(Account.class);
        when(differentSourceAccount.getId()).thenReturn(10L);
        when(differentTargetAccount.getId()).thenReturn(20L);
        AccountTransfer existingTransfer = existingTransfer(
                differentSourceAccount,
                differentTargetAccount,
                command.amount()
        );
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.of(existingTransfer));

        assertThatThrownBy(() -> settlementService.handle(command))
                .isInstanceOf(TransferRequestConflictException.class);

        verifyNoInteractions(accountRepository);
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
    }

    @Test
    void existingIncompleteTransferIsRejected() {
        TransferCommand command = command(1L, 2L);
        when(sourceAccount.getId()).thenReturn(1L);
        when(targetAccount.getId()).thenReturn(2L);
        AccountTransfer existingTransfer = existingTransfer(
                sourceAccount,
                targetAccount,
                command.amount()
        );
        when(existingTransfer.getStatus()).thenReturn(TransferStatus.REQUESTED);
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.of(existingTransfer));

        assertThatThrownBy(() -> settlementService.handle(command))
                .isInstanceOf(InvalidTransferStateException.class);

        verifyNoInteractions(accountRepository);
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
    }

    @Test
    void commandCompletedWhileWaitingForLocksIsIgnored() {
        TransferCommand command = command(1L, 2L);
        when(sourceAccount.getId()).thenReturn(1L);
        when(targetAccount.getId()).thenReturn(2L);
        AccountTransfer existingTransfer = existingTransfer(
                sourceAccount,
                targetAccount,
                command.amount()
        );
        when(existingTransfer.getStatus()).thenReturn(TransferStatus.COMPLETED);
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existingTransfer));
        when(accountRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(sourceAccount));
        when(accountRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(targetAccount));

        settlementService.handle(command);

        InOrder lockOrder = inOrder(accountRepository);
        lockOrder.verify(accountRepository).findByIdForUpdate(1L);
        lockOrder.verify(accountRepository).findByIdForUpdate(2L);
        verify(sourceAccount, never()).withdraw(any(BigDecimal.class));
        verify(targetAccount, never()).deposit(any(BigDecimal.class));
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void missingFirstAccountStopsSettlementBeforeSecondLock() {
        TransferCommand command = command(1L, 2L);
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.empty());
        when(accountRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> settlementService.handle(command))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("계좌를 찾을 수 없습니다.");

        verify(accountRepository, never()).findByIdForUpdate(2L);
        verifyNoInteractions(sourceAccount, targetAccount);
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
    }

    @Test
    void missingSecondAccountStopsSettlementBeforeChangingBalances() {
        TransferCommand command = command(1L, 2L);
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.empty());
        when(accountRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(sourceAccount));
        when(accountRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> settlementService.handle(command))
                .isInstanceOf(AccountNotFoundException.class);

        verify(sourceAccount, never()).withdraw(any(BigDecimal.class));
        verify(targetAccount, never()).deposit(any(BigDecimal.class));
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
    }

    @Test
    void insufficientBalanceStopsSettlementBeforeDeposit() {
        TransferCommand command = command(1L, 2L);
        prepareLockedAccounts(command);
        doThrow(new InsufficientBalanceException())
                .when(sourceAccount).withdraw(command.amount());

        assertThatThrownBy(() -> settlementService.handle(command))
                .isInstanceOf(InsufficientBalanceException.class)
                .hasMessage("잔액이 부족합니다.");

        verify(targetAccount, never()).deposit(any(BigDecimal.class));
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
    }

    @Test
    void depositFailureStopsSettlementBeforeSavingTransfer() {
        TransferCommand command = command(1L, 2L);
        prepareLockedAccounts(command);
        IllegalArgumentException depositFailure =
                new IllegalArgumentException("balance must not exceed 17 integer digits");
        doThrow(depositFailure).when(targetAccount).deposit(command.amount());

        assertThatThrownBy(() -> settlementService.handle(command))
                .isSameAs(depositFailure);

        verify(sourceAccount).withdraw(command.amount());
        verify(accountTransferRepository, never()).saveAndFlush(any(AccountTransfer.class));
        verifyNoInteractions(eventPublisher);
    }

    private void stubSavedTransferId() {
        when(accountTransferRepository.saveAndFlush(any(AccountTransfer.class)))
                .thenAnswer(invocation -> {
                    AccountTransfer transfer = invocation.getArgument(0);
                    ReflectionTestUtils.setField(transfer, "id", TRANSFER_ID);
                    return transfer;
                });
    }

    private void prepareLockedAccounts(TransferCommand command) {
        when(accountTransferRepository.findByRequestId(command.requestId()))
                .thenReturn(Optional.empty());

        if (command.sourceAccountId() < command.targetAccountId()) {
            when(sourceAccount.getId()).thenReturn(command.sourceAccountId());
            when(accountRepository.findByIdForUpdate(command.sourceAccountId()))
                    .thenReturn(Optional.of(sourceAccount));
            when(accountRepository.findByIdForUpdate(command.targetAccountId()))
                    .thenReturn(Optional.of(targetAccount));
        } else {
            when(targetAccount.getId()).thenReturn(command.targetAccountId());
            when(accountRepository.findByIdForUpdate(command.targetAccountId()))
                    .thenReturn(Optional.of(targetAccount));
            when(accountRepository.findByIdForUpdate(command.sourceAccountId()))
                    .thenReturn(Optional.of(sourceAccount));
        }
    }

    private TransferCommand command(Long sourceAccountId, Long targetAccountId) {
        return new TransferCommand(
                UUID.randomUUID(),
                sourceAccountId,
                targetAccountId,
                new BigDecimal("3000.00")
        );
    }

    private AccountTransfer existingTransfer(
            Account existingSourceAccount,
            Account existingTargetAccount,
            BigDecimal amount
    ) {
        AccountTransfer existingTransfer = mock(AccountTransfer.class);
        when(existingTransfer.getSourceAccount()).thenReturn(existingSourceAccount);
        when(existingTransfer.getTargetAccount()).thenReturn(existingTargetAccount);
        when(existingTransfer.getAmount()).thenReturn(amount);
        return existingTransfer;
    }
}
