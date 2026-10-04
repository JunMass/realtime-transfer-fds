package com.example.realtime.operations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;

/** Lazy per-JVM cache; no background worker, connection at startup, or business writes. */
public final class PendingBacklogInfoContributor implements InfoContributor {
    static final Duration CACHE_TTL = Duration.ofSeconds(10);

    public record Snapshot(Instant attemptedAt, PendingBacklogObservation.Measurement fds,
                           PendingBacklogObservation.Measurement notification) { }

    private final PendingBacklogObservation observation;
    private final Map<String, Boolean> processingConfiguration;
    private final Clock clock;
    private final LongSupplier nanoTime;
    private Snapshot cached;
    private long refreshedAt;

    public PendingBacklogInfoContributor(PendingBacklogObservation observation,
            Map<String, Boolean> processingConfiguration) {
        this(observation, processingConfiguration, Clock.systemUTC(), System::nanoTime);
    }

    PendingBacklogInfoContributor(PendingBacklogObservation observation,
            Map<String, Boolean> processingConfiguration, Clock clock, LongSupplier nanoTime) {
        this.observation = observation;
        this.processingConfiguration = Map.copyOf(processingConfiguration);
        this.clock = clock;
        this.nanoTime = nanoTime;
    }

    @Override
    public void contribute(Info.Builder builder) {
        builder.withDetail("backlog", Map.of("processingConfiguration", processingConfiguration,
                "countCap", PendingBacklogObservation.COUNT_CAP,
                "cacheTtlSeconds", CACHE_TTL.toSeconds(), "snapshot", snapshot()));
    }

    private synchronized Snapshot snapshot() {
        if (cached == null || nanoTime.getAsLong() - refreshedAt >= CACHE_TTL.toNanos()) {
            var attemptedAt = clock.instant();
            cached = new Snapshot(attemptedAt, observation.fds(), observation.notification());
            // Cache failed observations too, and start TTL after both queries finish.
            refreshedAt = nanoTime.getAsLong();
        }
        return cached;
    }
}
