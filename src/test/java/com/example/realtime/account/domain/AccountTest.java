package com.example.realtime.account.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    @Test
    void balanceWithMoreThanTwoEffectiveFractionDigitsIsRejected() {
        assertThatThrownBy(() -> Account.create("account-001", new BigDecimal("100.999")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("balance must not exceed 2 fraction digits");
    }

    @Test
    void balanceWithMoreThanSeventeenIntegerDigitsIsRejected() {
        assertThatThrownBy(() -> Account.create(
                "account-001",
                new BigDecimal("100000000000000000.00")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("balance must not exceed 17 integer digits");
    }

    @Test
    void insignificantTrailingZerosAreAccepted() {
        Account account = Account.create("account-001", new BigDecimal("100.1200"));

        assertThat(account.getBalance()).isEqualByComparingTo("100.1200");
    }
}
