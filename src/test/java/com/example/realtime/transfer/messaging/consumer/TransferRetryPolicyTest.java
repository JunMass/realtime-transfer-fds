package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.account.exception.InsufficientBalanceException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;

import java.sql.SQLException;
import java.time.Duration;

import static com.example.realtime.transfer.messaging.consumer.TransferRetryPolicy.Action.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferRetryPolicyTest {

    private final TransferRetryPolicy policy = new TransferRetryPolicy(new TransferFailureClassifier());

    @Test
    void allowsTwoRetriesWithOneSecondDelayEvenWhenExceptionTypeChanges() {
        TransferRetryPolicy.Session session = policy.newSession();

        assertThat(session.onFailure(new SQLException("deadlock", "40P01")))
                .isEqualTo(new TransferRetryPolicy.Decision(RETRY, 1, Duration.ofSeconds(1)));
        assertThat(session.onFailure(new CannotAcquireLockException("row lock")))
                .isEqualTo(new TransferRetryPolicy.Decision(RETRY, 2, Duration.ofSeconds(1)));
        assertThat(session.onFailure(new SQLException("serialization", "40001")))
                .isEqualTo(new TransferRetryPolicy.Decision(RECOVER, 3, Duration.ZERO));
        assertThatThrownBy(() -> session.onFailure(new CannotAcquireLockException("again")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void permanentFailureDoesNotWaitOrUseRemainingRetries() {
        TransferRetryPolicy.Session session = policy.newSession();
        session.onFailure(new CannotAcquireLockException("row lock"));

        assertThat(session.onFailure(new InsufficientBalanceException()))
                .isEqualTo(new TransferRetryPolicy.Decision(RECOVER, 2, Duration.ZERO));
    }

    @Test
    void businessFailureRecoversImmediately() {
        assertThat(policy.newSession().onFailure(new InsufficientBalanceException()))
                .isEqualTo(new TransferRetryPolicy.Decision(RECOVER, 1, Duration.ZERO));
    }

    @Test
    void unknownFailureStopsImmediatelyAndCannotRestartTheSession() {
        TransferRetryPolicy.Session session = policy.newSession();

        assertThat(session.onFailure(new IllegalArgumentException("bug")))
                .isEqualTo(new TransferRetryPolicy.Decision(STOP, 1, Duration.ZERO));
        assertThatThrownBy(() -> session.onFailure(new CannotAcquireLockException("lock")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void ambiguousCompletionRequiresVerificationInsteadOfRetryOrRecovery() {
        TransferRetryPolicy.Session session = policy.newSession();

        assertThat(session.onFailure(new SQLException("commit unknown", "08007")))
                .isEqualTo(new TransferRetryPolicy.Decision(RECHECK_COMPLETED, 1, Duration.ZERO));
    }

    @Test
    void interruptionIsNeverConvertedIntoRetryOrRecovery() {
        TransferRetryPolicy.Session session = policy.newSession();
        session.onFailure(new CannotAcquireLockException("row lock"));

        assertThat(session.onFailure(new RuntimeException(new InterruptedException("shutdown"))))
                .isEqualTo(new TransferRetryPolicy.Decision(PROPAGATE_INTERRUPTION, 2, Duration.ZERO));
    }

    @Test
    void differentRecordsHaveIndependentRetryCounts() {
        TransferRetryPolicy.Session first = policy.newSession();
        first.onFailure(new CannotAcquireLockException("first"));
        first.onFailure(new CannotAcquireLockException("first"));
        TransferRetryPolicy.Session second = policy.newSession();

        assertThat(second.onFailure(new CannotAcquireLockException("second")).failedAttempts())
                .isEqualTo(1);
        assertThat(first.onFailure(new CannotAcquireLockException("first")).action()).isEqualTo(RECOVER);
    }

    @Test
    void invalidInputDoesNotConsumeAnAttempt() {
        TransferRetryPolicy.Session session = policy.newSession();
        assertThatThrownBy(() -> session.onFailure(null)).isInstanceOf(NullPointerException.class);

        assertThat(session.onFailure(new CannotAcquireLockException("lock")).failedAttempts())
                .isEqualTo(1);
    }
}
