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
import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import java.sql.SQLException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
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
    @MockitoSpyBean private TransferCommandConsumer consumer;
    @Autowired private TransferRecordProcessor processor;
    @Autowired private AccountRepository accounts;
    @Autowired private TransactionFailureProbe transactionProbe;

    @Test
    void retriesRolledBackTransactionsWithDifferentErrorsThenCommitsOnce() throws Exception {
        var source = saveAccount("10000.00");
        var target = saveAccount("5000.00");
        var command = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        transactionProbe.failuresRemaining.set(2);

        producer.publish(command);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        assertThat(transactionProbe.transactionIds).hasSize(3).doesNotHaveDuplicates();
        assertThat(transactionProbe.attemptTimes.get(1) - transactionProbe.attemptTimes.get(0))
                .isGreaterThanOrEqualTo(Duration.ofSeconds(1).toNanos());
        assertThat(transactionProbe.attemptTimes.get(2) - transactionProbe.attemptTimes.get(1))
                .isGreaterThanOrEqualTo(Duration.ofSeconds(1).toNanos());
        assertBalances(source, target, "9000.00", "6000.00");
        assertThat(accountTransferRepository.count()).isEqualTo(1);
        assertThat(audits.count()).isZero();
        verify(settlement, times(3)).handle(command);
        verify(dltPublisher, never()).publishCommand(any(), anyString(), any());
    }

    @Test
    void pendingTransactionAndRetryDoNotLetNextRecordAdvanceOffset() throws Exception {
        var source = saveAccount("10000.00");
        var target = saveAccount("5000.00");
        var first = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        var second = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("2000.00"));
        transactionProbe.failuresRemaining.set(1);
        transactionProbe.entered = new CountDownLatch(1);
        transactionProbe.release = new CountDownLatch(1);
        producer.publish(first);
        try {
            assertThat(transactionProbe.entered.await(15, TimeUnit.SECONDS)).isTrue();
            producer.publish(second);
            await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
                assertThat(committedOffset()).isLessThan(1L);
                assertThat(accountTransferRepository.count()).isZero();
                assertBalances(source, target, "10000.00", "5000.00");
                verify(settlement, never()).handle(second);
            });
        } finally {
            transactionProbe.release.countDown();
        }
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(2L));
        var order = inOrder(settlement);
        order.verify(settlement, times(2)).handle(first);
        order.verify(settlement).handle(second);
        assertBalances(source, target, "7000.00", "8000.00");
        assertThat(accountTransferRepository.count()).isEqualTo(2);
        assertThat(audits.count()).isZero();
    }

    @Test
    void exhaustedTransactionsRollbackBeforeFailureAuditAndDlt() throws Exception {
        var source = saveAccount("10000.00");
        var target = saveAccount("5000.00");
        var command = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        transactionProbe.failuresRemaining.set(3);

        producer.publish(command);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        assertThat(transactionProbe.transactionIds).hasSize(3).doesNotHaveDuplicates();
        assertBalances(source, target, "10000.00", "5000.00");
        assertThat(accountTransferRepository.count()).isZero();
        assertThat(audits.findAll()).hasSize(2).allSatisfy(audit -> {
            assertThat(audit.getAttemptCount()).isEqualTo(3);
            assertThat(audit.getErrorCode()).isEqualTo("RETRIES_EXHAUSTED");
        });
        assertThat(readDlt(1)).hasSize(1);
        verify(settlement, times(3)).handle(command);
    }

    @Test
    void initialAuditFailureStopsBeforeDltAndRestartProcessesAgain() throws Exception {
        doThrow(new IllegalStateException("simulated audit storage failure"))
                .when(auditService).saveMessage(any());
        var command = new TransferCommand(UUID.randomUUID(), 999999L, 1000000L, new BigDecimal("1000.00"));
        producer.publish(command);
        awaitConsumerStopped();
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(audits.count()).isZero();
        verify(dltPublisher, never()).publishCommand(any(), anyString(), any());
        doCallRealMethod().when(auditService).saveMessage(any());
        listenerContainer().start();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        assertThat(audits.count()).isEqualTo(2);
        verify(settlement, times(2)).handle(command);
        assertThat(readDlt(1)).hasSize(1);
    }

    @Test
    void ackFailureAfterRecoveryReplaysWithoutRepeatingSettlementOrDlt() throws Exception {
        var interruptOnce = new AtomicBoolean(true);
        doAnswer(invocation -> {
            ConsumerRecord<byte[], byte[]> received = invocation.getArgument(0);
            if (interruptOnce.getAndSet(false)) {
                new TransferCommandConsumer(processor).consume(received, () -> {
                    throw new IllegalStateException("simulated recovery ACK failure");
                });
            } else {
                invocation.callRealMethod();
            }
            return null;
        }).when(consumer).consume(any(ConsumerRecord.class), any());
        var command = new TransferCommand(UUID.randomUUID(), 999999L, 1000000L, new BigDecimal("1000.00"));
        producer.publish(command);
        awaitConsumerStopped();
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(audits.count()).isEqualTo(2);
        var originalIds = audits.findAll().stream().map(audit -> audit.getId()).toList();
        listenerContainer().start();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        assertThat(audits.findAll()).extracting("id").containsExactlyInAnyOrderElementsOf(originalIds);
        verify(settlement).handle(command);
        verify(dltPublisher).publishCommand(any(), anyString(), any());
        verify(dltPublisher, never()).publishRaw(any(), anyString(), any(), any());
        verify(consumer, times(2)).consume(any(ConsumerRecord.class), any());
    }

    @Test
    void newMessageAndManualDltReplayWithSameRequestIdCanSucceedOnlyOnce() throws Exception {
        var source = saveAccount("100.00");
        var target = saveAccount("500.00");
        var command = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        producer.publish(command);
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        var failed = readDlt(1).get(0);
        assertBalances(source, target, "100.00", "500.00");
        source.deposit(new BigDecimal("1000.00"));
        accounts.saveAndFlush(source);
        producer.publish(command);
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(2L));
        // Simulate an operator republishing the DLT payload as a NEW source record.
        publishRaw(new String(failed.key(), StandardCharsets.UTF_8), new String(failed.value(), StandardCharsets.UTF_8));
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(3L));
        assertBalances(source, target, "100.00", "1500.00");
        assertThat(accountTransferRepository.count()).isEqualTo(1);
        assertThat(audits.findAll()).hasSize(2).allSatisfy(audit -> {
            assertThat(audit.getSourceOffset()).isZero();
            assertThat(audit.getRequestId()).isEqualTo(command.requestId());
        });
        verify(dltPublisher).publishCommand(any(), anyString(), any());
        verify(settlement, times(3)).handle(command);
    }

    private Account saveAccount(String balance) {
        return accounts.saveAndFlush(Account.create(UUID.randomUUID().toString(), new BigDecimal(balance)));
    }

    private void assertBalances(Account source, Account target, String sourceBalance, String targetBalance) {
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo(sourceBalance);
        assertThat(accounts.findById(target.getId()).orElseThrow().getBalance()).isEqualByComparingTo(targetBalance);
    }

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
        publishRaw("malformed", payload);
    }

    private void publishRaw(String key, String payload) throws Exception {
        Map<String, Object> properties = new HashMap<>();
        properties.put(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaContainer.getBootstrapServers()
        );
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

        try (KafkaProducer<String, String> rawProducer = new KafkaProducer<>(properties)) {
            rawProducer.send(new ProducerRecord<>(TOPIC_NAME, key, payload))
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

        @Bean TransactionFailureProbe transactionFailureProbe(JdbcTemplate jdbc) {
            return new TransactionFailureProbe(jdbc);
        }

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

    /** Inject after real SQL writes, before commit. SQLState is simulated; rollback and tx IDs are real. */
    static class TransactionFailureProbe {
        final JdbcTemplate jdbc;
        final AtomicInteger failuresRemaining = new AtomicInteger();
        final List<Long> transactionIds = new CopyOnWriteArrayList<>();
        final List<Long> attemptTimes = new CopyOnWriteArrayList<>();
        volatile CountDownLatch entered;
        volatile CountDownLatch release;

        TransactionFailureProbe(JdbcTemplate jdbc) { this.jdbc = jdbc; }

        @EventListener
        public void beforeCommit(TransferCompletedEvent event) {
            transactionIds.add(jdbc.queryForObject("select txid_current()", Long.class));
            attemptTimes.add(System.nanoTime());
            if (entered != null && transactionIds.size() == 1) {
                entered.countDown();
                try {
                    if (!release.await(8, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("test transaction release timed out");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("test transaction interrupted", interrupted);
                }
            }
            int remaining = failuresRemaining.getAndUpdate(value -> Math.max(0, value - 1));
            if (remaining > 0) {
                throw new RuntimeException(new SQLException("injected transient failure", remaining % 2 == 0 ? "40P01" : "40001"));
            }
        }
    }
}
