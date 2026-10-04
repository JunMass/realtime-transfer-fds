package com.example.realtime.fraud.notification;

import org.springframework.transaction.annotation.*;

public class NotificationDispatchService {
    private final NotificationStateService states;
    private final SlackWebhookClient client;
    public NotificationDispatchService(NotificationStateService states, SlackWebhookClient client) {
        this.states = states;
        this.client = client;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void dispatch(long alertId) {
        if (Thread.currentThread().isInterrupted()) return;
        var attempt = states.begin(alertId);
        if (attempt.isEmpty()) return;
        deliver(attempt.get());
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean dispatchManually(NotificationManualRequest request) {
        if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("Notification interrupted");
        var attempt = states.beginManual(request);
        if (attempt.isEmpty()) return false;
        deliver(attempt.get());
        return true;
    }

    private void deliver(NotificationStateService.Attempt attempt) {
        if (Thread.currentThread().isInterrupted()) {
            throw new IllegalStateException("Notification interrupted after claim; inspect persisted state");
        }
        var result = client.send(attempt.message());
        final boolean owned;
        try {
            owned = states.finish(attempt, result);
        } catch (RuntimeException failure) {
            // Fresh transaction after uncertain commit; read only, never refund or resend.
            String observed = "UNAVAILABLE";
            try {
                var status = states.inspectAttempt(attempt);
                observed = status == null ? "UNMATCHED" : status.name();
            } catch (RuntimeException unavailable) { /* Preserve persisted state for recovery. */ }
            throw new IllegalStateException("Notification result unconfirmed; persistedStatus=" + observed);
        }
        if (!owned) {
            throw new IllegalStateException("Notification result no longer owns alert; inspect persisted state");
        }
        // Never catch a commit failure here and overwrite it with a guessed FAILED state.
    }
}
