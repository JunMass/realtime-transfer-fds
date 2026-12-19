package com.example.realtime.operations;

import com.example.realtime.fraud.notification.NotificationScheduler;
import com.example.realtime.fraud.service.FdsRecoveryScheduler;
import com.example.realtime.transfer.messaging.consumer.TransferConsumerRestarts;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.info.Info;
import java.time.Instant;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkerInfoContributorTest {
    final TransferConsumerHealthIndicator consumer = new TransferConsumerHealthIndicator(false, () -> null);

    @SuppressWarnings("unchecked")
    static Map<String, Object> details(WorkerInfoContributor contributor) {
        var builder = new Info.Builder();
        contributor.contribute(builder);
        return (Map<String, Object>) builder.build().get("operations");
    }

    @Test void disabledFlagsDoNotQueryDatabaseOrInstantiateWorkers() {
        var info = new WorkerInfoContributor(false, true, false, true, consumer,
                () -> { throw new AssertionError(); }, () -> { throw new AssertionError(); },
                () -> { throw new AssertionError(); });
        assertThat(details(info).toString()).contains("recoveryState=DISABLED", "workerState=DISABLED",
                "destinationState=NOT_CHECKED", "transferConsumer={state=DISABLED}");
    }

    @Test void scanObservationAndNotificationHaltAreReadWithoutExecutingWork() {
        var recovery = mock(FdsRecoveryScheduler.class);
        var notification = mock(NotificationScheduler.class);
        when(recovery.observation()).thenReturn(new FdsRecoveryScheduler.Observation(
                FdsRecoveryScheduler.ScanState.FAILED, Instant.EPOCH, Instant.EPOCH.plusSeconds(1), null));
        when(notification.isHalted()).thenReturn(true);
        var info = new WorkerInfoContributor(true, true, true, true, consumer,
                () -> recovery, () -> notification, () -> "STOPPED");
        assertThat(details(info).toString()).contains("recoveryState=FAILED", "workerState=HALTED",
                "destinationState=STOPPED", "1970-01-01T00:00:00Z");
        verify(recovery).observation();
        verify(notification).isHalted();
        verifyNoMoreInteractions(recovery, notification);
        assertThat(consumer.health().getStatus().getCode()).isEqualTo("UP");
    }

    @Test void missingWorkersAreNotReportedAsRunning() {
        var info = new WorkerInfoContributor(true, true, true, true, consumer,
                () -> null, () -> null, () -> "MISSING");
        assertThat(details(info).toString()).contains("recoveryState=MISSING", "workerState=MISSING");
    }

    @Test void callbackFailuresAreUnknownWithoutLeakingExceptions() {
        var info = new WorkerInfoContributor(true, true, true, true, consumer,
                () -> { throw new IllegalStateException("secret"); },
                () -> { throw new IllegalStateException("secret"); },
                () -> { throw new IllegalStateException("secret"); });
        assertThat(details(info).toString()).contains("recoveryState=UNKNOWN", "workerState=UNKNOWN",
                "destinationState=UNKNOWN").doesNotContain("secret");
    }

    @Test void stoppedConsumerSaysWhetherItWillRestartByItself() {
        var stopped = new TransferConsumerHealthIndicator(true, () -> mock(MessageListenerContainer.class));
        var info = new WorkerInfoContributor(false, false, false, false, stopped,
                () -> null, () -> null, () -> "NOT_CHECKED",
                () -> new TransferConsumerRestarts.Observation(TransferConsumerRestarts.Status.SCHEDULED, 1, 3,
                        Instant.parse("2026-12-19T12:00:30Z")));
        assertThat(details(info).toString()).contains("transferConsumer={state=STOPPED, "
                + "restart={status=SCHEDULED, used=1, limit=3, nextAt=2026-12-19T12:00:30Z}}");
    }

    @Test void restartDetailIsLeftOutWhileTheConsumerIsDisabledAndHidesFailures() {
        var disabled = new WorkerInfoContributor(false, false, false, false, consumer,
                () -> null, () -> null, () -> "NOT_CHECKED", () -> { throw new AssertionError(); });
        assertThat(details(disabled).toString()).contains("transferConsumer={state=DISABLED}");
        var stopped = new TransferConsumerHealthIndicator(true, () -> mock(MessageListenerContainer.class));
        var failing = new WorkerInfoContributor(false, false, false, false, stopped,
                () -> null, () -> null, () -> "NOT_CHECKED", () -> { throw new IllegalStateException("secret"); });
        assertThat(details(failing).toString()).contains("restart={status=UNKNOWN}").doesNotContain("secret");
    }

    @Test void manualNotificationModeAndNonHaltedWorkerAreDistinct() {
        var notification = mock(NotificationScheduler.class);
        var manualOnly = new WorkerInfoContributor(true, false, true, false, consumer,
                () -> { throw new AssertionError(); }, () -> { throw new AssertionError(); }, () -> "COOLDOWN");
        assertThat(details(manualOnly).toString()).contains("recoveryState=DISABLED",
                "workerState=DISABLED", "destinationState=COOLDOWN");
        var automatic = new WorkerInfoContributor(false, false, true, true, consumer,
                () -> null, () -> notification, () -> "OPEN");
        assertThat(details(automatic).toString()).contains("workerState=NOT_HALTED", "destinationState=OPEN");
    }
}
