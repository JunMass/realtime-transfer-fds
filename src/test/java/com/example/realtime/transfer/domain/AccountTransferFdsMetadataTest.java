package com.example.realtime.transfer.domain;

import com.example.realtime.account.domain.Account;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class AccountTransferFdsMetadataTest {
    final Instant now = Instant.parse("2026-09-27T00:00:00Z");
    final Duration lease = Duration.ofSeconds(60);

    @Test void initialAttemptRecordsLeaseAndDoesNotRestartProcessing() {
        var transfer = completed();
        assertThat(transfer.getFdsStartedAt()).isNull();
        assertThat(transfer.beginFds(now, lease)).isTrue();
        assertThat(transfer.getFdsStartedAt()).isEqualTo(now);
        assertThat(transfer.getFdsLeaseUntil()).isEqualTo(now.plus(lease));
        assertThat(transfer.getFdsNextRetryAt()).isNull();
        assertThat(transfer.beginFds(now.plusSeconds(2), lease)).isFalse();
        assertThat(transfer.getFdsAttemptCount()).isEqualTo(1);
        assertThat(transfer.getFdsLeaseUntil()).isEqualTo(now.plus(lease));
    }

    @Test void ownershipRejectsWrongAttemptClockReversalAndExactExpiry() {
        var transfer = completed();
        transfer.beginFds(now, lease);
        assertThat(transfer.ownsFdsAttempt(1, now)).isTrue();
        assertThat(transfer.ownsFdsAttempt(1, now.plusMillis(59999))).isTrue();
        assertThat(transfer.ownsFdsAttempt(1, now.plusSeconds(60))).isFalse();
        assertThat(transfer.ownsFdsAttempt(1, now.plusSeconds(61))).isFalse();
        assertThat(transfer.ownsFdsAttempt(1, now.minusMillis(1))).isFalse();
        assertThat(transfer.ownsFdsAttempt(2, now)).isFalse();
        assertThatThrownBy(() -> transfer.finishFds(1, now.plusSeconds(60), null, null))
                .isInstanceOf(IllegalStateException.class);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
    }

    @Test void legacyProcessingWithoutLeaseIsNotOwnedOrRestarted() {
        var transfer = completed();
        ReflectionTestUtils.setField(transfer, "fdsStatus", FdsStatus.PROCESSING);
        ReflectionTestUtils.setField(transfer, "fdsAttemptCount", 1);
        assertThat(transfer.ownsFdsAttempt(1, now)).isFalse();
        assertThat(transfer.beginFds(now, lease)).isFalse();
        assertThatThrownBy(() -> transfer.finishFds(1, now, "FDS_PROCESSING_FAILED", null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test void successfulAndTerminalFailedAttemptsHaveNoScheduledRetry() {
        var success = completed();
        success.beginFds(now, lease);
        success.finishFds(1, now.plusSeconds(1), null, null);
        assertThat(success.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(success.getFdsNextRetryAt()).isNull();
        assertThat(success.getFdsStartedAt()).isEqualTo(now);
        assertThat(success.ownsFdsAttempt(1, now.plusSeconds(2))).isFalse();
        var failure = completed();
        failure.beginFds(now, lease);
        failure.finishFds(1, now.plusSeconds(1), "FDS_INSUFFICIENT_HISTORY", null);
        assertThat(failure.getFdsStatus()).isEqualTo(FdsStatus.FAILED);
        assertThat(failure.getFdsNextRetryAt()).isNull();
        assertThat(failure.getStatus()).isEqualTo(TransferStatus.COMPLETED);
    }

    @Test void failureCanRecordFutureRetryWithoutStartingIt() {
        var transfer = completed();
        transfer.beginFds(now, lease);
        transfer.finishFds(1, now.plusSeconds(1), "FDS_REDIS_UNAVAILABLE", now.plusSeconds(31));
        assertThat(transfer.getFdsNextRetryAt()).isEqualTo(now.plusSeconds(31));
        assertThat(transfer.getFdsAttemptCount()).isEqualTo(1);
        assertThat(transfer.beginFds(now.plusSeconds(31), lease)).isFalse();
    }

    @Test void invalidFinishDoesNotMutateProcessing() {
        var transfer = completed();
        transfer.beginFds(now, lease);
        assertThatThrownBy(() -> transfer.finishFds(1, now, null, now.plusSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> transfer.finishFds(1, now, "FDS_REDIS_UNAVAILABLE", now))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> transfer.finishFds(1, now, "secret=value", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
        assertThat(transfer.getFdsNextRetryAt()).isNull();
    }

    @Test void invalidLeaseAndAttemptOverflowDoNotPartiallyMutate() {
        var transfer = completed();
        for (Duration invalid : new Duration[]{Duration.ZERO, Duration.ofSeconds(-1), Duration.ofNanos(1), Duration.ofDays(2)}) {
            assertThatThrownBy(() -> transfer.beginFds(now, invalid)).isInstanceOf(IllegalArgumentException.class);
        }
        ReflectionTestUtils.setField(transfer, "fdsAttemptCount", Integer.MAX_VALUE);
        assertThatThrownBy(() -> transfer.beginFds(now, lease)).isInstanceOf(ArithmeticException.class);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PENDING);
        assertThat(transfer.getFdsStartedAt()).isNull();
        assertThat(transfer.getFdsLeaseUntil()).isNull();
    }

    AccountTransfer completed() {
        var transfer = AccountTransfer.request(UUID.randomUUID(), Account.create("source", BigDecimal.TEN),
                Account.create("target", BigDecimal.ZERO), BigDecimal.ONE);
        transfer.complete(now);
        return transfer;
    }
}
