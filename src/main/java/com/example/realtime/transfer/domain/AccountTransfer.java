package com.example.realtime.transfer.domain;

import com.example.realtime.account.domain.Account;
import com.example.realtime.common.domain.MoneyValidator;
import com.example.realtime.transfer.exception.InvalidTransferStateException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "account_transfer",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_account_transfer_request_id",
                columnNames = "request_id"
        )
)
public class AccountTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_account_id", nullable = false)
    private Account sourceAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_account_id", nullable = false)
    private Account targetAccount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransferStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "fds_status", nullable = false, length = 20)
    private FdsStatus fdsStatus;

    @Column(name = "fds_attempt_count", nullable = false)
    private int fdsAttemptCount;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "fds_failure_reason", length = 500)
    private String fdsFailureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AccountTransfer() {
    }

    private AccountTransfer(
            UUID requestId,
            Account sourceAccount,
            Account targetAccount,
            BigDecimal amount
    ) {
        this.requestId = Objects.requireNonNull(requestId, "requestId must not be null");
        this.sourceAccount = Objects.requireNonNull(sourceAccount, "sourceAccount must not be null");
        this.targetAccount = Objects.requireNonNull(targetAccount, "targetAccount must not be null");
        MoneyValidator.validate(amount, "amount");

        if (sourceAccount == targetAccount
                || sourceAccount.getId() != null && sourceAccount.getId().equals(targetAccount.getId())) {
            throw new IllegalArgumentException("sourceAccount and targetAccount must be different");
        }
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }

        this.amount = amount;
        this.status = TransferStatus.REQUESTED;
        this.fdsStatus = FdsStatus.PENDING;
        this.fdsAttemptCount = 0;
    }

    public static AccountTransfer request(
            UUID requestId,
            Account sourceAccount,
            Account targetAccount,
            BigDecimal amount
    ) {
        return new AccountTransfer(requestId, sourceAccount, targetAccount, amount);
    }

    public void complete() {
        if (status != TransferStatus.REQUESTED) {
            throw new InvalidTransferStateException();
        }

        status = TransferStatus.COMPLETED;
        completedAt = Instant.now();
    }

    @PrePersist
    private void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    /** Called while holding the transfer row lock. Only the initial attempt is enabled here. */
    public boolean beginFds() {
        if (status != TransferStatus.COMPLETED) {
            throw new InvalidTransferStateException();
        }
        if (fdsStatus != FdsStatus.PENDING) return false;
        fdsAttemptCount = Math.incrementExact(fdsAttemptCount);
        fdsStatus = FdsStatus.PROCESSING;
        fdsFailureReason = null;
        return true;
    }

    public boolean ownsFdsAttempt(int attempt) {
        return fdsStatus == FdsStatus.PROCESSING && fdsAttemptCount == attempt;
    }

    public void finishFds(int attempt, String failureCode) {
        if (!ownsFdsAttempt(attempt)) throw new IllegalStateException("FDS attempt no longer owns transfer");
        if (failureCode != null && !failureCode.matches("FDS_[A-Z_]{1,100}")) {
            throw new IllegalArgumentException("Invalid FDS failure code");
        }
        fdsStatus = failureCode == null ? FdsStatus.COMPLETED : FdsStatus.FAILED;
        fdsFailureReason = failureCode;
    }

    @PreUpdate
    private void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public Account getSourceAccount() {
        return sourceAccount;
    }

    public Account getTargetAccount() {
        return targetAccount;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public FdsStatus getFdsStatus() {
        return fdsStatus;
    }

    public int getFdsAttemptCount() {
        return fdsAttemptCount;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public String getFdsFailureReason() {
        return fdsFailureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
