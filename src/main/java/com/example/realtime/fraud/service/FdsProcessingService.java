package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.RedisFdsWindowStore;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.example.realtime.operations.ProcessingMetrics;
import java.util.Optional;
import java.util.function.Supplier;
import static com.example.realtime.operations.ProcessingMetrics.FdsOutcome.*;

public class FdsProcessingService {
    private final FdsStateService states;
    private final RedisFdsWindowStore windows;
    private final ProcessingMetrics metrics;
    private final FdsFailureClassifier failures = new FdsFailureClassifier();

    public FdsProcessingService(FdsStateService states, RedisFdsWindowStore windows) {
        this(states, windows, ProcessingMetrics.noop());
    }

    public FdsProcessingService(FdsStateService states, RedisFdsWindowStore windows, ProcessingMetrics metrics) {
        this.states = states;
        this.windows = windows;
        this.metrics = metrics;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void process(TransferCompletedEvent event) {
        measure(ProcessingMetrics.Source.EVENT, () -> states.begin(event));
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void recover(long transferId) {
        measure(ProcessingMetrics.Source.RECOVERY, () -> states.beginRecovery(transferId));
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public boolean recoverManually(FdsManualRequest request) {
        return measure(ProcessingMetrics.Source.MANUAL, () -> states.beginManual(request));
    }

    private boolean measure(ProcessingMetrics.Source source, Supplier<Optional<FdsStateService.Attempt>> begin) {
        long started = metrics.start();
        var outcome = ERROR;
        try {
            var attempt = begin.get();
            if (attempt.isEmpty()) {
                outcome = SKIPPED;
                return false;
            }
            outcome = execute(attempt.get());
            return true; // Executed, not a claim that the persisted status is COMPLETED.
        } finally {
            metrics.fds(source, outcome, started);
        }
    }

    private ProcessingMetrics.FdsOutcome execute(FdsStateService.Attempt attempt) {
        try {
            var snapshot = windows.recordAndSnapshot(attempt.event());
            states.finish(attempt, snapshot);
            return snapshot.historyStatus() == com.example.realtime.fraud.aggregation.FdsWindowSnapshot.HistoryStatus.WARMING_UP
                    ? INSUFFICIENT_HISTORY : FINISH_RETURNED;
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
