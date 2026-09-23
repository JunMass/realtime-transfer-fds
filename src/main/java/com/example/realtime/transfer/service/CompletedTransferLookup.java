package com.example.realtime.transfer.service;

import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.exception.InvalidTransferStateException;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Resolves uncertain settlement results only after the original transaction has ended. */
@Service
public class CompletedTransferLookup {
    public enum Result { MATCH, CONFLICT, ABSENT }

    private final AccountTransferRepository repository;

    public CompletedTransferLookup(AccountTransferRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true, timeout = 10)
    public Result find(TransferCommand command) {
        return repository.findByRequestId(command.requestId()).map(transfer -> {
            if (transfer.getStatus() != TransferStatus.COMPLETED) {
                throw new InvalidTransferStateException();
            }
            return transfer.getSourceAccount().getId().equals(command.sourceAccountId())
                    && transfer.getTargetAccount().getId().equals(command.targetAccountId())
                    && transfer.getAmount().compareTo(command.amount()) == 0
                    ? Result.MATCH : Result.CONFLICT;
        }).orElse(Result.ABSENT);
    }
}
