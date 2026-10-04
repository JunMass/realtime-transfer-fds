package com.example.realtime.fraud.notification;

import com.example.realtime.fraud.domain.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import java.time.Duration;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationRecoveryTest extends NotificationStateServiceTest {
    final NotificationManualRequest request = new NotificationManualRequest(7, "operator-1",
            NotificationManualRequest.Reason.DELIVERY_REVIEWED);
    void auditOk() { when(jdbc.update(anyString(), any(), any(), any())).thenReturn(1); }
    void expired() {
        alert.claimNotification(now.minusSeconds(60), Duration.ofSeconds(30), 3);
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(2))).thenReturn(List.of(7L));
        auditOk();
    }
    void failed() {
        alert.claimNotification(now.minusSeconds(1), Duration.ofSeconds(30), 3);
        alert.failNotification(1, now, NotificationFailure.DESTINATION_REJECTED, null, 3);
        auditOk();
    }
    @Test void expirySchedulesRemainingBudgetButStopsDestination() {
        expired();
        assertThat(states.recoverExpired()).isEqualTo(1);
        assertThat(alert.getNotificationStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(alert.getNotificationFailure()).isEqualTo(NotificationFailure.OUTCOME_UNKNOWN);
        assertThat(alert.getNotificationNextRetryAt()).isEqualTo(now.plusSeconds(30));
        assertThat(destination.isStopped()).isTrue();
        assertThat(states.recoverExpired()).isZero();
    }
    @Test void exhaustedExpiryDoesNotScheduleAnotherTry() {
        expired();
        org.springframework.test.util.ReflectionTestUtils.setField(alert, "notificationAttemptCount", 3);
        states.recoverExpired();
        assertThat(alert.getNotificationNextRetryAt()).isNull();
    }
    @Test void activeAttemptIsNotExpired() {
        alert.claimNotification(now, Duration.ofSeconds(30), 3);
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(2))).thenReturn(List.of(7L));
        assertThat(states.recoverExpired()).isZero();
        assertThat(destination.isStopped()).isFalse();
    }
    @Test void manualAttemptIsOneShotAndHasNoAutomaticRetryAfterFailure() {
        failed();
        var attempt = states.beginManual(request).orElseThrow();
        assertThat(attempt.number()).isEqualTo(2);
        assertThat(alert.isNotificationManualUsed()).isTrue();
        states.finish(attempt, SlackDeliveryResult.failed(NotificationFailure.REMOTE_SERVER_ERROR, false));
        assertThat(alert.getNotificationNextRetryAt()).isNull();
        assertThat(alert.claimNotificationManually(now, Duration.ofSeconds(30))).isFalse();
        assertThat(alert.claimNotification(now, Duration.ofSeconds(30), 3)).isFalse();
        verify(jdbc).update(contains("INSERT INTO audit_log"), eq("NOTIFICATION_MANUAL_STARTED"), eq("PROCESSING"), contains("operator=operator-1"));
        verify(jdbc).update(contains("INSERT INTO audit_log"), eq("NOTIFICATION_MANUAL_FINISHED"), eq("FAILED"), contains("attempt=2"));
    }
    @Test void manualExpiryNeverRefundsOrSchedules() {
        failed();
        states.beginManual(request).orElseThrow();
        doReturn(now.plusSeconds(60)).when(jdbc).queryForObject(eq("SELECT clock_timestamp()"), any(RowMapper.class));
        assertThat(states.recoverManually(request)).isTrue();
        assertThat(alert.isNotificationManualUsed()).isTrue();
        assertThat(alert.getNotificationNextRetryAt()).isNull();
    }
    @Test void pendingSentAndScheduledRetryAreNotManualTargets() {
        assertThat(states.beginManual(request)).isEmpty();
        alert.claimNotification(now, Duration.ofSeconds(30), 3);
        alert.failNotification(1, now, NotificationFailure.REMOTE_SERVER_ERROR, now.plusSeconds(30), 3);
        assertThat(states.beginManual(request)).isEmpty();
        org.springframework.test.util.ReflectionTestUtils.setField(alert, "notificationStatus", NotificationStatus.SENT);
        assertThat(states.beginManual(request)).isEmpty();
    }
    @Test void cooldownAndOtherProcessingBlockManualClaim() {
        failed();
        destination.deferUntil(now.plusSeconds(10));
        assertThat(states.beginManual(request)).isEmpty();
        doReturn(now.plusSeconds(20)).when(jdbc).queryForObject(eq("SELECT clock_timestamp()"), any(RowMapper.class));
        when(jdbc.queryForObject(anyString(), eq(Boolean.class))).thenReturn(true);
        assertThat(states.beginManual(request)).isEmpty();
    }
    @Test void auditFailurePropagatesBeforeCallerCanSend() {
        failed();
        when(jdbc.update(anyString(), any(), any(), any())).thenThrow(new IllegalStateException());
        assertThatThrownBy(() -> states.beginManual(request)).isInstanceOf(IllegalStateException.class);
        // Mock test only: actual transaction rollback is an 11-6 integration acceptance item.
    }
    @Test void resumeKeepsCooldownAndRequiresNoProcessing() {
        destination.stop(NotificationFailure.OUTCOME_UNKNOWN);
        destination.deferUntil(now.plusSeconds(900));
        when(alerts.existsById(7L)).thenReturn(true);
        auditOk();
        states.resumeDestination(request);
        assertThat(destination.isStopped()).isFalse();
        assertThat(destination.getNextAllowedAt()).isEqualTo(now.plusSeconds(900));
        when(jdbc.queryForObject(anyString(), eq(Boolean.class))).thenReturn(true);
        assertThatThrownBy(() -> states.resumeDestination(request)).isInstanceOf(IllegalStateException.class);
    }
    @Test void recheckOnlyReturnsMatchingPersistedAttempt() {
        when(alerts.findById(7L)).thenReturn(Optional.of(alert));
        assertThat(states.inspectAttempt(new NotificationStateService.Attempt(7, 1, "safe"))).isNull();
        alert.claimNotification(now, Duration.ofSeconds(30), 3);
        assertThat(states.inspectAttempt(new NotificationStateService.Attempt(7, 1, "safe"))).isEqualTo(NotificationStatus.PROCESSING);
    }
}
