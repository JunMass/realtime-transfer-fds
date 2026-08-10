package com.example.realtime.transfer.domain;

import com.example.realtime.account.domain.Account;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTransferTest {

    @Test
    void amountWithMoreThanTwoEffectiveFractionDigitsIsRejected() {
        Account source = Account.create("source", new BigDecimal("10000.00"));
        Account target = Account.create("target", new BigDecimal("10000.00"));

        assertThatThrownBy(() -> AccountTransfer.request(
                UUID.randomUUID(),
                source,
                target,
                new BigDecimal("0.001")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must not exceed 2 fraction digits");
    }
}
