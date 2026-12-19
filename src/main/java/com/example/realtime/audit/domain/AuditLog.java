package com.example.realtime.audit.domain;

import com.example.realtime.transfer.domain.AccountTransfer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_log")
public class AuditLog {

    private static final String PRE_V7_TOPIC_ID = "AAAAAAAAAAAAAAAAAAAAAA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transfer_id")
    private AccountTransfer transfer;

    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(name = "processing_status", nullable = false, length = 30)
    private String processingStatus;

    @Column(name = "error_code", length = 100)
    private String errorCode;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "consumer_group", length = 255)
    private String consumerGroup;

    @Column(name = "source_topic", length = 255)
    private String sourceTopic;

    @Column(name = "source_topic_id", length = 22)
    private String sourceTopicId;

    @Column(name = "source_partition")
    private Integer sourcePartition;

    @Column(name = "source_offset")
    private Long sourceOffset;

    @Column(name = "attempt_count")
    private Integer attemptCount;

    protected AuditLog() {
    }

    private AuditLog(
            AccountTransfer transfer,
            UUID requestId,
            String eventType,
            String processingStatus,
            String errorCode,
            String errorMessage
    ) {
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("eventType must not be blank");
        }
        if (processingStatus == null || processingStatus.isBlank()) {
            throw new IllegalArgumentException("processingStatus must not be blank");
        }

        this.transfer = transfer;
        this.requestId = requestId;
        this.eventType = eventType;
        this.processingStatus = processingStatus;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public static AuditLog record(
            AccountTransfer transfer,
            UUID requestId,
            String eventType,
            String processingStatus,
            String errorCode,
            String errorMessage
    ) {
        return new AuditLog(
                transfer,
                requestId,
                eventType,
                processingStatus,
                errorCode,
                errorMessage
        );
    }

    public static AuditLog recordMessage(
            AccountTransfer transfer,
            UUID requestId,
            String eventType,
            String processingStatus,
            String errorCode,
            String errorMessage,
            String consumerGroup,
            String sourceTopic,
            String sourceTopicId,
            Integer sourcePartition,
            Long sourceOffset,
            Integer attemptCount
    ) {
        validateMessageText(consumerGroup, "consumerGroup");
        validateMessageText(sourceTopic, "sourceTopic");
        // Kafka's base64 topic ID; the zero ID is kept for rows written before V7 recorded topic IDs.
        if (sourceTopicId == null || !sourceTopicId.matches("[A-Za-z0-9_-]{22}")
                || PRE_V7_TOPIC_ID.equals(sourceTopicId)) {
            throw new IllegalArgumentException("sourceTopicId must be a Kafka topic ID");
        }
        if (sourcePartition == null || sourcePartition < 0) {
            throw new IllegalArgumentException("sourcePartition must be non-null and non-negative");
        }
        if (sourceOffset == null || sourceOffset < 0) {
            throw new IllegalArgumentException("sourceOffset must be non-null and non-negative");
        }
        if (attemptCount == null || attemptCount < 1) {
            throw new IllegalArgumentException("attemptCount must be non-null and positive");
        }

        AuditLog auditLog = new AuditLog(
                transfer, requestId, eventType, processingStatus, errorCode, errorMessage
        );
        auditLog.consumerGroup = consumerGroup;
        auditLog.sourceTopic = sourceTopic;
        auditLog.sourceTopicId = sourceTopicId;
        auditLog.sourcePartition = sourcePartition;
        auditLog.sourceOffset = sourceOffset;
        auditLog.attemptCount = attemptCount;
        return auditLog;
    }

    private static void validateMessageText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        if (value.length() > 255) {
            throw new IllegalArgumentException(fieldName + " must not exceed 255 characters");
        }
    }

    @PrePersist
    private void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public AccountTransfer getTransfer() {
        return transfer;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getProcessingStatus() {
        return processingStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getConsumerGroup() {
        return consumerGroup;
    }

    public String getSourceTopic() {
        return sourceTopic;
    }

    public String getSourceTopicId() {
        return sourceTopicId;
    }

    public Integer getSourcePartition() {
        return sourcePartition;
    }

    public Long getSourceOffset() {
        return sourceOffset;
    }

    public Integer getAttemptCount() {
        return attemptCount;
    }
}
