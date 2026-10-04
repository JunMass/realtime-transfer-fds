package com.example.realtime.operations;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Bounded tags only. Observations are not a durable ledger or unique-transaction counts. */
@Component
public class ProcessingMetrics {
    public static final String REQUEST = "fds.transfer.request";
    public static final String CONSUMER = "fds.transfer.consume";
    public static final String FDS = "fds.processing";
    public static final String RETRY = "fds.transfer.retry";
    public enum RequestOutcome { ACCEPTED, ERROR }
    public enum ConsumerOutcome { COMPLETED_STATE, RECOVERY_RETURNED, ERROR }
    public enum FdsOutcome { SKIPPED, FINISH_RETURNED, INSUFFICIENT_HISTORY, ERROR }
    public enum Source { EVENT, RECOVERY, MANUAL }
    private static final ProcessingMetrics NOOP = new ProcessingMetrics(null);
    private final MeterRegistry registry;
    private final AtomicBoolean warned = new AtomicBoolean();

    public ProcessingMetrics(MeterRegistry registry) { this.registry = registry; }
    public static ProcessingMetrics noop() { return NOOP; }
    public long start() { return System.nanoTime(); }

    public void request(RequestOutcome outcome, long start) { record(REQUEST, start, "outcome", outcome.name()); }
    public void consumer(ConsumerOutcome outcome, long start) { record(CONSUMER, start, "outcome", outcome.name()); }
    public void fds(Source source, FdsOutcome outcome, long start) {
        record(FDS, start, "source", source.name(), "outcome", outcome.name());
    }
    public void retry() {
        if (registry == null) return;
        try { registry.counter(RETRY).increment(); } catch (RuntimeException failure) { warnOnce(); }
    }
    private void record(String name, long start, String... tags) {
        if (registry == null) return;
        long elapsed = Math.max(0, System.nanoTime() - start);
        try { registry.timer(name, tags).record(elapsed, TimeUnit.NANOSECONDS); }
        catch (RuntimeException failure) { warnOnce(); }
    }
    private void warnOnce() {
        if (warned.compareAndSet(false, true)) {
            org.slf4j.LoggerFactory.getLogger(ProcessingMetrics.class)
                    .warn("Processing metric recording unavailable; business processing is unchanged");
        }
    }
}
