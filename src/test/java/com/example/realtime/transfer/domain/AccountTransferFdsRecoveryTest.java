package com.example.realtime.transfer.domain;

import com.example.realtime.account.domain.Account;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class AccountTransferFdsRecoveryTest {
    final Instant now = Instant.parse("2026-09-27T00:00:00Z");
    final Duration lease = Duration.ofSeconds(60);

    @Test void pendingGraceBoundaryAndDuplicateClaim() {
        var t = completed();
        assertThat(claim(t, 29)).isFalse();
        assertThat(claim(t, 30)).isTrue();
        assertThat(claim(t, 30)).isFalse();
        assertThat(t.getFdsAttemptCount()).isEqualTo(1);
    }

    @Test void retriesOnlyAfterDueTimeWithNewAttemptAndClearedRetry() {
        var t = completed();
        t.beginFds(now, lease);
        t.finishFds(1, now.plusSeconds(1), "FDS_REDIS_UNAVAILABLE", now.plusSeconds(31));
        assertThat(claim(t, 30)).isFalse();
        assertThat(claim(t, 31)).isTrue();
        assertThat(t.getFdsAttemptCount()).isEqualTo(2);
        assertThat(t.getFdsNextRetryAt()).isNull();
        assertThat(t.getFdsFailureReason()).isNull();
        assertThat(t.getFdsLeaseUntil()).isEqualTo(now.plusSeconds(91));
        assertThat(t.ownsFdsAttempt(1, now.plusSeconds(32))).isFalse();
        assertThatThrownBy(() -> t.finishFds(1, now.plusSeconds(32), null, null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test void expiredProcessingIsReclaimedAtExactExpiry() {
        var t = completed();
        t.beginFds(now, lease);
        assertThat(claim(t, 59)).isFalse();
        assertThat(claim(t, 60)).isTrue();
        assertThat(t.getFdsAttemptCount()).isEqualTo(2);
        assertThat(t.ownsFdsAttempt(1, now.plusSeconds(60))).isFalse();
        assertThat(t.ownsFdsAttempt(2, now.plusSeconds(60))).isTrue();
    }

    @Test void expiredLastAttemptIsClosedWithoutAnotherExecution() {
        var t = completed();
        t.beginFds(now, lease);
        assertThat(claim(t, 60)).isTrue();
        assertThat(claim(t, 120)).isTrue();
        assertThat(claim(t, 180)).isFalse();
        assertThat(t.getFdsStatus()).isEqualTo(FdsStatus.FAILED);
        assertThat(t.getFdsFailureReason()).isEqualTo("FDS_LEASE_EXPIRED");
        assertThat(t.getFdsAttemptCount()).isEqualTo(3);
        assertThat(t.getFdsNextRetryAt()).isNull();
    }

    @Test void exhaustedRetryPreservesLastFailure() {
        var t = completed();
        t.beginFds(now, lease);
        ReflectionTestUtils.setField(t, "fdsAttemptCount", 3);
        t.finishFds(3, now.plusSeconds(1), "FDS_DB_TRANSIENT", now.plusSeconds(31));
        assertThat(claim(t, 31)).isFalse();
        assertThat(t.getFdsFailureReason()).isEqualTo("FDS_DB_TRANSIENT");
        assertThat(t.getFdsNextRetryAt()).isNull();
    }

    @Test void oldPendingAndExpiredProcessingAreClosedButExactFiveMinutesAllowed() {
        var boundary = completed();
        assertThat(claim(boundary, 300)).isTrue();
        var old = completed();
        assertThat(claim(old, 301)).isFalse();
        assertThat(old.getFdsFailureReason()).isEqualTo("FDS_EVENT_TOO_OLD");
        assertThat(old.getFdsAttemptCount()).isZero();
        assertThat(claim(boundary, 360)).isFalse();
        assertThat(boundary.getFdsFailureReason()).isEqualTo("FDS_EVENT_TOO_OLD");
    }

    @Test void legacyNullLeaseAndTerminalFailuresAreUntouched() {
        var legacy = completed();
        ReflectionTestUtils.setField(legacy, "fdsStatus", FdsStatus.PROCESSING);
        assertThat(claim(legacy, 900)).isFalse();
        assertThat(legacy.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
        for (String code : new String[]{"FDS_PROCESSING_FAILED", "FDS_INSUFFICIENT_HISTORY"}) {
            var t = completed();
            t.beginFds(now, lease);
            t.finishFds(1, now.plusSeconds(1), code, now.plusSeconds(31));
            assertThat(claim(t, 31)).isFalse();
            assertThat(t.getFdsAttemptCount()).isEqualTo(1);
        }
    }

    @Test void completedAndNotDueRetryAreUntouchedAndListenerCannotRecover() {
        var t = completed();
        t.beginFds(now, lease);
        t.finishFds(1, now.plusSeconds(1), null, null);
        assertThat(claim(t, 31)).isFalse();
        assertThat(t.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        var failed = completed();
        failed.beginFds(now, lease);
        failed.finishFds(1, now.plusSeconds(1), "FDS_DB_TRANSIENT", now.plusSeconds(31));
        assertThat(failed.claimFds(now.plusSeconds(31), lease, Duration.ofSeconds(30), Duration.ofMinutes(5), 3, false)).isFalse();
    }

    @Test void listenerRejectsFutureOrOldCompletionWithoutChangingBalances() {
        for (long offset : new long[]{-1, 301}) {
            var t = completed();
            assertThat(t.claimFds(now.plusSeconds(offset), lease, Duration.ofSeconds(30), Duration.ofMinutes(5), 3, false)).isFalse();
            assertThat(t.getFdsStatus()).isEqualTo(FdsStatus.FAILED);
            assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPLETED);
            assertThat(t.getSourceAccount().getBalance()).isEqualByComparingTo("10");
            assertThat(t.getTargetAccount().getBalance()).isEqualByComparingTo("0");
        }
    }

    boolean claim(AccountTransfer t, long seconds) {
        return t.claimFds(now.plusSeconds(seconds), lease, Duration.ofSeconds(30), Duration.ofMinutes(5), 3, true);
    }

    AccountTransfer completed() {
        var t = AccountTransfer.request(UUID.randomUUID(), Account.create("source", BigDecimal.TEN),
                Account.create("target", BigDecimal.ZERO), BigDecimal.ONE);
        t.complete();
        ReflectionTestUtils.setField(t, "completedAt", now);
        return t;
    }
}
