package com.example.realtime.transfer.domain;

import com.example.realtime.account.domain.Account;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class AccountTransferFdsManualTest {
    final Instant now = Instant.parse("2026-09-28T00:00:00Z");
    final Duration lease = Duration.ofSeconds(60);

    AccountTransfer exhausted() {
        var t = AccountTransfer.request(UUID.randomUUID(), Account.create("s", BigDecimal.TEN),
                Account.create("t", BigDecimal.ZERO), BigDecimal.ONE);
        t.complete();
        ReflectionTestUtils.setField(t, "completedAt", now);
        t.beginFds(now, lease);
        ReflectionTestUtils.setField(t, "fdsAttemptCount", 3);
        t.finishFds(3, now.plusSeconds(1), "FDS_REDIS_UNAVAILABLE", null);
        return t;
    }

    @Test void oneManualAttemptDoesNotResetBudgetOrChangeBalances() {
        var t = exhausted();
        assertThat(t.claimManualFds(now.plusSeconds(2), lease, Duration.ofMinutes(5), 3)).isTrue();
        assertThat(t.isFdsManualUsed()).isTrue();
        assertThat(t.getFdsAttemptCount()).isEqualTo(4);
        assertThat(t.ownsFdsAttempt(3, now.plusSeconds(3))).isFalse();
        assertThatThrownBy(() -> t.finishFds(4, now.plusSeconds(3), "FDS_DB_TRANSIENT", now.plusSeconds(33)))
                .isInstanceOf(IllegalArgumentException.class);
        t.finishFds(4, now.plusSeconds(3), "FDS_DB_TRANSIENT", null);
        assertThat(t.claimManualFds(now.plusSeconds(4), lease, Duration.ofMinutes(5), 3)).isFalse();
        assertThat(t.claimFds(now.plusSeconds(4), lease, Duration.ZERO, Duration.ofMinutes(5), 10, true)).isFalse();
        assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(t.getSourceAccount().getBalance()).isEqualByComparingTo("10");
        assertThat(t.getTargetAccount().getBalance()).isEqualByComparingTo("0");
    }

    @Test void expiredManualAttemptIsClosedNotReclaimedEvenIfLimitRaised() {
        var t = exhausted();
        t.claimManualFds(now.plusSeconds(2), lease, Duration.ofMinutes(5), 3);
        assertThat(t.claimFds(now.plusSeconds(62), lease, Duration.ZERO, Duration.ofMinutes(5), 10, true)).isFalse();
        assertThat(t.getFdsStatus()).isEqualTo(FdsStatus.FAILED);
        assertThat(t.getFdsFailureReason()).isEqualTo("FDS_LEASE_EXPIRED");
        assertThat(t.getFdsAttemptCount()).isEqualTo(4);
    }

    @ParameterizedTest @ValueSource(strings = {"FDS_INSUFFICIENT_HISTORY", "FDS_PROCESSING_FAILED", "FDS_EVENT_TOO_OLD", "FDS_LEASE_EXPIRED"})
    void nonTransientFailuresAreNotEligible(String code) {
        var t = exhausted();
        ReflectionTestUtils.setField(t, "fdsFailureReason", code);
        assertThat(t.claimManualFds(now.plusSeconds(2), lease, Duration.ofMinutes(5), 3)).isFalse();
        assertThat(t.isFdsManualUsed()).isFalse();
    }

    @Test void rejectsOldFutureNotExhaustedAndLegacyRows() {
        assertThat(exhausted().claimManualFds(now.plusSeconds(301), lease, Duration.ofMinutes(5), 3)).isFalse();
        assertThat(exhausted().claimManualFds(now.minusSeconds(1), lease, Duration.ofMinutes(5), 3)).isFalse();
        assertThat(exhausted().claimManualFds(now.plusSeconds(300), lease, Duration.ofMinutes(5), 3)).isTrue();
        var t = exhausted();
        assertThat(t.claimManualFds(now.plusSeconds(2), lease, Duration.ofMinutes(5), 4)).isFalse();
        ReflectionTestUtils.setField(t, "fdsLeaseUntil", null);
        assertThat(t.claimManualFds(now.plusSeconds(2), lease, Duration.ofMinutes(5), 3)).isFalse();
    }

    @Test void pendingProcessingCompletedAndScheduledRetryAreRejected() {
        for (FdsStatus status : new FdsStatus[]{FdsStatus.PENDING, FdsStatus.PROCESSING, FdsStatus.COMPLETED}) {
            var t = exhausted();
            ReflectionTestUtils.setField(t, "fdsStatus", status);
            assertThat(t.claimManualFds(now.plusSeconds(2), lease, Duration.ofMinutes(5), 3)).isFalse();
        }
        var t = exhausted();
        ReflectionTestUtils.setField(t, "fdsNextRetryAt", now.plusSeconds(20));
        assertThat(t.claimManualFds(now.plusSeconds(2), lease, Duration.ofMinutes(5), 3)).isFalse();
    }
}
