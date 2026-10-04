package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.account.exception.BalanceLimitExceededException;
import com.example.realtime.account.exception.InsufficientBalanceException;
import com.example.realtime.audit.service.AuditLogService;
import com.example.realtime.transfer.exception.TransferRequestConflictException;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferDltErrorCode;
import com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService;
import com.example.realtime.transfer.service.CompletedTransferLookup;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import static com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService.*;
import com.example.realtime.operations.ProcessingMetrics;
import static com.example.realtime.operations.ProcessingMetrics.ConsumerOutcome.*;

/** Owns one record's retries; no transaction spans settlement, recovery and Kafka ACK. */
@Service
@Transactional(propagation = Propagation.NEVER)
public class TransferRecordProcessor {
    private static final long BUDGET = Duration.ofSeconds(120).toNanos();
    private static final long ATTEMPT_RESERVE = Duration.ofSeconds(15).toNanos();
    private final TransferCommandHandler handler;
    private final TransferMessageTransactions transactions;
    private final CompletedTransferLookup completed;
    private final AuditLogService audits;
    private final TransferFailureRecoveryService recovery;
    private final ObjectMapper mapper;
    private final String group;
    private final LongSupplier clock;
    private final Pause pause;
    private final ProcessingMetrics metrics;
    private final TransferFailureClassifier classifier = new TransferFailureClassifier();
    private final TransferRetryPolicy retry = new TransferRetryPolicy(classifier);

    @FunctionalInterface
    interface Pause { void sleep(Duration duration) throws InterruptedException; }

    public TransferRecordProcessor(TransferCommandHandler handler, CompletedTransferLookup completed,
                                   AuditLogService audits, TransferFailureRecoveryService recovery,
                                   ObjectMapper mapper, String group, TransferMessageTransactions transactions) {
        this(handler, completed, audits, recovery, mapper, group, transactions, ProcessingMetrics.noop());
    }

    @Autowired
    public TransferRecordProcessor(TransferCommandHandler handler, CompletedTransferLookup completed,
                                   AuditLogService audits, TransferFailureRecoveryService recovery,
                                   ObjectMapper mapper, @Value("${spring.kafka.consumer.group-id}") String group,
                                   TransferMessageTransactions transactions, ProcessingMetrics metrics) {
        this(handler, completed, audits, recovery, mapper, group, transactions, System::nanoTime,
                duration -> TimeUnit.NANOSECONDS.sleep(duration.toNanos()), metrics);
    }

    TransferRecordProcessor(TransferCommandHandler handler, CompletedTransferLookup completed,
                            AuditLogService audits, TransferFailureRecoveryService recovery,
                            ObjectMapper mapper, String group, TransferMessageTransactions transactions,
                            LongSupplier clock, Pause pause) {
        this(handler, completed, audits, recovery, mapper, group, transactions, clock, pause, ProcessingMetrics.noop());
    }

    TransferRecordProcessor(TransferCommandHandler handler, CompletedTransferLookup completed,
                            AuditLogService audits, TransferFailureRecoveryService recovery,
                            ObjectMapper mapper, String group, TransferMessageTransactions transactions,
                            LongSupplier clock, Pause pause, ProcessingMetrics metrics) {
        this.metrics = metrics;
        this.transactions = transactions;
        this.handler = handler;
        this.completed = completed;
        this.audits = audits;
        this.recovery = recovery;
        this.mapper = mapper;
        this.group = group;
        this.clock = clock;
        this.pause = pause;
    }

    public void process(ConsumerRecord<byte[], byte[]> original) {
        long measured = metrics.start();
        var outcome = ERROR;
        try {
            outcome = processRecord(original);
        } finally {
            metrics.consumer(outcome, measured);
        }
    }

