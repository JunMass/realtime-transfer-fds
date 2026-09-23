package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.support.KafkaTestcontainersConfiguration;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import com.example.realtime.audit.repository.AuditLogRepository;
import com.example.realtime.audit.service.AuditLogService;
import com.example.realtime.transfer.messaging.producer.TransferDltPublisher;
import com.example.realtime.transfer.service.SettlementService;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import java.util.List;
import java.nio.charset.StandardCharsets;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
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

    @Autowired private AuditLogRepository audits;
    @MockitoSpyBean private TransferDltPublisher dltPublisher;
    @MockitoSpyBean private SettlementService settlement;
    @MockitoSpyBean private AuditLogService auditService;

    @Test
    void recoversBusinessFailureAndCommitsOffsetAfterBothAudits() throws Exception {
        awaitConsumerRunning();
        TransferCommand command = new TransferCommand(
                UUID.randomUUID(),
                999_999L,
                1_000_000L,
                new BigDecimal("1000.00")
        );

        producer.publish(command);

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        assertThat(accountTransferRepository.findByRequestId(command.requestId())).isEmpty();
        assertThat(listenerContainer().isRunning()).isTrue();
        assertThat(audits.findAll()).extracting("eventType").containsExactlyInAnyOrder("FINAL_FAILURE", "DLT_PUBLISHED");
        assertThat(readDlt(1).get(0).headers().lastHeader("dlt-error-code").value())
                .isEqualTo("ACCOUNT_NOT_FOUND".getBytes(StandardCharsets.UTF_8));
        verify(settlement).handle(command);
    }

    @Test
    void preservesMalformedJsonInDltAndCommitsOffset() throws Exception {
        awaitConsumerRunning();

        publishRaw("{not-valid-json");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        assertThat(audits.findAll()).hasSize(2).allSatisfy(audit -> assertThat(audit.getRequestId()).isNull());
        var dlt = readDlt(1).get(0);
        assertThat(dlt.value()).isEqualTo("{not-valid-json".getBytes(StandardCharsets.UTF_8));
        assertThat(dlt.key()).isEqualTo("malformed".getBytes(StandardCharsets.UTF_8));
        verify(settlement, never()).handle(any());
    }

    @Test
    void dltFailureStopsAndRestartSkipsSettlement() throws Exception {
        doThrow(new IllegalStateException("simulated broker failure")).doCallRealMethod()
                .when(dltPublisher).publishCommand(any(), anyString(), any());
        var command = new TransferCommand(UUID.randomUUID(), 999999L, 1000000L, new BigDecimal("1000.00"));
        producer.publish(command);
        awaitConsumerStopped();
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(audits.findAll()).extracting("eventType").containsExactly("FINAL_FAILURE");
        listenerContainer().start();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        verify(settlement).handle(command);
        assertThat(audits.count()).isEqualTo(2);
        assertThat(readDlt(1)).hasSize(1);
    }

    @Test
    void confirmationFailureStopsThenAllowsDuplicateDltOnRestart() throws Exception {
        doAnswer(invocation -> {
            com.example.realtime.audit.domain.AuditLog audit = invocation.getArgument(0);
            if ("DLT_PUBLISHED".equals(audit.getEventType())) throw new IllegalStateException("simulated confirmation failure");
            return invocation.callRealMethod();
        }).when(auditService).saveMessage(any());
        publishRaw("{not-valid-json");
        awaitConsumerStopped();
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(audits.count()).isEqualTo(1);
        doCallRealMethod().when(auditService).saveMessage(any());
        listenerContainer().start();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        assertThat(audits.count()).isEqualTo(2);
        assertThat(readDlt(2)).hasSize(2);
        verify(settlement, never()).handle(any());
    }

    @Test
    void unknownFailureStopsWithoutAuditDltOrOffset() throws Exception {
        doThrow(new IllegalStateException("unexpected state")).when(settlement).handle(any());
        producer.publish(new TransferCommand(UUID.randomUUID(), 1L, 2L, new BigDecimal("10.00")));
        awaitConsumerStopped();
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(audits.count()).isZero();
        verify(dltPublisher, never()).publishCommand(any(), anyString(), any());
        verify(dltPublisher, never()).publishRaw(any(), anyString(), any(), any());
    }

    private List<ConsumerRecord<byte[], byte[]>> readDlt(int expected) {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "dlt-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        try (var consumer = new KafkaConsumer<byte[], byte[]>(props)) {
            var partition = new TopicPartition("transfer-command-dlt", 0);
            consumer.assign(List.of(partition));
            consumer.seekToBeginning(List.of(partition));
            var records = new java.util.ArrayList<ConsumerRecord<byte[], byte[]>>();
            await().atMost(Duration.ofSeconds(15)).until(() -> {
                consumer.poll(Duration.ofMillis(200)).forEach(records::add);
                return records.size() >= expected;
            });
            return records;
        }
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

        @Bean NewTopic transferDltTopic() {
            return TopicBuilder.name("transfer-command-dlt").partitions(1).replicas(1).build();
        }

        @Bean
        NewTopic transferCommandTopic() {
            return TopicBuilder.name(TOPIC_NAME)
                    .partitions(1)
                    .replicas(1)
                    .build();
        }
    }
}
