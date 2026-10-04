package com.example.realtime.fraud.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.assertj.core.api.Assertions.*;

class NotificationDestinationTest {
    final Instant now = Instant.parse("2026-09-28T00:00:00Z");
    @Test void cooldownNeverMovesEarlierAndEqualityIsAllowed() {
        var d = NotificationDestination.slack();
        assertThat(d.getKey()).isEqualTo("SLACK");
        assertThat(d.canSend(now)).isTrue();
        d.deferUntil(now.plusSeconds(60));
        d.deferUntil(now.plusSeconds(1));
        assertThat(d.getNextAllowedAt()).isEqualTo(now.plusSeconds(60));
        assertThat(d.canSend(now.plusSeconds(59))).isFalse();
        assertThat(d.canSend(now.plusSeconds(60))).isTrue();
    }
    @Test void operatorResumePreservesCooldown() {
        var d = NotificationDestination.slack();
        d.deferUntil(now.plusSeconds(60));
        d.stop(NotificationFailure.INVALID_RETRY_AFTER);
        assertThat(d.canSend(now.plusSeconds(120))).isFalse();
        assertThat(d.getStopReason()).isEqualTo(NotificationFailure.INVALID_RETRY_AFTER);
        d.resume();
        assertThat(d.getStopReason()).isNull();
        assertThat(d.canSend(now)).isFalse();
        assertThat(d.canSend(now.plusSeconds(60))).isTrue();
    }
    @Test void rejectsNullWithoutMutation() {
        var d = NotificationDestination.slack();
        assertThatThrownBy(() -> d.stop(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> d.deferUntil(null)).isInstanceOf(NullPointerException.class);
        assertThat(d.isStopped()).isFalse();
        assertThat(d.getNextAllowedAt()).isNull();
    }
}
