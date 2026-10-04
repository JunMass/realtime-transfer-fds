package com.example.realtime.fraud.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.time.Instant;

public class FdsRecoveryScheduler {
    private static final Logger log = LoggerFactory.getLogger(FdsRecoveryScheduler.class);
    private final FdsRecoveryCandidates candidates;
    private final FdsProcessingService processing;
    private final FdsRecoveryProperties policy;
    public enum ScanState { NEVER_RUN, RUNNING, COMPLETED, FAILED, INTERRUPTED }
    public record Observation(ScanState state, Instant startedAt, Instant finishedAt, Instant lastCompletedAt) { }
    private volatile Observation observation = new Observation(ScanState.NEVER_RUN, null, null, null);

    public Observation observation() { return observation; }

    private void finish(ScanState state) {
        Instant now = Instant.now();
        observation = new Observation(state, observation.startedAt(), now,
                state == ScanState.COMPLETED ? now : observation.lastCompletedAt());
    }

    public FdsRecoveryScheduler(FdsRecoveryCandidates candidates, FdsProcessingService processing,
                                FdsRecoveryProperties policy) {
        this.candidates = candidates;
        this.processing = processing;
        this.policy = policy;
    }

    @Scheduled(fixedDelayString = "${app.fds.recovery.scan-interval:30s}",
            initialDelayString = "${app.fds.recovery.scan-interval:30s}")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void scan() {
        if (!policy.enabled() || Thread.currentThread().isInterrupted()) return;
        observation = new Observation(ScanState.RUNNING, Instant.now(), null, observation.lastCompletedAt());
        List<Long> ids;
        try {
            ids = candidates.find();
        } catch (RuntimeException failure) {
            finish(Thread.currentThread().isInterrupted() ? ScanState.INTERRUPTED : ScanState.FAILED);
            log.warn("FDS recovery scan failed; errorType={}", failure.getClass().getSimpleName());
            return;
        }
        // Sequential and bounded even if a substitute candidate provider returns too many rows.
        boolean failed = false;
        for (Long id : ids.stream().limit(policy.batchSize()).toList()) {
            if (Thread.currentThread().isInterrupted()) {
                finish(ScanState.INTERRUPTED);
                return;
            }
            try {
                processing.recover(id);
            } catch (RuntimeException failure) {
                failed = true;
                // No exception text/stack trace: it may contain connection credentials or payloads.
                log.warn("FDS recovery attempt failed; transferId={}, errorType={}",
                        id, failure.getClass().getSimpleName());
            }
        }
        finish(Thread.currentThread().isInterrupted() ? ScanState.INTERRUPTED
                : failed ? ScanState.FAILED : ScanState.COMPLETED);
    }
}
