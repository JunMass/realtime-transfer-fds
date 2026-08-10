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
}
