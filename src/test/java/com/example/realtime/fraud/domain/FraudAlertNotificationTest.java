package com.example.realtime.fraud.domain;

import com.example.realtime.account.domain.Account;
import com.example.realtime.transfer.domain.AccountTransfer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

class FraudAlertNotificationTest {
    final Instant now = Instant.parse("2026-09-28T00:00:00Z");
    final Duration lease = Duration.ofSeconds(30);
    FraudAlert alert() {
        return FraudAlert.open(mock(AccountTransfer.class), mock(Account.class), "HIGH_AMOUNT_SUM", 60,
                Map.of("historyStatus", "AVAILABLE"));
    }
    @Test void claimsOnceAndMarksSentWithoutChangingEvidenceOrReview() {
        var a = alert();
        assertThat(a.getNotificationAttemptCount()).isZero();
        assertThat(a.claimNotification(now, lease, 3)).isTrue();
        assertThat(a.claimNotification(now, lease, 3)).isFalse();
        assertThat(a.getNotificationLeaseUntil()).isEqualTo(now.plusSeconds(30));
        a.markNotificationSent(1, now.plusSeconds(1));
        assertThat(a.getNotificationStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(a.getNotificationSentAt()).isEqualTo(now.plusSeconds(1));
        assertThat(a.claimNotification(now.plusSeconds(40), lease, 3)).isFalse();
        assertThat(a.getStatus()).isEqualTo(AlertStatus.OPEN);
        assertThat(a.getEvidence()).containsEntry("historyStatus", "AVAILABLE");
    }
    @Test void retryMustBeDueAndOldAttemptCannotWrite() {
        var a = alert();
        a.claimNotification(now, lease, 3);
        a.failNotification(1, now.plusSeconds(1), NotificationFailure.TRANSPORT_UNAVAILABLE, now.plusSeconds(31), 3);
        assertThat(a.claimNotification(now.plusSeconds(30), lease, 3)).isFalse();
        assertThat(a.claimNotification(now.plusSeconds(31), lease, 3)).isTrue();
        assertThat(a.getNotificationAttemptCount()).isEqualTo(2);
        assertThatThrownBy(() -> a.markNotificationSent(1, now.plusSeconds(32))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> a.failNotification(1, now.plusSeconds(32), NotificationFailure.OUTCOME_UNKNOWN,
                null, 3)).isInstanceOf(IllegalStateException.class);
        assertThat(a.getNotificationStatus()).isEqualTo(NotificationStatus.PROCESSING);
    }
    @Test void expiryRejectsLateCompletionAndSchedulesRetry() {
        var a = alert();
        a.claimNotification(now, lease, 3);
        assertThat(a.ownsNotificationAttempt(1, now.minusNanos(1))).isFalse();
        assertThat(a.expireNotification(now.plusSeconds(29), null, 3)).isFalse();
        assertThatThrownBy(() -> a.markNotificationSent(1, now.plusSeconds(30))).isInstanceOf(IllegalStateException.class);
        assertThat(a.expireNotification(now.plusSeconds(30), now.plusSeconds(60), 3)).isTrue();
        assertThat(a.getNotificationFailure()).isEqualTo(NotificationFailure.OUTCOME_UNKNOWN);
        assertThat(a.claimNotification(now.plusSeconds(59), lease, 3)).isFalse();
        assertThat(a.claimNotification(now.plusSeconds(60), lease, 3)).isTrue();
    }
    @Test void exhaustedExpiryClosesWithoutAnotherAttempt() {
        var a = alert();
        a.claimNotification(now, lease, 1);
        assertThatThrownBy(() -> a.expireNotification(now.plusSeconds(30), now.plusSeconds(60), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(a.getNotificationStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(a.expireNotification(now.plusSeconds(30), null, 1)).isTrue();
        assertThat(a.claimNotification(now.plusSeconds(60), lease, 1)).isFalse();
        assertThat(a.getNotificationAttemptCount()).isEqualTo(1);
    }
    @ParameterizedTest @EnumSource(NotificationFailure.class)
    void retryEligibilityUsesExactFailureType(NotificationFailure failure) {
        var a = alert();
        a.claimNotification(now, lease, 3);
        if (failure.retryable()) {
            a.failNotification(1, now.plusSeconds(1), failure, now.plusSeconds(31), 3);
            assertThat(a.claimNotification(now.plusSeconds(31), lease, 3)).isTrue();
        } else {
            assertThatThrownBy(() -> a.failNotification(1, now.plusSeconds(1), failure, now.plusSeconds(31), 3))
                    .isInstanceOf(IllegalArgumentException.class);
            a.failNotification(1, now.plusSeconds(1), failure, null, 3);
            assertThat(a.claimNotification(now.plusSeconds(31), lease, 3)).isFalse();
        }
    }
    @Test void invalidInputsDoNotPartiallyMutate() {
        var a = alert();
        assertThatThrownBy(() -> a.claimNotification(now, Duration.ofNanos(1), 3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a.claimNotification(Instant.MAX, lease, 3)).isInstanceOf(RuntimeException.class);
        assertThat(a.getNotificationAttemptCount()).isZero();
        a.claimNotification(now, lease, 3);
        assertThatThrownBy(() -> a.failNotification(1, now, NotificationFailure.OUTCOME_UNKNOWN, now, 3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(a.getNotificationStatus()).isEqualTo(NotificationStatus.PROCESSING);
    }
    @Test void legacyFailedAndSentAreNotReplayedAndManualUseCannotRegainBudget() {
        var a = alert();
        ReflectionTestUtils.setField(a, "notificationStatus", NotificationStatus.FAILED);
        assertThat(a.claimNotification(now, lease, 3)).isFalse();
        ReflectionTestUtils.setField(a, "notificationStatus", NotificationStatus.SENT);
        assertThat(a.claimNotification(now, lease, 3)).isFalse();
        ReflectionTestUtils.setField(a, "notificationStatus", NotificationStatus.PENDING);
        ReflectionTestUtils.setField(a, "notificationManualUsed", true);
        assertThat(a.claimNotification(now, lease, 10)).isFalse();
    }
}
