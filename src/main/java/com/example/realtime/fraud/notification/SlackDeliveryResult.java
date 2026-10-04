package com.example.realtime.fraud.notification;

import com.example.realtime.fraud.domain.NotificationFailure;
import java.time.Duration;

/** Transport observation only. The caller, not this value, updates DB state. */
public record SlackDeliveryResult(boolean delivered, NotificationFailure failure,
                                  Duration retryAfter, boolean stopDestination) {
    public SlackDeliveryResult {
        if (delivered ? failure != null || retryAfter != null || stopDestination : failure == null) {
            throw new IllegalArgumentException("Inconsistent delivery result");
        }
        if ((failure == NotificationFailure.RATE_LIMITED) != (retryAfter != null)
                || (retryAfter != null && (retryAfter.isNegative() || retryAfter.getNano() != 0))
                || (stopDestination && failure != null && failure.retryable())) {
            throw new IllegalArgumentException("Inconsistent delivery retry policy");
        }
    }
    public static SlackDeliveryResult sent() { return new SlackDeliveryResult(true, null, null, false); }
    public static SlackDeliveryResult failed(NotificationFailure failure, boolean stop) {
        return new SlackDeliveryResult(false, failure, null, stop);
    }
    public static SlackDeliveryResult limited(Duration delay) {
        return new SlackDeliveryResult(false, NotificationFailure.RATE_LIMITED, delay, false);
    }
}
