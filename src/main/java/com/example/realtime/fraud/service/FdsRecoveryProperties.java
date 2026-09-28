package com.example.realtime.fraud.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Recovery scheduling requires both recovery and FDS aggregation to be enabled. */
@ConfigurationProperties("app.fds.recovery")
public record FdsRecoveryProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("30s") Duration scanInterval,
        @DefaultValue("20") int batchSize,
        @DefaultValue("30s") Duration pendingGrace,
        @DefaultValue("60s") Duration leaseDuration,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue({"30s", "60s"}) List<Duration> retryDelays) {
    public FdsRecoveryProperties {
        validateDuration(scanInterval);
        validateDuration(pendingGrace);
        validateDuration(leaseDuration);
        if (batchSize < 1 || batchSize > 1000 || maxAttempts < 1 || maxAttempts > 10) {
            throw new IllegalArgumentException("Invalid recovery batch size or attempt limit");
        }
        retryDelays = List.copyOf(Objects.requireNonNull(retryDelays, "retryDelays"));
        if (retryDelays.size() != maxAttempts - 1) {
            throw new IllegalArgumentException("One retry delay is required for each additional attempt");
        }
        retryDelays.forEach(FdsRecoveryProperties::validateDuration);
    }

    public Optional<Instant> nextRetryAt(int completedAttempt, Instant failedAt) {
        Objects.requireNonNull(failedAt, "failedAt");
        if (completedAttempt < 1) throw new IllegalArgumentException("Attempt must be positive");
        return completedAttempt >= maxAttempts ? Optional.empty()
                : Optional.of(failedAt.plus(retryDelays.get(completedAttempt - 1)));
    }

    private static void validateDuration(Duration value) {
        if (value == null || value.isNegative() || value.isZero() || value.compareTo(Duration.ofDays(1)) > 0
                || !value.equals(Duration.ofMillis(value.toMillis()))) {
            throw new IllegalArgumentException("Recovery durations must be positive whole milliseconds, at most one day");
        }
    }
}
