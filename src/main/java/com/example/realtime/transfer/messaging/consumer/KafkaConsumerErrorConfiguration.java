package com.example.realtime.transfer.messaging.consumer;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.core.env.Environment;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;

@Configuration(proxyBeanMethods = false)
public class KafkaConsumerErrorConfiguration {

    @Bean(name = TransferCommandConsumer.CONTAINER_FACTORY)
    ConcurrentKafkaListenerContainerFactory<Object, Object> transferCommandKafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
            ConsumerFactory<Object, Object> consumerFactory,
            KafkaTopicIds topicIds,
            TransferConsumerRestarts restarts
    ) {
        ConcurrentKafkaListenerContainerFactory<Object, Object> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        configurer.configure(factory, consumerFactory);
        // Keep the original bytes until explicit decoding inside the recovery boundary.
        var properties = new HashMap<String, Object>(consumerFactory.getConfigurationProperties());
        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        properties.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 1);
        properties.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, 300000);
        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        factory.setConsumerFactory(new DefaultKafkaConsumerFactory<>(properties));
        factory.getContainerProperties().setSyncCommits(true);
        factory.getContainerProperties().setAckMode(org.springframework.kafka.listener.ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        factory.getContainerProperties().setSyncCommitTimeout(Duration.ofSeconds(10));
        // Unknown failures still stop the container without acknowledging the record; a few delayed restarts follow.
        factory.setCommonErrorHandler(new RestartingContainerStoppingErrorHandler(restarts));
        // Ask the broker for topic IDs again after every assignment; a topic may have been recreated.
        factory.getContainerProperties().setConsumerRebalanceListener(topicIds);
        return factory;
    }

    @Bean
    TransferConsumerRestarts transferConsumerRestarts(Environment environment,
            ObjectProvider<KafkaListenerEndpointRegistry> registries) {
        return TransferConsumerRestarts.create(restartDelays(environment), () -> {
            var registry = registries.getIfAvailable();
            return registry == null ? null : registry.getListenerContainer(TransferCommandConsumer.LISTENER_ID);
        });
    }

    /** An empty value switches restarts off; a missing one too, so older configurations keep the manual policy. */
    static List<Duration> restartDelays(Environment environment) {
        String raw = environment.getProperty(TransferConsumerRestarts.DELAYS_PROPERTY);
        if (raw != null && raw.isBlank()) {
            return List.of();
        }
        return Binder.get(environment)
                .bind(TransferConsumerRestarts.DELAYS_PROPERTY, Bindable.listOf(Duration.class))
                .orElse(List.of());
    }
}
