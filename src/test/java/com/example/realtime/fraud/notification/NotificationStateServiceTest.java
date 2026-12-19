package com.example.realtime.fraud.notification;

import com.example.realtime.account.domain.Account;
import com.example.realtime.fraud.domain.*;
import com.example.realtime.fraud.repository.*;
import com.example.realtime.transfer.domain.AccountTransfer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationStateServiceTest {
    final Instant now = Instant.parse("2026-09-29T00:00:00Z");
    final FraudAlertRepository alerts = mock(FraudAlertRepository.class);
    final NotificationDestinationRepository destinations = mock(NotificationDestinationRepository.class);
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final NotificationDestination destination = NotificationDestination.slack();

    // Typed matcher for the clock_timestamp() row mapper; any(RowMapper.class) is a raw type.
    static RowMapper<Instant> anyRowMapper() { return any(); }
    FraudAlert alert;
    NotificationStateService states;

    static NotificationProperties policy(boolean enabled) {
        return new NotificationProperties(enabled, Duration.ofSeconds(5), 2, 3,
                List.of(Duration.ofSeconds(30), Duration.ofSeconds(120)), Duration.ofSeconds(30),
                Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ofSeconds(1));
    }
    @BeforeEach void setup() {
        var transfer = mock(AccountTransfer.class);
        when(transfer.getId()).thenReturn(9L);
        alert = FraudAlert.open(transfer, mock(Account.class), "HIGH_FREQUENCY", 40, Map.of());
        ReflectionTestUtils.setField(alert, "id", 7L);
        ReflectionTestUtils.setField(alert, "createdAt", now);
        when(destinations.lockSlack()).thenReturn(Optional.of(destination));
        when(alerts.findForNotificationClaim(7)).thenReturn(Optional.of(alert));
        when(alerts.findForNotificationResult(7)).thenReturn(Optional.of(alert));
        doReturn(now).when(jdbc).queryForObject(eq("SELECT clock_timestamp()"), anyRowMapper());
        when(jdbc.queryForObject(anyString(), eq(Boolean.class))).thenReturn(false);
        states = new NotificationStateService(alerts, destinations, jdbc, policy(true), new SlackMessageFormatter());
    }
    @Test void locksDestinationBeforeAlertAndReturnsImmutableMessage() {
        var attempt = states.begin(7).orElseThrow();
        var order = inOrder(destinations, alerts);
        order.verify(destinations).lockSlack();
        order.verify(alerts).findForNotificationClaim(7);
        assertThat(attempt.alertId()).isEqualTo(7);
        assertThat(attempt.number()).isEqualTo(1);
        assertThat(attempt.message()).contains("거래 ID: 9");
        assertThat(attempt.toString()).doesNotContain(attempt.message());
        assertThat(alert.getNotificationStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(destination.getNextAllowedAt()).isEqualTo(now.plusSeconds(1));
    }
    @Test void disabledHasNoDatabaseSideEffects() {
        states = new NotificationStateService(alerts, destinations, jdbc, policy(false), new SlackMessageFormatter());
        assertThat(states.begin(7)).isEmpty();
        verifyNoInteractions(jdbc, destinations, alerts);
    }
    @Test void stoppedOrCoolingDestinationCannotClaim() {
        destination.deferUntil(now.plusSeconds(10));
        assertThat(states.begin(7)).isEmpty();
        destination.stop(NotificationFailure.INVALID_RETRY_AFTER);
        assertThat(states.begin(7)).isEmpty();
        verifyNoInteractions(alerts);
    }
    @Test void unresolvedProcessingBlocksRestartBypass() {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class))).thenReturn(true);
        assertThat(states.begin(7)).isEmpty();
        verifyNoInteractions(alerts);
    }
    @Test void missingOrLockedAlertIsSkipped() {
        when(alerts.findForNotificationClaim(7)).thenReturn(Optional.empty());
        assertThat(states.begin(7)).isEmpty();
        assertThat(destination.getNextAllowedAt()).isNull();
    }
    @Test void invalidStoredMessageBecomesTerminalWithoutDispatch() {
        ReflectionTestUtils.setField(alert, "ruleCode", "<@everyone>");
        assertThat(states.begin(7)).isEmpty();
        assertThat(alert.getNotificationFailure()).isEqualTo(NotificationFailure.INVALID_REQUEST);
        assertThat(alert.getNotificationNextRetryAt()).isNull();
    }
    @Test void successMarksSentAndDefersNextStartAfterResponse() {
        var attempt = states.begin(7).orElseThrow();
        doReturn(now.plusSeconds(2)).when(jdbc).queryForObject(eq("SELECT clock_timestamp()"), anyRowMapper());
        assertThat(states.finish(attempt, SlackDeliveryResult.sent())).isTrue();
        assertThat(alert.getNotificationStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(destination.getNextAllowedAt()).isEqualTo(now.plusSeconds(3));
    }
    @Test void rateLimitPersistsMaximumOfBackoffAndServerDelay() {
        var attempt = states.begin(7).orElseThrow();
        assertThat(states.finish(attempt, SlackDeliveryResult.limited(Duration.ofSeconds(90)))).isTrue();
        assertThat(alert.getNotificationFailure()).isEqualTo(NotificationFailure.RATE_LIMITED);
        assertThat(alert.getNotificationNextRetryAt()).isEqualTo(now.plusSeconds(90));
        assertThat(destination.getNextAllowedAt()).isEqualTo(now.plusSeconds(90));
    }
    @Test void rateLimitStillBlocksDestinationWhenAttemptBudgetIsExhausted() {
        ReflectionTestUtils.setField(alert, "notificationAttemptCount", 2);
        var attempt = states.begin(7).orElseThrow();
        states.finish(attempt, SlackDeliveryResult.limited(Duration.ofSeconds(2)));
        assertThat(alert.getNotificationNextRetryAt()).isNull();
        assertThat(destination.getNextAllowedAt()).isEqualTo(now.plusSeconds(2));
    }
    @Test void invalidHeaderStopsDestinationAndDoesNotRetryAlert() {
        var attempt = states.begin(7).orElseThrow();
        states.finish(attempt, SlackDeliveryResult.failed(NotificationFailure.INVALID_RETRY_AFTER, true));
        assertThat(destination.isStopped()).isTrue();
        assertThat(alert.getNotificationNextRetryAt()).isNull();
    }
    @Test void staleResultCannotOverwriteAlertButCanExtendGlobalCooldown() {
        var attempt = states.begin(7).orElseThrow();
        doReturn(now.plusSeconds(30)).when(jdbc).queryForObject(eq("SELECT clock_timestamp()"), anyRowMapper());
        assertThat(states.finish(attempt, SlackDeliveryResult.limited(Duration.ofSeconds(90)))).isFalse();
        assertThat(alert.getNotificationStatus()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(destination.getNextAllowedAt()).isEqualTo(now.plusSeconds(120));
    }
    @Test void unrepresentableRetryDateStopsInsteadOfClamping() {
        var attempt = states.begin(7).orElseThrow();
        states.finish(attempt, SlackDeliveryResult.limited(Duration.ofSeconds(Long.MAX_VALUE)));
        assertThat(destination.getStopReason()).isEqualTo(NotificationFailure.INVALID_RETRY_AFTER);
        assertThat(alert.getNotificationFailure()).isEqualTo(NotificationFailure.INVALID_RETRY_AFTER);
    }
    @Test void missingDestinationFailsClosed() {
        when(destinations.lockSlack()).thenReturn(Optional.empty());
        assertThatThrownBy(() -> states.begin(7)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(alerts);
    }
}
