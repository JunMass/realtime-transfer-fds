package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.RedisFdsWindowStore;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

public class FdsProcessingService {
    private final FdsStateService states;
    private final RedisFdsWindowStore windows;
    private final FdsFailureClassifier failures = new FdsFailureClassifier();

    public FdsProcessingService(FdsStateService states, RedisFdsWindowStore windows) {
        this.states = states;
        this.windows = windows;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void process(TransferCompletedEvent event) {
        var attempt = states.begin(event);
        if (attempt.isEmpty()) return;
        execute(attempt.get());
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recover(long transferId) {
        states.beginRecovery(transferId).ifPresent(this::execute);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean recoverManually(FdsManualRequest request) {
        var attempt = states.beginManual(request);
        if (attempt.isEmpty()) return false;
        execute(attempt.get());
        return true; // Executed, not a claim that the FDS outcome is COMPLETED (warmup may be FAILED).
    }

    private void execute(FdsStateService.Attempt attempt) {
        try {
            var snapshot = windows.recordAndSnapshot(attempt.event());
            states.finish(attempt, snapshot);
        } catch (RuntimeException failure) {
            try {
                states.fail(attempt, failures.classify(failure));
            } catch (RuntimeException recordingFailure) {
                if (recordingFailure != failure) failure.addSuppressed(recordingFailure);
            }
            throw failure;
        }
    }
}
