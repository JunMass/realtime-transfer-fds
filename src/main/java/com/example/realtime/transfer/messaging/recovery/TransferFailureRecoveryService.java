package com.example.realtime.transfer.messaging.recovery;

import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.service.AuditLogService;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.consumer.TransferMessageIdentity;
import com.example.realtime.transfer.messaging.consumer.TransferMessageTransactions;
import com.example.realtime.transfer.messaging.producer.TransferDltErrorCode;
import com.example.realtime.transfer.messaging.producer.TransferDltPublisher;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/** Called only after settlement rollback and any uncertain commit outcome have been resolved. */
@Service
@Transactional(propagation = Propagation.NEVER)
public class TransferFailureRecoveryService {

    public static final String FINAL_FAILURE = "FINAL_FAILURE";
    public static final String DLT_PUBLISHED = "DLT_PUBLISHED";

    public enum RecoveryResult {
        PUBLISHED_AND_RECORDED,
        ALREADY_RECORDED,
        ALREADY_COMPLETED
    }

    private final AuditLogService auditService;
    private final TransferDltPublisher publisher;
    private final TransferMessageTransactions transactions;

    public TransferFailureRecoveryService(AuditLogService auditService, TransferDltPublisher publisher,
                                          TransferMessageTransactions transactions) {
        this.auditService = auditService;
        this.publisher = publisher;
        this.transactions = transactions;
    }

    public RecoveryResult recoverCommand(ConsumerRecord<String, TransferCommand> original,
                                         TransferMessageIdentity identity, TransferDltErrorCode finalErrorCode,
                                         int attemptCount) {
        Objects.requireNonNull(original, "original must not be null");
        TransferCommand command = Objects.requireNonNull(original.value(), "command must not be null");
        return recover(original, identity, command.requestId(), finalErrorCode, attemptCount,
                failure -> publisher.publishCommand(original, identity.group(), storedCode(failure)));
    }

    /** Caller supplies original raw bytes, not exception objects or untrusted serialized headers. */
    public RecoveryResult recoverRaw(ConsumerRecord<byte[], byte[]> original, TransferMessageIdentity identity,
                                     TransferDltErrorCode finalErrorCode, UUID knownRequestId,
                                     int attemptCount) {
        Objects.requireNonNull(original, "original must not be null");
        return recover(original, identity, knownRequestId, finalErrorCode, attemptCount,
                failure -> publisher.publishRaw(original, identity.group(), storedCode(failure), failure.getRequestId()));
    }

    private RecoveryResult recover(ConsumerRecord<?, ?> original, TransferMessageIdentity identity,
                                    UUID knownRequestId, TransferDltErrorCode proposedCode, int attemptCount,
                                    Consumer<AuditLog> publish) {
        checkInterruption();
        Objects.requireNonNull(identity, "identity must not be null");
        Objects.requireNonNull(proposedCode, "finalErrorCode must not be null");
        if (!identity.topic().equals(original.topic()) || identity.partition() != original.partition()
                || identity.offset() != original.offset()) {
            throw new IllegalArgumentException("Message identity does not match the record");
        }
        String group = identity.group();
        // Also validates the original identity and count before accessing DB or Kafka.
        AuditLog proposedFailure = AuditLog.recordMessage(null, knownRequestId, FINAL_FAILURE, "FAILED",
                proposedCode.name(), safeSummary(proposedCode), group, original.topic(), identity.topicId(),
                original.partition(), original.offset(), attemptCount);

        var failureRecord = auditService.findMessage(group, original.topic(), identity.topicId(),
                original.partition(), original.offset(), FINAL_FAILURE);
        var confirmation = auditService.findMessage(group, original.topic(), identity.topicId(),
                original.partition(), original.offset(), DLT_PUBLISHED);

        if (failureRecord.isEmpty() && confirmation.isPresent()) {
            throw new IllegalStateException("DLT confirmation exists without a final failure record");
        }
        if (failureRecord.isPresent()) {
            validateFailure(failureRecord.orElseThrow(), identity, knownRequestId);
            if (confirmation.isPresent()) validateConfirmation(confirmation.orElseThrow(), failureRecord.orElseThrow(), identity);
        }
        checkInterruption();
        transactions.prepare(TransferMessageTransactions.identity(proposedFailure));
        var decision = transactions.recordFailure(failureRecord.orElse(proposedFailure));
        if (decision.isEmpty()) {
            if (failureRecord.isPresent()) throw new IllegalStateException("Completed message has a failure audit");
            checkInterruption();
            return RecoveryResult.ALREADY_COMPLETED;
        }
        AuditLog failure = decision.orElseThrow();
        validateFailure(failure, identity, knownRequestId);

        if (confirmation.isPresent()) {
            validateConfirmation(confirmation.orElseThrow(), failure, identity);
            checkInterruption();
            return RecoveryResult.ALREADY_RECORDED;
        }

        checkInterruption();
        publish.accept(failure); // Publisher returns only after broker acknowledgement.
        checkInterruption();
        AuditLog published = AuditLog.recordMessage(failure.getTransfer(), failure.getRequestId(),
                DLT_PUBLISHED, "SENT", failure.getErrorCode(), null, group, original.topic(), identity.topicId(),
                original.partition(), original.offset(), failure.getAttemptCount());
        AuditLog storedConfirmation = auditService.saveMessage(published);
        validateConfirmation(storedConfirmation, failure, identity);
        checkInterruption();
        // No acknowledge call here: the future Consumer boundary owns offset handling.
        return RecoveryResult.PUBLISHED_AND_RECORDED;
    }

