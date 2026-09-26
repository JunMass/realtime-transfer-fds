package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.RedisFdsWindowStore;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

public class FdsProcessingService {
    private final FdsStateService states;
    private final RedisFdsWindowStore windows;

    public FdsProcessingService(FdsStateService states, RedisFdsWindowStore windows) {
        this.states = states;
        this.windows = windows;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void process(TransferCompletedEvent event) {
        var attempt = states.begin(event);
        if (attempt.isEmpty()) return;
        try {
            var snapshot = windows.recordAndSnapshot(attempt.get().event());
            states.finish(attempt.get(), snapshot);
        } catch (RuntimeException failure) {
            try {
                states.fail(attempt.get());
            } catch (RuntimeException recordingFailure) {
                if (recordingFailure != failure) failure.addSuppressed(recordingFailure);
            }
            throw failure;
        }
    }
}
