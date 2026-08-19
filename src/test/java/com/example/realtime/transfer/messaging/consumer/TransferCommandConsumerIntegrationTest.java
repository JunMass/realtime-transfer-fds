package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.support.KafkaTestcontainersConfiguration;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.KafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@ActiveProfiles("test")
@Import({
        PostgreSqlTestcontainersConfiguration.class,
        KafkaTestcontainersConfiguration.class,
        TransferCommandConsumerIntegrationTest.ConsumerTestConfiguration.class
})
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "app.kafka.consumer.transfer-command.enabled=true"
)
class TransferCommandConsumerIntegrationTest {

    private static final String TOPIC_NAME = "transfer-command";
    private static final String GROUP_ID = "settlement";

    @Autowired
    private TransferCommandProducer producer;

    @Autowired
    private BlockingQueue<TransferCommand> receivedCommands;

    @Autowired
    private KafkaContainer kafkaContainer;

    @Test
    void receivesTransferCommandAndCommitsOffsetAfterSuccessfulHandling() throws Exception {
        TransferCommand command = new TransferCommand(
                UUID.randomUUID(),
                1L,
                2L,
                new BigDecimal("10000.00")
        );

        producer.publish(command);

        TransferCommand received = receivedCommands.poll(10, TimeUnit.SECONDS);
        assertThat(received).isEqualTo(command);

        await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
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

        @Bean
        BlockingQueue<TransferCommand> receivedCommands() {
            return new LinkedBlockingQueue<>();
        }

        @Bean
        TransferCommandHandler transferCommandHandler(
                BlockingQueue<TransferCommand> receivedCommands
        ) {
            return receivedCommands::add;
        }
    }
}
