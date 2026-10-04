package com.example.realtime.operations;

import com.example.realtime.transfer.messaging.consumer.TransferCommandConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import javax.sql.DataSource;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class OperationsConfigurationTest {
    final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(OperationsConfiguration.class);

    @Test void disabledConfigurationDoesNotConnectOrStartWorkersIncludingNonWebContexts() {
        var source = mock(DataSource.class);
        runner.withBean(DataSource.class, () -> source).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(PendingBacklogInfoContributor.class);
            var info = WorkerInfoContributorTest.details(context.getBean(WorkerInfoContributor.class));
            assertThat(info.toString()).contains("DISABLED", "NOT_CHECKED");
            assertThat(context.getBean(TransferConsumerHealthIndicator.class).health().getStatus().getCode()).isEqualTo("UP");
            verifyNoInteractions(source);
        });
    }

    @Test void enabledConfigurationUsesExactListenerIdWithoutStartingIt() {
        var registry = mock(KafkaListenerEndpointRegistry.class);
        var container = mock(MessageListenerContainer.class);
        when(registry.getListenerContainer(TransferCommandConsumer.LISTENER_ID)).thenReturn(container);
        runner.withPropertyValues("app.kafka.consumer.transfer-command.enabled=true")
                .withBean(KafkaListenerEndpointRegistry.class, () -> registry).run(context -> {
                    assertThat(context.getBean(TransferConsumerHealthIndicator.class).health().getStatus().getCode()).isEqualTo("DOWN");
                    verify(registry).getListenerContainer(TransferCommandConsumer.LISTENER_ID);
                    verify(container, never()).start();
                });
    }

    @Test void notificationEnabledWithoutDatabaseReportsUnknownRatherThanFailingInfo() {
        runner.withPropertyValues("app.notification.enabled=true").run(context ->
                assertThat(WorkerInfoContributorTest.details(context.getBean(WorkerInfoContributor.class)).toString())
                        .contains("destinationState=UNKNOWN"));
    }

    @Test void backlogWithoutDatabaseReportsUnknownAndIncludesSeparateProcessingFlags() {
        runner.withPropertyValues("app.fds.aggregation.enabled=true", "app.notification.enabled=true")
                .run(context -> {
                    var details = PendingBacklogInfoContributorTest.details(context.getBean(PendingBacklogInfoContributor.class));
                    assertThat(details.get("processingConfiguration")).isEqualTo(java.util.Map.of(
                            "fdsAggregationEnabled", true, "fdsRecoveryEnabled", false,
                            "notificationEnabled", true, "notificationDispatchEnabled", false));
                    var snapshot = (PendingBacklogInfoContributor.Snapshot) details.get("snapshot");
                    assertThat(snapshot.fds().status()).isEqualTo("UNKNOWN");
                    assertThat(snapshot.notification().status()).isEqualTo("UNKNOWN");
                });
    }
}
