package com.example.realtime.transfer.event;

import com.example.realtime.transfer.service.TransferPostCommitService;
import com.example.realtime.fraud.service.FdsProcessingService;
import org.springframework.beans.factory.ObjectProvider;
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
    private final ObjectProvider<FdsProcessingService> fds;

    private final FdsEventDispatcher dispatcher;

    public TransferCompletedEventListener(TransferPostCommitService postCommitService,
                                         ObjectProvider<FdsProcessingService> fds,
                                         @org.jspecify.annotations.Nullable FdsEventDispatcher dispatcher) {
        this.dispatcher = dispatcher;
        this.postCommitService = postCommitService;
        this.fds = fds;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransferCompleted(TransferCompletedEvent event) {
        try {
            postCommitService.process(event);
            if (dispatcher != null) {
                dispatcher.submit(event);
                return;
            }
            var processing = fds.getIfAvailable();
            if (processing != null) processing.process(event);
        } catch (RuntimeException exception) {
            log.error(
                    "Post-commit transfer processing failed: eventId={}, transferId={}, errorType={}",
                    event.eventId(),
                    event.transferId(),
                    exception.getClass().getSimpleName()
            );
        }
    }
}
