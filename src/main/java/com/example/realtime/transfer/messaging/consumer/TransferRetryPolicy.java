package com.example.realtime.transfer.messaging.consumer;

import java.time.Duration;
import java.util.Objects;

/** A new session belongs to one record delivery sequence, not to a shared consumer bean. */
public final class TransferRetryPolicy {

    public static final int MAX_ATTEMPTS = 3;
    public static final Duration RETRY_DELAY = Duration.ofSeconds(1);

    private final TransferFailureClassifier classifier;

    public TransferRetryPolicy(TransferFailureClassifier classifier) {
        this.classifier = Objects.requireNonNull(classifier, "classifier");
    }

    public Session newSession() {
        return new Session();
    }

    public enum Action {
        RETRY, RECOVER, RECHECK_COMPLETED, STOP, PROPAGATE_INTERRUPTION
    }

    public record Decision(Action action, int failedAttempts, Duration delay) {
    }

    public final class Session {
        private int failedAttempts;
        private boolean finished;

        private Session() {
        }

        /** Returns a decision; it does not sleep, start a transaction, recover or commit offsets. */
        public Decision onFailure(Throwable failure) {
            if (finished) {
                throw new IllegalStateException("failure session has already finished");
            }
            TransferFailureClassifier.FailureType type = classifier.classify(failure);
            failedAttempts++;
            Action action = switch (type) {
                case RETRYABLE -> failedAttempts < MAX_ATTEMPTS ? Action.RETRY : Action.RECOVER;
                case NON_RETRYABLE -> Action.RECOVER;
                case RECHECK_COMPLETED -> Action.RECHECK_COMPLETED;
                case STOP -> Action.STOP;
                case INTERRUPTED -> Action.PROPAGATE_INTERRUPTION;
            };
            finished = action != Action.RETRY;
            return new Decision(action, failedAttempts,
                    action == Action.RETRY ? RETRY_DELAY : Duration.ZERO);
        }
    }
}
