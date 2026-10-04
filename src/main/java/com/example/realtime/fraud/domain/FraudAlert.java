package com.example.realtime.fraud.domain;

import com.example.realtime.account.domain.Account;
import com.example.realtime.transfer.domain.AccountTransfer;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@Entity
@Table(
        name = "fraud_alert",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_fraud_alert_transfer_rule",
                columnNames = {"transfer_id", "rule_code"}
        )
)
public class FraudAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transfer_id", nullable = false)
    private AccountTransfer transfer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(name = "rule_code", nullable = false, length = 50)
    private String ruleCode;

    @Column(name = "risk_score", nullable = false)
    private int riskScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> evidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_status", nullable = false, length = 20)
    private NotificationStatus notificationStatus;

    @Column(name = "notification_attempt_count", nullable = false)
    private int notificationAttemptCount;
    @Column(name = "notification_started_at")
    private Instant notificationStartedAt;
    @Column(name = "notification_lease_until")
    private Instant notificationLeaseUntil;
    @Column(name = "notification_next_retry_at")
    private Instant notificationNextRetryAt;
    @Enumerated(EnumType.STRING)
    @Column(name = "notification_failure_code", length = 40)
    private NotificationFailure notificationFailure;
    @Column(name = "notification_sent_at")
    private Instant notificationSentAt;
    @Column(name = "notification_manual_used", nullable = false)
    private boolean notificationManualUsed;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FraudAlert() {
    }

    private FraudAlert(
            AccountTransfer transfer,
            Account account,
            String ruleCode,
            int riskScore,
            Map<String, Object> evidence
    ) {
        this.transfer = Objects.requireNonNull(transfer, "transfer must not be null");
        this.account = Objects.requireNonNull(account, "account must not be null");
        if (ruleCode == null || ruleCode.isBlank()) {
            throw new IllegalArgumentException("ruleCode must not be blank");
        }
        if (ruleCode.length() > 50) {
            throw new IllegalArgumentException("ruleCode must not exceed 50 characters");
        }
        if (riskScore < 0 || riskScore > 100) {
            throw new IllegalArgumentException("riskScore must be between 0 and 100");
        }

        this.ruleCode = ruleCode;
        this.riskScore = riskScore;
        this.evidence = new LinkedHashMap<>(Objects.requireNonNull(evidence, "evidence must not be null"));
        this.status = AlertStatus.OPEN;
        this.notificationStatus = NotificationStatus.PENDING;
    }

    public static FraudAlert open(
            AccountTransfer transfer,
            Account account,
            String ruleCode,
            int riskScore,
            Map<String, Object> evidence
    ) {
        return new FraudAlert(transfer, account, ruleCode, riskScore, evidence);
    }

    @PrePersist
    private void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    private void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public AccountTransfer getTransfer() {
        return transfer;
    }

    public Account getAccount() {
        return account;
    }

    public String getRuleCode() {
        return ruleCode;
    }

    public int getRiskScore() {
        return riskScore;
    }

    public Map<String, Object> getEvidence() {
        return Collections.unmodifiableMap(evidence);
    }

    public AlertStatus getStatus() {
        return status;
    }

    public NotificationStatus getNotificationStatus() {
        return notificationStatus;
    }

    /** Caller must hold the row lock and check destination eligibility using DB time. */
    public boolean claimNotification(Instant now, Duration lease, int maxAttempts) {
        Objects.requireNonNull(now, "now");
        if (lease == null || lease.isNegative() || lease.isZero()
                || lease.compareTo(Duration.ofDays(1)) > 0
                || !lease.equals(Duration.ofMillis(lease.toMillis())) || maxAttempts < 1) {
            throw new IllegalArgumentException("Invalid notification claim policy");
        }
        boolean due = notificationStatus == NotificationStatus.FAILED
                && notificationFailure != null && notificationFailure.retryable()
                && notificationNextRetryAt != null && !now.isBefore(notificationNextRetryAt);
        if (notificationManualUsed || notificationAttemptCount >= maxAttempts
                || (notificationStatus != NotificationStatus.PENDING && !due)) return false;
        Instant until = now.plus(lease);
        int next = Math.incrementExact(notificationAttemptCount);
        notificationAttemptCount = next;
        notificationStartedAt = now;
        notificationLeaseUntil = until;
        notificationNextRetryAt = null;
        notificationFailure = null;
        notificationStatus = NotificationStatus.PROCESSING;
        return true;
    }

    /** One additional operator-approved attempt; never reset the automatic budget. */
    public boolean claimNotificationManually(Instant now, Duration lease) {
        Objects.requireNonNull(now, "now");
        if (lease == null || lease.isNegative() || lease.isZero() || lease.compareTo(Duration.ofDays(1)) > 0
                || !lease.equals(Duration.ofMillis(lease.toMillis()))) {
            throw new IllegalArgumentException("Invalid notification lease");
        }
        if (notificationStatus != NotificationStatus.FAILED || notificationManualUsed
                || notificationNextRetryAt != null) return false;
        Instant until = now.plus(lease);
        int next = Math.incrementExact(notificationAttemptCount);
        notificationAttemptCount = next;
        notificationManualUsed = true;
        notificationStartedAt = now;
        notificationLeaseUntil = until;
        notificationNextRetryAt = null;
        notificationFailure = null;
        notificationStatus = NotificationStatus.PROCESSING;
        return true;
    }

    public boolean ownsNotificationAttempt(int attempt, Instant now) {
        Objects.requireNonNull(now, "now");
        return notificationStatus == NotificationStatus.PROCESSING && attempt > 0
                && notificationAttemptCount == attempt && notificationStartedAt != null
                && notificationLeaseUntil != null && !now.isBefore(notificationStartedAt)
                && now.isBefore(notificationLeaseUntil);
    }

    public void markNotificationSent(int attempt, Instant now) {
        requireNotificationOwner(attempt, now);
        notificationStatus = NotificationStatus.SENT;
        notificationSentAt = now;
        notificationFailure = null;
        notificationNextRetryAt = null;
    }

    public void failNotification(int attempt, Instant now, NotificationFailure failure,
                                 Instant retryAt, int maxAttempts) {
        requireNotificationOwner(attempt, now);
        validateNotificationRetry(now, failure, retryAt, maxAttempts);
        notificationStatus = NotificationStatus.FAILED;
        notificationFailure = failure;
        notificationNextRetryAt = retryAt;
    }

    /** Only closes expiry; a later claim must wait until retryAt. No HTTP is executed here. */
    public boolean expireNotification(Instant now, Instant retryAt, int maxAttempts) {
        Objects.requireNonNull(now, "now");
        if (notificationStatus != NotificationStatus.PROCESSING || notificationLeaseUntil == null
                || now.isBefore(notificationLeaseUntil)) return false;
        validateNotificationRetry(now, NotificationFailure.OUTCOME_UNKNOWN, retryAt, maxAttempts);
        notificationStatus = NotificationStatus.FAILED;
        notificationFailure = NotificationFailure.OUTCOME_UNKNOWN;
        notificationNextRetryAt = retryAt;
        return true;
    }

    private void validateNotificationRetry(Instant now, NotificationFailure failure,
                                            Instant retryAt, int maxAttempts) {
        Objects.requireNonNull(failure, "failure");
        if (maxAttempts < 1 || (retryAt != null && (!retryAt.isAfter(now) || !failure.retryable()
                || notificationManualUsed || notificationAttemptCount >= maxAttempts))) {
            throw new IllegalArgumentException("Invalid notification retry");
        }
    }

    private void requireNotificationOwner(int attempt, Instant now) {
        if (!ownsNotificationAttempt(attempt, now)) {
            throw new IllegalStateException("Notification attempt no longer owns alert");
        }
    }

    public int getNotificationAttemptCount() { return notificationAttemptCount; }
    public Instant getNotificationStartedAt() { return notificationStartedAt; }
    public Instant getNotificationLeaseUntil() { return notificationLeaseUntil; }
    public Instant getNotificationNextRetryAt() { return notificationNextRetryAt; }
    public NotificationFailure getNotificationFailure() { return notificationFailure; }
    public Instant getNotificationSentAt() { return notificationSentAt; }
    public boolean isNotificationManualUsed() { return notificationManualUsed; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
