package com.example.realtime.account.domain;

import com.example.realtime.account.exception.BalanceLimitExceededException;
import com.example.realtime.account.exception.InsufficientBalanceException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    @Test
    void amountIsWithdrawnFromBalance() {
        Account account = Account.create("account-001", new BigDecimal("10000.00"));

        account.withdraw(new BigDecimal("3000.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("7000.00");
    }

    @Test
    void entireBalanceCanBeWithdrawn() {
        Account account = Account.create("account-001", new BigDecimal("10000.00"));

        account.withdraw(new BigDecimal("10000.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void insufficientBalanceIsRejectedWithoutChangingBalance() {
        Account account = Account.create("account-001", new BigDecimal("10000.00"));

        assertThatThrownBy(() -> account.withdraw(new BigDecimal("10000.01")))
                .isInstanceOf(InsufficientBalanceException.class)
                .hasMessage("잔액이 부족합니다.");
        assertThat(account.getBalance()).isEqualByComparingTo("10000.00");
    }

    @Test
    void amountIsDepositedIntoBalance() {
        Account account = Account.create("account-001", new BigDecimal("10000.00"));

        account.deposit(new BigDecimal("2500.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("12500.00");
    }

    @Test
    void zeroWithdrawalIsRejectedWithoutChangingBalance() {
        Account account = Account.create("account-001", new BigDecimal("10000.00"));

        assertThatThrownBy(() -> account.withdraw(BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must be positive");
        assertThat(account.getBalance()).isEqualByComparingTo("10000.00");
    }

    @Test
    void negativeDepositIsRejectedWithoutChangingBalance() {
        Account account = Account.create("account-001", new BigDecimal("10000.00"));

        assertThatThrownBy(() -> account.deposit(new BigDecimal("-1.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .isNotInstanceOf(BalanceLimitExceededException.class)
                .hasMessage("amount must be positive");
        assertThat(account.getBalance()).isEqualByComparingTo("10000.00");
    }

    @Test
    void withdrawalWithMoreThanTwoEffectiveFractionDigitsIsRejected() {
        Account account = Account.create("account-001", new BigDecimal("10000.00"));

        assertThatThrownBy(() -> account.withdraw(new BigDecimal("1.001")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must not exceed 2 fraction digits");
        assertThat(account.getBalance()).isEqualByComparingTo("10000.00");
    }

    @Test
    void depositResultExceedingBalanceLimitIsRejectedWithoutChangingBalance() {
        Account account = Account.create(
                "account-001",
                new BigDecimal("99999999999999999.99")
        );

        assertThatThrownBy(() -> account.deposit(new BigDecimal("0.01")))
                .isInstanceOf(BalanceLimitExceededException.class)
                .hasMessage("balance must not exceed 17 integer digits");
        assertThat(account.getBalance())
                .isEqualByComparingTo("99999999999999999.99");
    }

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
