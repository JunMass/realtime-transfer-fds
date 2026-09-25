package com.example.realtime.audit.service;

import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.exception.AuditRecordConflictException;
import com.example.realtime.audit.repository.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;

@Service
public class AuditLogService {

    private final AuditLogRepository repository;

    public AuditLogService(AuditLogRepository repository) {
        this.repository = repository;
    }

    /** Call after the settlement outcome has been resolved; never treats a DB error as success. */
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public AuditLog saveMessage(AuditLog audit) {
        return persistMessage(audit);
    }

    /** Final failure and message terminal state must commit in the caller's protected transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuditLog saveMessageInCurrentTransaction(AuditLog audit) {
        return persistMessage(audit);
    }

    private AuditLog persistMessage(AuditLog audit) {
        Objects.requireNonNull(audit, "audit must not be null");
        // Reject the legacy creation path, whose message metadata is intentionally absent.
        AuditLog.recordMessage(audit.getTransfer(), audit.getRequestId(), audit.getEventType(),
                audit.getProcessingStatus(), audit.getErrorCode(), audit.getErrorMessage(),
                audit.getConsumerGroup(), audit.getSourceTopic(), audit.getSourcePartition(),
                audit.getSourceOffset(), audit.getAttemptCount());
        if (audit.getTransfer() != null && audit.getTransfer().getId() == null) {
            throw new IllegalArgumentException("transfer must already be persisted");
        }

        repository.insertMessageIfAbsent(audit);
        // A separate statement under READ_COMMITTED sees the winner of a concurrent insert.
        AuditLog stored = repository
                .findByConsumerGroupAndSourceTopicAndSourcePartitionAndSourceOffsetAndEventType(
                        audit.getConsumerGroup(), audit.getSourceTopic(), audit.getSourcePartition(),
                        audit.getSourceOffset(), audit.getEventType())
                .orElseThrow(() -> new IllegalStateException("Audit record missing after insert"));
        if (!sameDecision(stored, audit)) {
            throw new AuditRecordConflictException();
        }
        return stored;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true, timeout = 10)
    public Optional<AuditLog> findMessage(String consumerGroup, String sourceTopic,
                                        Integer sourcePartition, Long sourceOffset, String eventType) {
        // Reuse the message identity contract without permitting legacy NULL identity lookups.
        AuditLog.recordMessage(null, null, eventType, "LOOKUP", null, null,
                consumerGroup, sourceTopic, sourcePartition, sourceOffset, 1);
        return repository.findByConsumerGroupAndSourceTopicAndSourcePartitionAndSourceOffsetAndEventType(
                consumerGroup, sourceTopic, sourcePartition, sourceOffset, eventType);
    }

    private boolean sameDecision(AuditLog stored, AuditLog requested) {
        Long storedTransferId = stored.getTransfer() == null ? null : stored.getTransfer().getId();
        Long requestedTransferId = requested.getTransfer() == null ? null : requested.getTransfer().getId();
        return Objects.equals(storedTransferId, requestedTransferId)
                && Objects.equals(stored.getRequestId(), requested.getRequestId())
                && Objects.equals(stored.getProcessingStatus(), requested.getProcessingStatus())
                && Objects.equals(stored.getErrorCode(), requested.getErrorCode())
                && Objects.equals(stored.getErrorMessage(), requested.getErrorMessage())
                && Objects.equals(stored.getAttemptCount(), requested.getAttemptCount());
    }
}
