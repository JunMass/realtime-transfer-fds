package com.example.realtime.operations;

import com.example.realtime.fraud.notification.NotificationScheduler;
import com.example.realtime.fraud.service.FdsRecoveryScheduler;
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

    public WorkerInfoContributor(boolean aggregationEnabled, boolean recoveryEnabled,
            boolean notificationEnabled, boolean dispatchEnabled, TransferConsumerHealthIndicator consumer,
            Supplier<FdsRecoveryScheduler> recovery, Supplier<NotificationScheduler> notification,
            Supplier<String> destination) {
        this.aggregationEnabled = aggregationEnabled;
        this.recoveryEnabled = recoveryEnabled;
        this.notificationEnabled = notificationEnabled;
        this.dispatchEnabled = dispatchEnabled;
        this.consumer = consumer;
        this.recovery = recovery;
        this.notification = notification;
        this.destination = destination;
    }

    @Override public void contribute(Info.Builder builder) {
        builder.withDetail("operations", Map.of(
                "transferConsumer", Map.of("state", consumer.state().name()),
                "fds", fds(), "notification", notifications()));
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
