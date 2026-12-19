package com.example.realtime.transfer.messaging.producer;

import com.example.realtime.support.KafkaTestcontainersConfiguration;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.ConfluentKafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@Import({
        PostgreSqlTestcontainersConfiguration.class,
        KafkaTestcontainersConfiguration.class,
        TransferCommandProducerIntegrationTest.TopicConfiguration.class
})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class TransferCommandProducerIntegrationTest {

    private static final String TOPIC_NAME = "transfer-command";

    @Autowired
    private TransferCommandProducer producer;

    @Autowired
    private ConfluentKafkaContainer kafkaContainer;

    @Autowired
    private JsonMapper objectMapper;

    @Test
    void publishesTransferCommandWithExpectedKeyAndJsonPayload() throws Exception {
        UUID requestId = UUID.randomUUID();
        TransferCommand command = new TransferCommand(
                requestId,
                1L,
                2L,
                new BigDecimal("10000.00")
        );

        try (Consumer<String, String> consumer = createConsumer()) {
            consumer.subscribe(List.of(TOPIC_NAME));

            producer.publish(command);

            ConsumerRecord<String, String> record = KafkaTestUtils.getSingleRecord(
                    consumer,
                    TOPIC_NAME,
                    Duration.ofSeconds(10)
            );

            assertThat(record.topic()).isEqualTo(TOPIC_NAME);
            assertThat(record.key()).isEqualTo("1");
            assertThat(record.headers().lastHeader("__TypeId__")).isNull();

            JsonNode payload = objectMapper.readTree(record.value());
            assertThat(payload.size()).isEqualTo(4);
            assertThat(payload.get("requestId").asString()).isEqualTo(requestId.toString());
            assertThat(payload.get("sourceAccountId").asLong()).isEqualTo(1L);
            assertThat(payload.get("targetAccountId").asLong()).isEqualTo(2L);
            assertThat(payload.get("amount").decimalValue())
                    .isEqualByComparingTo("10000.00");
        }
    }

    private Consumer<String, String> createConsumer() {
        Map<String, Object> properties = new HashMap<>();
        properties.put(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaContainer.getBootstrapServers()
        );
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, "transfer-command-producer-integration-test");
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        return new KafkaConsumer<>(properties);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TopicConfiguration {

        @Bean
        NewTopic transferCommandTopic() {
            return TopicBuilder.name(TOPIC_NAME)
                    .partitions(1)
                    .replicas(1)
                    .build();
        }
    }
}
