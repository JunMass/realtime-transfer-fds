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
import java.time.Duration;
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

    @Column(name = "fds_started_at")
    private Instant fdsStartedAt;

    @Column(name = "fds_lease_until")
    private Instant fdsLeaseUntil;

    @Column(name = "fds_next_retry_at")
    private Instant fdsNextRetryAt;

    @Column(name = "fds_manual_used", nullable = false)
    private boolean fdsManualUsed;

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

    public void complete(Instant databaseTime) {
        if (status != TransferStatus.REQUESTED) {
            throw new InvalidTransferStateException();
        }

        completedAt = Objects.requireNonNull(databaseTime, "databaseTime");
        status = TransferStatus.COMPLETED;
    }

    @PrePersist
    private void onCreate() {
        Instant now = completedAt != null ? completedAt : Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    /** Called while holding the transfer row lock. */
    public boolean beginFds(Instant now, Duration leaseDuration) {
        validateLease(now, leaseDuration);
        if (status != TransferStatus.COMPLETED) throw new InvalidTransferStateException();
        if (fdsStatus != FdsStatus.PENDING) return false;
        return startFds(now, leaseDuration);
    }

    private void validateLease(Instant now, Duration leaseDuration) {
        Objects.requireNonNull(now, "now");
        if (leaseDuration == null || leaseDuration.isNegative() || leaseDuration.isZero()
                || leaseDuration.compareTo(Duration.ofDays(1)) > 0
                || !leaseDuration.equals(Duration.ofMillis(leaseDuration.toMillis()))) {
            throw new IllegalArgumentException("Lease must be positive whole milliseconds, at most one day");
        }
    }

    private boolean startFds(Instant now, Duration leaseDuration) {
        Instant leaseUntil = now.plus(leaseDuration);
        fdsAttemptCount = Math.incrementExact(fdsAttemptCount);
        fdsStatus = FdsStatus.PROCESSING;
        fdsFailureReason = null;
        fdsStartedAt = now;
        fdsLeaseUntil = leaseUntil;
        fdsNextRetryAt = null;
        return true;
    }

    /** Recheck eligibility under the row lock; does not execute settlement or reset attempts. */
    public boolean claimFds(Instant now, Duration lease, Duration pendingGrace,
                            Duration allowedLateness, int maxAttempts, boolean recovery) {
        validateLease(now, lease);
        if (pendingGrace == null || pendingGrace.isNegative() || allowedLateness == null
                || allowedLateness.isNegative() || allowedLateness.isZero() || maxAttempts < 1) {
            throw new IllegalArgumentException("Invalid FDS claim policy");
        }
        if (status != TransferStatus.COMPLETED || completedAt == null) throw new InvalidTransferStateException();
        boolean expired = fdsStatus == FdsStatus.PROCESSING && fdsStartedAt != null
                && fdsLeaseUntil != null && !now.isBefore(fdsLeaseUntil);
        boolean retryDue = fdsStatus == FdsStatus.FAILED && FdsFailure.isRetryableCode(fdsFailureReason)
                && fdsNextRetryAt != null && !now.isBefore(fdsNextRetryAt);
        if (fdsManualUsed) {
            if (expired) return rejectFds(FdsFailure.FDS_LEASE_EXPIRED.name());
            return false;
        }
        if (fdsStatus != FdsStatus.PENDING && (!recovery || !expired && !retryDue)) return false;
        if (fdsStatus == FdsStatus.PENDING && recovery && now.isBefore(completedAt.plus(pendingGrace))) return false;
        if (now.isBefore(completedAt)) return rejectFds(FdsFailure.FDS_EVENT_IN_FUTURE.name());
        if (now.isAfter(completedAt.plus(allowedLateness))) return rejectFds(FdsFailure.FDS_EVENT_TOO_OLD.name());
        if (fdsAttemptCount >= maxAttempts) {
            return rejectFds(expired ? FdsFailure.FDS_LEASE_EXPIRED.name()
                    : fdsFailureReason != null ? fdsFailureReason : FdsFailure.FDS_ATTEMPTS_EXHAUSTED.name());
        }
        return startFds(now, lease);
    }

    private boolean rejectFds(String code) {
        fdsStatus = FdsStatus.FAILED;
        fdsFailureReason = code;
        fdsNextRetryAt = null;
        return false;
    }

    /** One lifetime manual attempt; caller holds the same row lock as automatic recovery. */
    public boolean claimManualFds(Instant now, Duration lease, Duration allowedLateness, int maxAttempts) {
        validateLease(now, lease);
        if (allowedLateness == null || allowedLateness.isNegative() || allowedLateness.isZero() || maxAttempts < 1) {
            throw new IllegalArgumentException("Invalid manual recovery policy");
        }
        if (fdsManualUsed || status != TransferStatus.COMPLETED || completedAt == null
                || fdsStatus != FdsStatus.FAILED || !FdsFailure.isRetryableCode(fdsFailureReason)
                || fdsAttemptCount < maxAttempts || fdsNextRetryAt != null
                || fdsStartedAt == null || fdsLeaseUntil == null
                || now.isBefore(completedAt) || now.isAfter(completedAt.plus(allowedLateness))) return false;
        startFds(now, lease);
        fdsManualUsed = true;
        return true;
    }

    public boolean isFdsManualUsed() { return fdsManualUsed; }

    public boolean ownsFdsAttempt(int attempt, Instant now) {
        Objects.requireNonNull(now, "now");
        return fdsStatus == FdsStatus.PROCESSING && fdsAttemptCount == attempt
                && fdsStartedAt != null && !now.isBefore(fdsStartedAt)
                && fdsLeaseUntil != null && now.isBefore(fdsLeaseUntil);
    }

    public void finishFds(int attempt, Instant now, String failureCode, Instant nextRetryAt) {
        if (!ownsFdsAttempt(attempt, now)) throw new IllegalStateException("FDS attempt no longer owns transfer");
        if (failureCode != null && !failureCode.matches("FDS_[A-Z_]{1,100}")) {
            throw new IllegalArgumentException("Invalid FDS failure code");
        }
        if (nextRetryAt != null && (fdsManualUsed || failureCode == null || !nextRetryAt.isAfter(now))) {
            throw new IllegalArgumentException("Retry requires failure and a future retry time");
        }
        fdsStatus = failureCode == null ? FdsStatus.COMPLETED : FdsStatus.FAILED;
        fdsFailureReason = failureCode;
        fdsNextRetryAt = nextRetryAt;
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

    public Instant getFdsStartedAt() { return fdsStartedAt; }

    public Instant getFdsLeaseUntil() { return fdsLeaseUntil; }

    public Instant getFdsNextRetryAt() { return fdsNextRetryAt; }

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
