package com.example.realtime.fraud.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

public class FdsRecoveryScheduler {
    private static final Logger log = LoggerFactory.getLogger(FdsRecoveryScheduler.class);
    private final FdsRecoveryCandidates candidates;
    private final FdsProcessingService processing;
    private final FdsRecoveryProperties policy;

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
        List<Long> ids;
        try {
            ids = candidates.find();
        } catch (RuntimeException failure) {
            log.warn("FDS recovery scan failed; errorType={}", failure.getClass().getSimpleName());
            return;
        }
        // Sequential and bounded even if a substitute candidate provider returns too many rows.
        for (Long id : ids.stream().limit(policy.batchSize()).toList()) {
            if (Thread.currentThread().isInterrupted()) return;
            try {
                processing.recover(id);
            } catch (RuntimeException failure) {
                // No exception text/stack trace: it may contain connection credentials or payloads.
                log.warn("FDS recovery attempt failed; transferId={}, errorType={}",
                        id, failure.getClass().getSimpleName());
            }
        }
    }
}
