package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.account.exception.BalanceLimitExceededException;
import com.example.realtime.account.exception.InsufficientBalanceException;
import com.example.realtime.transfer.exception.InvalidTransferStateException;
import com.example.realtime.transfer.exception.TransferRequestConflictException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.concurrent.CancellationException;
import java.util.stream.Stream;

import static com.example.realtime.transfer.messaging.consumer.TransferFailureClassifier.FailureType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferFailureClassifierTest {

    private final TransferFailureClassifier classifier = new TransferFailureClassifier();

    @ParameterizedTest
    @ValueSource(strings = {"08001", "40001", "40P01", "55P03"})
    void retriesOnlyKnownDatabaseConditionsThroughWrappers(String sqlState) {
        Throwable failure = new RuntimeException("listener",
                new SQLException("database", sqlState));

        assertThat(classifier.classify(failure)).isEqualTo(RETRYABLE);
    }

    @Test
    void retriesConnectionFailureWhenTransactionCouldNotStart() {
        assertThat(classifier.classify(new CannotCreateTransactionException("begin failed",
                new SQLException("connection", "08006")))).isEqualTo(RETRYABLE);
        assertThat(classifier.classify(new CannotCreateTransactionException("pool unavailable",
                new SQLTransientConnectionException("connection")))).isEqualTo(RETRYABLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"08006", "08007", "40003"})
    void rechecksUncertainDatabaseOutcomesInsteadOfExhaustingThemIntoFailure(String sqlState) {
        assertThat(classifier.classify(new SQLException("unknown outcome", sqlState)))
                .isEqualTo(RECHECK_COMPLETED);
    }

    @Test
    void rechecksTransactionCompletionFailureAndConnectionFailureWithoutPhaseEvidence() {
        assertThat(classifier.classify(new TransactionSystemException("commit failed")))
                .isEqualTo(RECHECK_COMPLETED);
        assertThat(classifier.classify(new SQLTransientConnectionException("connection lost")))
                .isEqualTo(RECHECK_COMPLETED);
    }

    @Test
    void recognizesOnlyTheNamedRequestIdUniqueConstraint() {
        Throwable failure = new DataIntegrityViolationException("insert failed",
                new ConstraintViolationException("duplicate", new SQLException("duplicate", "23505"),
                        "uk_account_transfer_request_id"));

        assertThat(classifier.classify(failure)).isEqualTo(RECHECK_COMPLETED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"uk_account_account_number", "ck_account_balance_non_negative", "unknown"})
    void doesNotTreatOtherConstraintsAsSuccessfulDuplicateTransfers(String constraintName) {
        assertThat(classifier.classify(new ConstraintViolationException("constraint",
                new SQLException("duplicate", "23505"), constraintName))).isEqualTo(STOP);
    }

    @Test
    void requiresBothRequestIdConstraintNameAndUniqueSqlState() {
        assertThat(classifier.classify(new ConstraintViolationException("constraint",
                new SQLException("check", "23514"), "uk_account_transfer_request_id")))
                .isEqualTo(STOP);
    }

    @ParameterizedTest
    @ValueSource(strings = {"28P01", "28000", "42P01", "42601", "23514", "23505", "57014", "08004"})
    void doesNotRetryPermanentOrUnclassifiedSqlErrorsEvenInsideALockException(String sqlState) {
        assertThat(classifier.classify(new CannotAcquireLockException("wrapper",
                new SQLException("database", sqlState)))).isEqualTo(STOP);
    }

    @Test
    void inspectsChainedSqlExceptionsBeforeAcceptingARetry() {
        SQLException failure = new SQLException("connection", "08001");
        failure.setNextException(new SQLException("authentication", "28P01"));

        assertThat(classifier.classify(failure)).isEqualTo(STOP);
    }

    @ParameterizedTest
    @MethodSource("businessAndInputFailures")
    void sendsRecognizedBusinessAndDeserializationFailuresToRecovery(Throwable failure) {
        assertThat(classifier.classify(new RuntimeException("listener", failure)))
                .isEqualTo(NON_RETRYABLE);
    }

    static Stream<Throwable> businessAndInputFailures() {
        return Stream.of(
                new AccountNotFoundException(),
                new InsufficientBalanceException(),
                new TransferRequestConflictException(),
                new BalanceLimitExceededException(new IllegalArgumentException("balance range")),
                new DeserializationException("invalid value", new byte[]{1}, false,
                        new IllegalArgumentException("invalid command")),
                new DeserializationException("invalid key", new byte[]{1}, true,
                        new IllegalArgumentException("invalid key"))
        );
    }

    @ParameterizedTest
    @MethodSource("unknownFailures")
    void stopsUnknownFailuresInsteadOfSendingThemToDlt(Throwable failure) {
        assertThat(classifier.classify(failure)).isEqualTo(STOP);
    }

    static Stream<Throwable> unknownFailures() {
        return Stream.of(new IllegalArgumentException("bug"), new NullPointerException("bug"),
                new InvalidTransferStateException(), new DataIntegrityViolationException("unknown"),
                new SQLException("missing SQLState"), new AssertionError("bug"));
    }

    @Test
    void retriesASpecificLockFailureWithoutInventingSqlStateEvidence() {
        assertThat(classifier.classify(new CannotAcquireLockException("row lock")))
                .isEqualTo(RETRYABLE);
    }

    @Test
    void propagatesWrappedInterruptionAndCancellationBeforeBusinessClassification() {
        Throwable failure = new DeserializationException("interrupted", new byte[0], false,
                new InterruptedException("shutdown"));

        assertThat(classifier.classify(failure)).isEqualTo(INTERRUPTED);
        assertThat(classifier.classify(new CancellationException("shutdown"))).isEqualTo(INTERRUPTED);
    }

    @Test
    void preservesAnExistingThreadInterrupt() {
        try {
            Thread.currentThread().interrupt();
            assertThat(classifier.classify(new InsufficientBalanceException())).isEqualTo(INTERRUPTED);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void terminatesEvenForACyclicCauseChain() {
        RuntimeException first = new RuntimeException("first");
        RuntimeException second = new RuntimeException("second", first);
        first.initCause(second);

        assertThat(classifier.classify(first)).isEqualTo(STOP);
    }

    @Test
    void rejectsMissingFailure() {
        assertThatThrownBy(() -> classifier.classify(null)).isInstanceOf(NullPointerException.class);
    }
}
