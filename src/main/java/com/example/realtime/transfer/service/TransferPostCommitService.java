package com.example.realtime.transfer.service;

import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferPostCommitService {

    private static final Logger log =
            LoggerFactory.getLogger(TransferPostCommitService.class);

    private final AccountTransferRepository accountTransferRepository;

    public TransferPostCommitService(AccountTransferRepository accountTransferRepository) {
        this.accountTransferRepository = accountTransferRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void process(TransferCompletedEvent event) {
        AccountTransfer transfer = accountTransferRepository.findById(event.transferId())
                .orElseThrow(() -> new IllegalStateException(
                        "completed transfer not found: " + event.transferId()
                ));

        if (!matchesCompletedTransfer(transfer, event)) {
            throw new IllegalStateException(
                    "completed transfer does not match event: " + event.transferId()
            );
        }

        log.info(
                "Committed transfer verified for post-commit processing: eventId={}, transferId={}",
                event.eventId(),
                event.transferId()
        );
    }

    private boolean matchesCompletedTransfer(
            AccountTransfer transfer,
            TransferCompletedEvent event
    ) {
        return transfer.getStatus() == TransferStatus.COMPLETED
                && transfer.getCompletedAt() != null
                && transfer.getRequestId().equals(event.requestId())
                && transfer.getSourceAccount().getId().equals(event.sourceAccountId())
                && transfer.getTargetAccount().getId().equals(event.targetAccountId())
                && transfer.getAmount().compareTo(event.amount()) == 0;
    }
}
