package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.exception.InvalidTransferStateException;
import com.example.realtime.transfer.exception.TransferRequestConflictException;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.consumer.TransferCommandHandler;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

@Service
public class SettlementService implements TransferCommandHandler {

    private final AccountRepository accountRepository;
    private final AccountTransferRepository accountTransferRepository;
    private final ApplicationEventPublisher eventPublisher;

    public SettlementService(
            AccountRepository accountRepository,
            AccountTransferRepository accountTransferRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.accountRepository = accountRepository;
        this.accountTransferRepository = accountTransferRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(timeoutString = "${app.settlement.transaction-timeout-seconds}")
    public void handle(TransferCommand command) {
        if (isAlreadyCompleted(command)) {
            return;
        }

        long firstAccountId = Math.min(
                command.sourceAccountId(),
                command.targetAccountId()
        );
        long secondAccountId = Math.max(
                command.sourceAccountId(),
                command.targetAccountId()
        );

        Account firstAccount = findByIdForUpdate(firstAccountId);
        Account secondAccount = findByIdForUpdate(secondAccountId);

        if (isAlreadyCompleted(command)) {
            return;
        }

        Account sourceAccount;
        Account targetAccount;

        if (firstAccount.getId().equals(command.sourceAccountId())) {
            sourceAccount = firstAccount;
            targetAccount = secondAccount;
        } else {
            sourceAccount = secondAccount;
            targetAccount = firstAccount;
        }

        sourceAccount.withdraw(command.amount());
        targetAccount.deposit(command.amount());

        AccountTransfer transfer = AccountTransfer.request(
                command.requestId(),
                sourceAccount,
                targetAccount,
                command.amount()
        );
        transfer.complete();

        AccountTransfer savedTransfer = accountTransferRepository.saveAndFlush(transfer);
        eventPublisher.publishEvent(toCompletedEvent(savedTransfer));
    }

    private boolean isAlreadyCompleted(TransferCommand command) {
        return accountTransferRepository.findByRequestId(command.requestId())
                .map(existingTransfer -> {
                    validateSamePayload(existingTransfer, command);

                    if (existingTransfer.getStatus() != TransferStatus.COMPLETED) {
                        throw new InvalidTransferStateException();
                    }

                    return true;
                })
                .orElse(false);
    }

    private void validateSamePayload(
            AccountTransfer existingTransfer,
            TransferCommand command
    ) {
        boolean sameSourceAccount = existingTransfer.getSourceAccount()
                .getId()
                .equals(command.sourceAccountId());
        boolean sameTargetAccount = existingTransfer.getTargetAccount()
                .getId()
                .equals(command.targetAccountId());
        boolean sameAmount = existingTransfer.getAmount()
                .compareTo(command.amount()) == 0;

        if (!sameSourceAccount || !sameTargetAccount || !sameAmount) {
            throw new TransferRequestConflictException();
        }
    }

    private Account findByIdForUpdate(long accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(AccountNotFoundException::new);
    }

    private TransferCompletedEvent toCompletedEvent(AccountTransfer transfer) {
        long transferId = Objects.requireNonNull(
                transfer.getId(),
                "completed transfer id must not be null"
        );

        return new TransferCompletedEvent(
                UUID.randomUUID(),
                TransferCompletedEvent.CURRENT_VERSION,
                transferId,
                transfer.getRequestId(),
                transfer.getSourceAccount().getId(),
                transfer.getTargetAccount().getId(),
                transfer.getAmount(),
                transfer.getCompletedAt()
        );
    }
}
