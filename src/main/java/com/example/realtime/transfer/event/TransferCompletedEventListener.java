package com.example.realtime.transfer.event;

import com.example.realtime.transfer.service.TransferPostCommitService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class TransferCompletedEventListener {

    private static final Logger log =
            LoggerFactory.getLogger(TransferCompletedEventListener.class);

    private final TransferPostCommitService postCommitService;

    public TransferCompletedEventListener(TransferPostCommitService postCommitService) {
        this.postCommitService = postCommitService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransferCompleted(TransferCompletedEvent event) {
        try {
            postCommitService.process(event);
        } catch (RuntimeException exception) {
            log.error(
                    "Post-commit transfer processing failed: eventId={}, transferId={}",
                    event.eventId(),
                    event.transferId(),
                    exception
            );
        }
    }
}
