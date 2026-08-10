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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
