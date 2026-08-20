package com.example.realtime.transfer.domain;

import com.example.realtime.account.domain.Account;
import com.example.realtime.transfer.exception.InvalidTransferStateException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTransferTest {

    @Test
    void requestedTransferCanBeCompleted() {
        AccountTransfer transfer = createTransfer();
        Instant beforeCompletion = Instant.now();

        transfer.complete();

        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(transfer.getCompletedAt())
                .isBetween(beforeCompletion, Instant.now());
    }

    @Test
    void completingTransferKeepsFdsPending() {
        AccountTransfer transfer = createTransfer();

        transfer.complete();

        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PENDING);
        assertThat(transfer.getFdsAttemptCount()).isZero();
        assertThat(transfer.getFdsFailureReason()).isNull();
    }

    @Test
    void completedTransferCannotBeCompletedAgain() {
        AccountTransfer transfer = createTransfer();
        transfer.complete();
        Instant firstCompletedAt = transfer.getCompletedAt();

        assertThatThrownBy(transfer::complete)
                .isInstanceOf(InvalidTransferStateException.class)
                .hasMessage("이체 상태를 변경할 수 없습니다.");
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(transfer.getCompletedAt()).isEqualTo(firstCompletedAt);
    }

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

    private AccountTransfer createTransfer() {
        Account source = Account.create("source", new BigDecimal("10000.00"));
        Account target = Account.create("target", new BigDecimal("5000.00"));

        return AccountTransfer.request(
                UUID.randomUUID(),
                source,
                target,
                new BigDecimal("3000.00")
        );
    }
}