    private void validateFailure(AuditLog failure, TransferMessageIdentity identity, UUID knownRequestId) {
        validateIdentity(failure, identity, FINAL_FAILURE, "FAILED");
        storedCode(failure);
        if (knownRequestId != null && !knownRequestId.equals(failure.getRequestId())) {
            throw new IllegalStateException("Stored failure request ID does not match the message");
        }
    }

    private void validateConfirmation(AuditLog confirmation, AuditLog failure, TransferMessageIdentity identity) {
        validateIdentity(confirmation, identity, DLT_PUBLISHED, "SENT");
        Long failureTransfer = failure.getTransfer() == null ? null : failure.getTransfer().getId();
        Long confirmedTransfer = confirmation.getTransfer() == null ? null : confirmation.getTransfer().getId();
        if (!Objects.equals(confirmation.getRequestId(), failure.getRequestId())
                || !Objects.equals(confirmedTransfer, failureTransfer)
                || !Objects.equals(confirmation.getErrorCode(), failure.getErrorCode())
                || !Objects.equals(confirmation.getAttemptCount(), failure.getAttemptCount())
                || confirmation.getErrorMessage() != null) {
            throw new IllegalStateException("DLT confirmation does not match the final failure decision");
        }
    }

    private void validateIdentity(AuditLog record, TransferMessageIdentity identity, String eventType, String status) {
        if (record == null
                || !Objects.equals(record.getConsumerGroup(), identity.group())
                || !Objects.equals(record.getSourceTopic(), identity.topic())
                || !Objects.equals(record.getSourceTopicId(), identity.topicId())
                || !Objects.equals(record.getSourcePartition(), identity.partition())
                || !Objects.equals(record.getSourceOffset(), identity.offset())
                || !eventType.equals(record.getEventType())
                || !status.equals(record.getProcessingStatus())
                || record.getAttemptCount() == null || record.getAttemptCount() < 1) {
            throw new IllegalStateException("Invalid stored recovery audit record");
        }
    }

    private static TransferDltErrorCode storedCode(AuditLog failure) {
        try {
            return TransferDltErrorCode.valueOf(failure.getErrorCode());
        } catch (IllegalArgumentException | NullPointerException exception) {
            // Do not echo persisted/free-form text in exceptions or logs.
            throw new IllegalStateException("Unsupported stored recovery error code");
        }
    }

    private static String safeSummary(TransferDltErrorCode code) {
        return switch (code) {
            case INVALID_MESSAGE -> "Message could not be deserialized";
            case ACCOUNT_NOT_FOUND -> "Account does not exist";
            case INSUFFICIENT_BALANCE -> "Insufficient account balance";
            case BALANCE_LIMIT_EXCEEDED -> "Target account balance limit exceeded";
            case REQUEST_CONFLICT -> "Request conflicts with an existing completed transfer";
            case RETRIES_EXHAUSTED -> "Retry attempts exhausted";
        };
    }

    private static void checkInterruption() {
        if (Thread.currentThread().isInterrupted()) {
            throw new IllegalStateException("Recovery interrupted", new InterruptedException());
        }
    }
}