    private ProcessingMetrics.ConsumerOutcome processRecord(ConsumerRecord<byte[], byte[]> original) {
        long started = clock.getAsLong();
        checkInterruption();
        var identity = new TransferMessageIdentity(group, original.topic(), original.partition(), original.offset());
        transactions.prepare(identity);
        var failure = audits.findMessage(group, original.topic(), original.partition(), original.offset(), FINAL_FAILURE);
        var published = audits.findMessage(group, original.topic(), original.partition(), original.offset(), DLT_PUBLISHED);
        if (failure.isEmpty() && published.isPresent()) {
            throw new IllegalStateException("DLT confirmation exists without a final failure record");
        }
        if (failure.isPresent()) {
            // Recovery validates persisted records and freezes the original decision/count.
            recovery.recoverRaw(original, group, TransferDltErrorCode.INVALID_MESSAGE, null, 1);
            checkInterruption();
            return RECOVERY_RETURNED;
        }

        TransferCommand command;
        String key;
        try {
            key = original.key() == null ? null : StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(original.key())).toString();
            command = original.value() == null ? null : mapper.readerFor(TransferCommand.class)
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readValue(original.value());
        } catch (com.fasterxml.jackson.databind.exc.InvalidDefinitionException configurationFailure) {
            throw new IllegalStateException("Transfer command decoder is misconfigured");
        } catch (JsonProcessingException | CharacterCodingException invalid) {
            recoverInvalid(original);
            return RECOVERY_RETURNED;
        } catch (java.io.IOException unexpected) {
            throw new IllegalStateException("Cannot decode transfer command");
        }
        if (command == null) {
            recoverInvalid(original);
            return RECOVERY_RETURNED;
        }
        var record = new ConsumerRecord<>(original.topic(), original.partition(), original.offset(), key, command);
        var session = retry.newSession();
        while (true) {
            checkInterruption();
            if (clock.getAsLong() - started > BUDGET - ATTEMPT_RESERVE) {
                throw new IllegalStateException("Insufficient settlement processing budget");
            }
            TransferMessageStateStore.State state = null;
            try {
                state = transactions.settle(identity, command, handler);
            } catch (RuntimeException exception) {
                var decision = session.onFailure(exception);
                switch (decision.action()) {
                    case RETRY -> {
                        metrics.retry();
                        try {
                            pause.sleep(decision.delay());
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("Settlement retry interrupted");
                        }
                        continue;
                    }
                    case RECOVER -> recovery.recoverCommand(record, group,
                            errorCode(exception), decision.failedAttempts());
                    case RECHECK_COMPLETED -> {
                        switch (completed.find(command)) {
                            case MATCH -> state = transactions.confirmCompleted(identity);
                            case CONFLICT -> recovery.recoverCommand(record, group,
                                    TransferDltErrorCode.REQUEST_CONFLICT, decision.failedAttempts());
                            case ABSENT -> throw new IllegalStateException("Settlement outcome remains uncertain");
                        }
                    }
                    case PROPAGATE_INTERRUPTION -> {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Settlement interrupted");
                    }
                    case STOP -> throw exception;
                }
            }
            if (state == TransferMessageStateStore.State.FAILED) {
                if (audits.findMessage(group, original.topic(), original.partition(), original.offset(), FINAL_FAILURE).isEmpty()) {
                    throw new IllegalStateException("Failed message has no failure audit");
                }
                recovery.recoverRaw(original, group, TransferDltErrorCode.INVALID_MESSAGE, command.requestId(), 1);
            }
            checkInterruption();
            return state == TransferMessageStateStore.State.COMPLETED ? COMPLETED_STATE : RECOVERY_RETURNED;
        }
    }

    private void recoverInvalid(ConsumerRecord<byte[], byte[]> original) {
        recovery.recoverRaw(original, group, TransferDltErrorCode.INVALID_MESSAGE, null, 1);
        checkInterruption();
    }

    private TransferDltErrorCode errorCode(Throwable exception) {
        if (classifier.classify(exception) == TransferFailureClassifier.FailureType.RETRYABLE) {
            return TransferDltErrorCode.RETRIES_EXHAUSTED;
        }
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = exception; cause != null && visited.add(cause); cause = cause.getCause()) {
            if (cause instanceof AccountNotFoundException) return TransferDltErrorCode.ACCOUNT_NOT_FOUND;
            if (cause instanceof InsufficientBalanceException) return TransferDltErrorCode.INSUFFICIENT_BALANCE;
            if (cause instanceof BalanceLimitExceededException) return TransferDltErrorCode.BALANCE_LIMIT_EXCEEDED;
            if (cause instanceof TransferRequestConflictException) return TransferDltErrorCode.REQUEST_CONFLICT;
            if (cause instanceof org.springframework.kafka.support.serializer.DeserializationException) {
                return TransferDltErrorCode.INVALID_MESSAGE;
            }
        }
        return TransferDltErrorCode.RETRIES_EXHAUSTED;
    }

    private static void checkInterruption() {
        if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("Transfer processing interrupted");
    }
}
