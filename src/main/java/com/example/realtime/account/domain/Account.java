package com.example.realtime.account.domain;

import com.example.realtime.account.exception.BalanceLimitExceededException;
import com.example.realtime.account.exception.InsufficientBalanceException;
import com.example.realtime.common.domain.MoneyValidator;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "account",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_account_account_number",
                columnNames = "account_number"
        )
)
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_number", nullable = false, length = 50)
    private String accountNumber;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Account() {
    }

    private Account(String accountNumber, BigDecimal balance) {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException("accountNumber must not be blank");
        }
        if (accountNumber.length() > 50) {
            throw new IllegalArgumentException("accountNumber must not exceed 50 characters");
        }
        MoneyValidator.validate(balance, "balance");
        if (balance.signum() < 0) {
            throw new IllegalArgumentException("balance must not be negative");
        }

        this.accountNumber = accountNumber;
        this.balance = balance;
    }

    public static Account create(String accountNumber, BigDecimal balance) {
        return new Account(accountNumber, balance);
    }

    public void withdraw(BigDecimal amount) {
        validatePositiveAmount(amount);

        if (balance.compareTo(amount) < 0) {
            throw new InsufficientBalanceException();
        }

        balance = balance.subtract(amount);
    }

    public void deposit(BigDecimal amount) {
        validatePositiveAmount(amount);

        BigDecimal newBalance = balance.add(amount);
        try {
            MoneyValidator.validate(newBalance, "balance");
        } catch (IllegalArgumentException exception) {
            throw new BalanceLimitExceededException(exception);
        }
        balance = newBalance;
    }

    private static void validatePositiveAmount(BigDecimal amount) {
        MoneyValidator.validate(amount, "amount");

        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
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

    public String getAccountNumber() {
        return accountNumber;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
