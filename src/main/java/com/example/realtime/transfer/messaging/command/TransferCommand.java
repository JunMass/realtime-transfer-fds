package com.example.realtime.transfer.messaging.command;

import com.example.realtime.common.domain.MoneyValidator;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

public record TransferCommand(
        UUID requestId,
        Long sourceAccountId,
        Long targetAccountId,
        BigDecimal amount
) {

    public TransferCommand {
        Objects.requireNonNull(requestId, "requestId must not be null");
        Objects.requireNonNull(sourceAccountId, "sourceAccountId must not be null");
        Objects.requireNonNull(targetAccountId, "targetAccountId must not be null");

        if (sourceAccountId <= 0) {
            throw new IllegalArgumentException("sourceAccountId must be positive");
        }
        if (targetAccountId <= 0) {
            throw new IllegalArgumentException("targetAccountId must be positive");
        }
        if (sourceAccountId.equals(targetAccountId)) {
            throw new IllegalArgumentException(
                    "sourceAccountId and targetAccountId must be different"
            );
        }

        MoneyValidator.validate(amount, "amount");

        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }
}