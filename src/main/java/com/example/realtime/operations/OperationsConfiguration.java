package com.example.realtime.operations;

import com.example.realtime.fraud.notification.NotificationScheduler;
import com.example.realtime.fraud.service.FdsRecoveryScheduler;
import com.example.realtime.transfer.messaging.consumer.TransferCommandConsumer;
import com.example.realtime.transfer.messaging.consumer.TransferConsumerRestarts;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import javax.sql.DataSource;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class OperationsConfiguration {
    @Bean
    TransferConsumerHealthIndicator transferConsumerHealthIndicator(Environment env,
            ObjectProvider<KafkaListenerEndpointRegistry> registries) {
        return new TransferConsumerHealthIndicator(enabled(env, "app.kafka.consumer.transfer-command.enabled"), () -> {
            var registry = registries.getIfAvailable();
            return registry == null ? null : registry.getListenerContainer(TransferCommandConsumer.LISTENER_ID);
        });
    }

    @Bean
    WorkerInfoContributor workerInfoContributor(Environment env, TransferConsumerHealthIndicator consumer,
            ObjectProvider<FdsRecoveryScheduler> recovery, ObjectProvider<NotificationScheduler> notification,
            ObjectProvider<DataSource> dataSources, ObjectProvider<TransferConsumerRestarts> restarts) {
        return new WorkerInfoContributor(enabled(env, "app.fds.aggregation.enabled"),
                enabled(env, "app.fds.recovery.enabled"), enabled(env, "app.notification.enabled"),
                enabled(env, "app.notification.dispatch.enabled"), consumer,
                recovery::getIfAvailable, notification::getIfAvailable, () -> {
                    try {
                        var source = dataSources.getIfAvailable();
                        if (source == null) return "UNKNOWN";
                        // Do not change the application's shared JdbcTemplate or open a connection at startup.
                        var jdbc = new JdbcTemplate(source);
                        jdbc.setQueryTimeout(2);
                        return new NotificationDestinationObservation(jdbc).state();
                    } catch (RuntimeException failure) {
                        return "UNKNOWN";
                    }
                }, () -> {
                    var current = restarts.getIfAvailable();
                    return current == null ? null : current.observe();
                });
    }

    @Bean
    PendingBacklogInfoContributor pendingBacklogInfoContributor(Environment env,
            ObjectProvider<DataSource> dataSources) {
        var observation = new PendingBacklogObservation(() -> {
            var source = dataSources.getIfAvailable();
            if (source == null) return null;
            var jdbc = new JdbcTemplate(source);
            jdbc.setQueryTimeout(2);
            return jdbc;
        });
        return new PendingBacklogInfoContributor(observation, Map.of(
                "fdsAggregationEnabled", enabled(env, "app.fds.aggregation.enabled"),
                "fdsRecoveryEnabled", enabled(env, "app.fds.recovery.enabled"),
                "notificationEnabled", enabled(env, "app.notification.enabled"),
                "notificationDispatchEnabled", enabled(env, "app.notification.dispatch.enabled")));
    }

    private static boolean enabled(Environment env, String key) {
        return env.getProperty(key, Boolean.class, false);
    }
}
