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
        Instant databaseTime = Instant.parse("2026-09-26T00:10:00.123456Z");

        transfer.complete(databaseTime);

        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(transfer.getCompletedAt()).isEqualTo(databaseTime);
    }

    @Test
    void missingDatabaseTimeCannotPartiallyCompleteTransfer() {
        AccountTransfer transfer = createTransfer();
        assertThatThrownBy(() -> transfer.complete(null)).isInstanceOf(NullPointerException.class);
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.REQUESTED);
        assertThat(transfer.getCompletedAt()).isNull();
    }

    @Test
    void completingTransferKeepsFdsPending() {
        AccountTransfer transfer = createTransfer();

        transfer.complete(Instant.EPOCH);

        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PENDING);
        assertThat(transfer.getFdsAttemptCount()).isZero();
        assertThat(transfer.getFdsFailureReason()).isNull();
    }

    @Test
    void completedTransferCannotBeCompletedAgain() {
        AccountTransfer transfer = createTransfer();
        transfer.complete(Instant.EPOCH);
        Instant firstCompletedAt = transfer.getCompletedAt();

        assertThatThrownBy(() -> transfer.complete(Instant.EPOCH.plusSeconds(1)))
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
