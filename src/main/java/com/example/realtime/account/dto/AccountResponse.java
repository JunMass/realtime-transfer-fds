package com.example.realtime.account.dto;

import com.example.realtime.account.domain.Account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public record AccountResponse(
        Long id,
        String accountNumber,
        BigDecimal balance,
        Instant createdAt,
        Instant updatedAt
) {

    public static AccountResponse from(Account account) {
        Objects.requireNonNull(account, "account must not be null");

        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getBalance(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }
}
