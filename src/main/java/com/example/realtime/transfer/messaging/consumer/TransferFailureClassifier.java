package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.account.exception.BalanceLimitExceededException;
import com.example.realtime.account.exception.InsufficientBalanceException;
import com.example.realtime.transfer.exception.InvalidTransferStateException;
import com.example.realtime.transfer.exception.TransferRequestConflictException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CancellationException;

/** Classifies evidence only; never acknowledges a record or assumes a transaction committed. */
public final class TransferFailureClassifier {

    private static final String REQUEST_ID_CONSTRAINT = "uk_account_transfer_request_id";
    private static final Set<String> RETRYABLE_SQL_STATES = Set.of(
            "08001", "08006", "40001", "40P01", "55P03"
    );
    private static final Set<String> UNCERTAIN_SQL_STATES = Set.of("08007", "40003");

    public enum FailureType {
        RETRYABLE, NON_RETRYABLE, RECHECK_COMPLETED, STOP, INTERRUPTED
    }

    public FailureType classify(Throwable failure) {
        List<Throwable> causes = causalChain(Objects.requireNonNull(failure, "failure"));
        if (Thread.currentThread().isInterrupted()
                || causes.stream().anyMatch(cause -> cause instanceof InterruptedException
                || cause instanceof CancellationException)) {
            return FailureType.INTERRUPTED;
        }
        if (causes.stream().anyMatch(cause -> cause instanceof Error
                || cause instanceof InvalidTransferStateException
                || cause instanceof TransferMessageBusyException)) {
            return FailureType.STOP;
        }

        boolean requestIdConflict = false;
        boolean retryableDatabaseFailure = false;
        boolean uncertainOutcome = false;
        boolean sqlFailure = false;
        boolean failedToStartTransaction = causes.stream()
                .anyMatch(CannotCreateTransactionException.class::isInstance);
        for (Throwable cause : causes) {
            if (cause instanceof ConstraintViolationException constraint) {
                if (!REQUEST_ID_CONSTRAINT.equals(constraint.getConstraintName())
                        || !"23505".equals(constraint.getSQLState())) {
                    return FailureType.STOP;
                }
                requestIdConflict = true;
            }
            if (cause instanceof SQLException sqlException) {
                sqlFailure = true;
                String state = sqlException.getSQLState();
                if (state == null || state.isBlank()) {
                    if (sqlException instanceof SQLTransientConnectionException) {
                        retryableDatabaseFailure |= failedToStartTransaction;
                        uncertainOutcome |= !failedToStartTransaction;
                    }
                } else if (UNCERTAIN_SQL_STATES.contains(state)) {
                    uncertainOutcome = true;
                } else if ("08006".equals(state) && !failedToStartTransaction) {
                    // A lost connection during commit must not become a confirmed business failure.
                    uncertainOutcome = true;
                } else if (RETRYABLE_SQL_STATES.contains(state)) {
                    retryableDatabaseFailure = true;
                } else if (!"23505".equals(state)) {
                    // Includes authentication, SQL/schema errors, CHECK and ambiguous query cancellation.
                    return FailureType.STOP;
                }
            }
        }
        if (uncertainOutcome || causes.stream().anyMatch(TransactionSystemException.class::isInstance)) {
            return FailureType.RECHECK_COMPLETED;
        }
        if (requestIdConflict) {
            return FailureType.RECHECK_COMPLETED;
        }
        // An unnamed UNIQUE violation cannot be turned into a duplicate transfer or retried.
        if (causes.stream().anyMatch(cause -> cause instanceof SQLException sql
                && "23505".equals(sql.getSQLState()))) {
            return FailureType.STOP;
        }
        if (retryableDatabaseFailure) {
            return FailureType.RETRYABLE;
        }
        if (sqlFailure) {
            return FailureType.STOP;
        }
        if (causes.stream().anyMatch(cause -> cause instanceof DeserializationException
                || cause instanceof AccountNotFoundException
                || cause instanceof InsufficientBalanceException
                || cause instanceof TransferRequestConflictException
                || cause instanceof BalanceLimitExceededException)) {
            return FailureType.NON_RETRYABLE;
        }
        if (causes.stream().anyMatch(CannotAcquireLockException.class::isInstance)) {
            return FailureType.RETRYABLE;
        }
        return FailureType.STOP;
    }

    private List<Throwable> causalChain(Throwable failure) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Throwable> pending = new ArrayDeque<>();
        List<Throwable> causes = new ArrayList<>();
        pending.add(failure);
        while (!pending.isEmpty()) {
            Throwable current = pending.removeFirst();
            if (!visited.add(current)) {
                continue;
            }
            causes.add(current);
            if (current.getCause() != null) {
                pending.addLast(current.getCause());
            }
            if (current instanceof SQLException sql && sql.getNextException() != null) {
                pending.addLast(sql.getNextException());
            }
        }
        return causes;
    }
}
