package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.support.KafkaTestcontainersConfiguration;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.KafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@ActiveProfiles("test")
@Import({
        PostgreSqlTestcontainersConfiguration.class,
        KafkaTestcontainersConfiguration.class,
        TransferCommandConsumerFailureIntegrationTest.ConsumerTestConfiguration.class
})
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "app.kafka.consumer.transfer-command.enabled=true"
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TransferCommandConsumerFailureIntegrationTest {

    private static final String TOPIC_NAME = "transfer-command";
    private static final String GROUP_ID = "settlement";

    @Autowired
    private TransferCommandProducer producer;

    @Autowired
    private AccountTransferRepository accountTransferRepository;

    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @Autowired
    private KafkaContainer kafkaContainer;

    @Test
    void stopsConsumerWithoutCommittingOffsetWhenSettlementFails() throws Exception {
        awaitConsumerRunning();
        TransferCommand command = new TransferCommand(
                UUID.randomUUID(),
                999_999L,
                1_000_000L,
                new BigDecimal("1000.00")
        );

        producer.publish(command);

        awaitConsumerStopped();
        assertThat(accountTransferRepository.findByRequestId(command.requestId())).isEmpty();
        assertThat(committedOffset()).isLessThan(1L);
    }

    @Test
    void stopsConsumerWithoutCommittingOffsetForMalformedJson() throws Exception {
        awaitConsumerRunning();

        publishRaw("{not-valid-json");

        awaitConsumerStopped();
        assertThat(committedOffset()).isLessThan(1L);
    }

    private void awaitConsumerRunning() {
        await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(listenerContainer().isRunning()).isTrue());
    }

    private void awaitConsumerStopped() {
        await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(listenerContainer().isRunning()).isFalse());
    }

    private MessageListenerContainer listenerContainer() {
        MessageListenerContainer container = listenerRegistry.getListenerContainer(
                TransferCommandConsumer.LISTENER_ID
        );
        if (container == null) {
            throw new IllegalStateException("transfer command listener container is missing");
        }
        return container;
    }

    private void publishRaw(String payload) throws Exception {
        Map<String, Object> properties = new HashMap<>();
        properties.put(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaContainer.getBootstrapServers()
        );
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

        try (KafkaProducer<String, String> rawProducer = new KafkaProducer<>(properties)) {
            rawProducer.send(new ProducerRecord<>(TOPIC_NAME, "malformed", payload))
                    .get(5, TimeUnit.SECONDS);
        }
    }

    private long committedOffset() throws Exception {
        Map<String, Object> properties = Map.of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaContainer.getBootstrapServers()
        );

        try (AdminClient adminClient = AdminClient.create(properties)) {
            Map<TopicPartition, OffsetAndMetadata> offsets = adminClient
                    .listConsumerGroupOffsets(GROUP_ID)
                    .partitionsToOffsetAndMetadata()
                    .get(5, TimeUnit.SECONDS);
            OffsetAndMetadata offset = offsets.get(new TopicPartition(TOPIC_NAME, 0));
            return offset == null ? -1L : offset.offset();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ConsumerTestConfiguration {

        @Bean
        NewTopic transferCommandTopic() {
            return TopicBuilder.name(TOPIC_NAME)
                    .partitions(1)
                    .replicas(1)
                    .build();
        }
    }
}
