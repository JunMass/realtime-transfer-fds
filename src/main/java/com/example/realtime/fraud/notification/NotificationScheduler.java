package com.example.realtime.fraud.notification;

import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class NotificationScheduler {
    private final NotificationCandidates candidates;
    private final NotificationDispatchService dispatcher;
    private final NotificationProperties policy;
    private final NotificationStateService states;
    private final AtomicBoolean halted = new AtomicBoolean();
    public NotificationScheduler(NotificationCandidates candidates, NotificationDispatchService dispatcher,
                                 NotificationProperties policy, NotificationStateService states) {
        this.candidates = candidates;
        this.dispatcher = dispatcher;
        this.policy = policy;
        this.states = states;
    }

    @Scheduled(fixedDelayString = "${app.notification.scan-interval:5s}",
            initialDelayString = "${app.notification.scan-interval:5s}")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void scan() {
        if (!policy.enabled() || halted.get() || Thread.currentThread().isInterrupted()) return;
        try {
            states.recoverExpired();
            for (Long id : candidates.find().stream().limit(policy.batchSize()).toList()) {
                if (Thread.currentThread().isInterrupted()) return;
                dispatcher.dispatch(id);
            }
        } catch (RuntimeException failure) {
            halted.set(true);
            // A failed result commit may lose a destination restriction. Stop instead of sending the next item.
            LoggerFactory.getLogger(NotificationScheduler.class).warn(
                    "Notification worker halted; errorType={}; inspect persisted state before restart",
                    failure.getClass().getSimpleName());
        }
    }
    public boolean isHalted() { return halted.get(); }
}
