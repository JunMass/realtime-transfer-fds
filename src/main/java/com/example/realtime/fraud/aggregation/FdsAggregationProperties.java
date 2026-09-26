package com.example.realtime.fraud.aggregation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.time.Duration;

@ConfigurationProperties("app.fds.aggregation")
public record FdsAggregationProperties(
        @DefaultValue("5m") Duration frequencyWindow,
        @DefaultValue("10m") Duration amountWindow,
        @DefaultValue("10m") Duration recipientWindow,
        @DefaultValue("5m") Duration allowedLateness,
        @DefaultValue("20m") Duration retention,
        @DefaultValue("1h") Duration idleTtl,
        @DefaultValue("1000") int maxEntries) {
    public FdsAggregationProperties {
        for (Duration duration : new Duration[]{frequencyWindow, amountWindow, recipientWindow,
                allowedLateness, retention, idleTtl}) {
            if (duration == null || duration.isNegative() || duration.isZero()
                    || duration.compareTo(Duration.ofDays(7)) > 0
                    || !duration.equals(Duration.ofMillis(duration.toMillis()))) {
                throw new IllegalArgumentException("FDS durations must be positive whole milliseconds, at most 7 days");
            }
        }
        long largestWindow = Math.max(frequencyWindow.toMillis(), Math.max(amountWindow.toMillis(), recipientWindow.toMillis()));
        if (retention.toMillis() < largestWindow + allowedLateness.toMillis()
                || idleTtl.compareTo(retention) <= 0 || maxEntries < 1 || maxEntries > 10000) {
            throw new IllegalArgumentException("Invalid FDS retention, TTL or capacity");
        }
    }

    public long largestWindowMillis() {
        return Math.max(frequencyWindow.toMillis(), Math.max(amountWindow.toMillis(), recipientWindow.toMillis()));
    }
}
