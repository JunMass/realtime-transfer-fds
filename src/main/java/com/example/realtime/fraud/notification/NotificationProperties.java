package com.example.realtime.fraud.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ConfigurationProperties("app.notification")
public record NotificationProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("5s") Duration scanInterval,
        @DefaultValue("10") int batchSize,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue({"30s", "120s"}) List<Duration> retryDelays,
        @DefaultValue("30s") Duration leaseDuration,
        @DefaultValue("2s") Duration connectTimeout,
        @DefaultValue("5s") Duration requestTimeout,
        @DefaultValue("1s") Duration minimumSendInterval) {
    public NotificationProperties {
        List.of(scanInterval, leaseDuration, connectTimeout, requestTimeout, minimumSendInterval)
                .forEach(NotificationProperties::validateDuration);
        retryDelays = List.copyOf(Objects.requireNonNull(retryDelays));
        retryDelays.forEach(NotificationProperties::validateDuration);
        if (batchSize < 1 || batchSize > 1000 || maxAttempts < 1 || maxAttempts > 10
                || retryDelays.size() != maxAttempts - 1
                || minimumSendInterval.compareTo(Duration.ofSeconds(1)) < 0
                || requestTimeout.compareTo(connectTimeout) < 0
                || leaseDuration.compareTo(connectTimeout.plus(requestTimeout)) <= 0) {
            throw new IllegalArgumentException("Invalid notification policy");
        }
    }
    public Optional<Instant> nextRetryAt(int attempt, Instant now) {
        Objects.requireNonNull(now, "now");
        if (attempt < 1) throw new IllegalArgumentException("Attempt must be positive");
        return attempt >= maxAttempts ? Optional.empty()
                : Optional.of(now.plus(retryDelays.get(attempt - 1)));
    }
    private static void validateDuration(Duration duration) {
        if (duration.isNegative() || duration.isZero() || duration.compareTo(Duration.ofDays(1)) > 0
                || !duration.equals(Duration.ofMillis(duration.toMillis()))) {
            throw new IllegalArgumentException("Duration must be positive whole milliseconds, at most one day");
        }
    }
}
