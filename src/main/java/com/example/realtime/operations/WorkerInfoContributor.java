package com.example.realtime.operations;

import com.example.realtime.fraud.notification.NotificationScheduler;
import com.example.realtime.fraud.service.FdsRecoveryScheduler;
import com.example.realtime.transfer.messaging.consumer.TransferConsumerRestarts;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Safe diagnostic metadata only. Worker degradation does not itself make API readiness fail. */
public final class WorkerInfoContributor implements InfoContributor {
    private final boolean aggregationEnabled;
    private final boolean recoveryEnabled;
    private final boolean notificationEnabled;
    private final boolean dispatchEnabled;
    private final TransferConsumerHealthIndicator consumer;
    private final Supplier<FdsRecoveryScheduler> recovery;
    private final Supplier<NotificationScheduler> notification;
    private final Supplier<String> destination;
    private final Supplier<TransferConsumerRestarts.Observation> restarts;

    public WorkerInfoContributor(boolean aggregationEnabled, boolean recoveryEnabled,
            boolean notificationEnabled, boolean dispatchEnabled, TransferConsumerHealthIndicator consumer,
            Supplier<FdsRecoveryScheduler> recovery, Supplier<NotificationScheduler> notification,
            Supplier<String> destination) {
        this(aggregationEnabled, recoveryEnabled, notificationEnabled, dispatchEnabled, consumer, recovery,
                notification, destination, () -> null);
    }

    public WorkerInfoContributor(boolean aggregationEnabled, boolean recoveryEnabled,
            boolean notificationEnabled, boolean dispatchEnabled, TransferConsumerHealthIndicator consumer,
            Supplier<FdsRecoveryScheduler> recovery, Supplier<NotificationScheduler> notification,
            Supplier<String> destination, Supplier<TransferConsumerRestarts.Observation> restarts) {
        this.aggregationEnabled = aggregationEnabled;
        this.recoveryEnabled = recoveryEnabled;
        this.notificationEnabled = notificationEnabled;
        this.dispatchEnabled = dispatchEnabled;
        this.consumer = consumer;
        this.recovery = recovery;
        this.notification = notification;
        this.destination = destination;
        this.restarts = restarts;
    }

    @Override public void contribute(Info.Builder builder) {
        builder.withDetail("operations", Map.of(
                "transferConsumer", transferConsumer(),
                "fds", fds(), "notification", notifications()));
    }

    /** The restart detail says whether a stopped listener will come back by itself or needs an operator. */
    private Map<String, Object> transferConsumer() {
        Map<String, Object> details = new LinkedHashMap<>();
        var state = consumer.state();
        details.put("state", state.name());
        if (state == TransferConsumerHealthIndicator.State.DISABLED) {
            return details;
        }
        try {
            var restart = restarts.get();
            if (restart != null) {
                Map<String, Object> restartDetails = new LinkedHashMap<>();
                restartDetails.put("status", restart.status().name());
                restartDetails.put("used", restart.used());
                restartDetails.put("limit", restart.limit());
                restartDetails.put("nextAt", restart.nextAt() == null ? null : restart.nextAt().toString());
                details.put("restart", restartDetails);
            }
        } catch (RuntimeException failure) {
            details.put("restart", Map.of("status", "UNKNOWN"));
        }
        return details;
    }

    private Map<String, Object> fds() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("aggregationEnabled", aggregationEnabled);
        details.put("recoveryEnabled", recoveryEnabled);
        if (!aggregationEnabled || !recoveryEnabled) {
            details.put("recoveryState", "DISABLED");
            return details;
        }
        try {
            var scheduler = recovery.get();
            if (scheduler == null) {
                details.put("recoveryState", "MISSING");
            } else {
                var scan = scheduler.observation();
                details.put("recoveryState", scan.state().name());
                details.put("lastScanStartedAt", scan.startedAt() == null ? null : scan.startedAt().toString());
                details.put("lastScanFinishedAt", scan.finishedAt() == null ? null : scan.finishedAt().toString());
                details.put("lastScanCompletedAt", scan.lastCompletedAt() == null ? null : scan.lastCompletedAt().toString());
            }
        } catch (RuntimeException failure) {
            details.put("recoveryState", "UNKNOWN");
        }
        return details;
    }

    private Map<String, Object> notifications() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("enabled", notificationEnabled);
        details.put("dispatchEnabled", dispatchEnabled);
        String state = "DISABLED";
        if (notificationEnabled && dispatchEnabled) {
            try {
                var scheduler = notification.get();
                state = scheduler == null ? "MISSING" : scheduler.isHalted() ? "HALTED" : "NOT_HALTED";
            } catch (RuntimeException failure) {
                state = "UNKNOWN";
            }
        }
        details.put("workerState", state);
        String destinationState = "NOT_CHECKED";
        if (notificationEnabled) {
            try {
                destinationState = destination.get();
            } catch (RuntimeException failure) {
                destinationState = "UNKNOWN";
            }
        }
        details.put("destinationState", destinationState);
        return details;
    }
}
