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
import com.example.realtime.transfer.service.CompletedTransferLookup;
import com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService;
import com.example.realtime.transfer.domain.AccountTransfer;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.kafka.support.Acknowledgment;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.clients.consumer.CommitFailedException;
import org.apache.kafka.common.errors.RebalanceInProgressException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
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
import org.apache.kafka.clients.consumer.CloseOptions;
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
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.context.ContextConfiguration;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Testcontainers
@ActiveProfiles("test")
@Import({
        PostgreSqlTestcontainersConfiguration.class,
        TransferCommandConsumerFailureIntegrationTest.ConsumerTestConfiguration.class
})
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "app.kafka.consumer.transfer-command.enabled=true",
                // These tests start the stopped listener by hand; automatic restarts have their own test.
                "app.kafka.consumer.transfer-command.restart-delays="
        }
)
@ContextConfiguration(initializers = TransferCommandConsumerFailureIntegrationTest.IsolatedKafkaNames.class)
// Every test still gets a fresh Spring context and PostgreSQL container. Only the Kafka broker
// is shared, and IsolatedKafkaNames gives each context its own topics and consumer group, so
// offsets start at 0 and no record, commit or DLT entry from another test is visible.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TransferCommandConsumerFailureIntegrationTest {
    // Typed matcher; any(ConsumerRecord.class) is a raw type.
    private static ConsumerRecord<byte[], byte[]> anyRecord() { return any(); }


    // Started once for the class. In a local run, a broker per test took about 8.8 of each test's 12.6 s startup.
    @Container
    @ServiceConnection
    static final ConfluentKafkaContainer KAFKA = new ConfluentKafkaContainer(KafkaTestcontainersConfiguration.IMAGE);

    @Value("${app.kafka.topics.transfer-command}") private String topicName;
    @Value("${app.kafka.topics.transfer-command-dlt}") private String dltTopicName;
    @Value("${spring.kafka.consumer.group-id}") private String groupId;

    @Autowired
    private TransferCommandProducer producer;

    @Autowired
    private AccountTransferRepository accountTransferRepository;

    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @Autowired private AuditLogRepository audits;
    @MockitoSpyBean private TransferDltPublisher dltPublisher;
    @MockitoSpyBean private SettlementService settlement;
    @MockitoSpyBean private AuditLogService auditService;
    @MockitoSpyBean private TransferCommandConsumer consumer;
    @Autowired private TransferRecordProcessor processor;
    @Autowired private AccountRepository accounts;
    @Autowired private TransactionFailureProbe transactionProbe;
    @Autowired private JsonMapper mapper;
    @Autowired private TransferFailureRecoveryService recovery;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private TransferMessageTransactions messageTransactions;
    @Autowired private KafkaTopicIds topicIds;
    @MockitoSpyBean private CompletedTransferLookup completedLookup;

    @Test
    void rawInvalidInputsPreserveBytesAndStripUntrustedHeaders() throws Exception {
        var command = new TransferCommand(UUID.randomUUID(), 1L, 2L, new BigDecimal("10.00"));
        byte[][] keys = {new byte[]{(byte) 0xff}, new byte[]{49}, null, null, null};
        byte[][] values = {mapper.writeValueAsBytes(command), new byte[]{(byte) 0xff}, null,
                new byte[0], "{} {}".getBytes(StandardCharsets.UTF_8)};
        for (int index = 0; index < values.length; index++) {
            publishBytes(keys[index], values[index]);
        }
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(values.length));
        var records = readDlt(values.length);
        assertThat(records).hasSize(values.length);
        for (int index = 0; index < values.length; index++) {
            var record = records.get(index);
            assertThat(record.key()).isEqualTo(keys[index]);
            assertThat(record.value()).isEqualTo(values[index]);
            assertThat(record.partition()).isZero();
            assertThat(record.headers().lastHeader("Authorization")).isNull();
            assertThat(record.headers().lastHeader("__TypeId__")).isNull();
            assertThat(new String(record.headers().lastHeader(TransferDltPublisher.ERROR_CODE).value(), StandardCharsets.UTF_8))
                    .isEqualTo("INVALID_MESSAGE");
            assertThat(java.nio.ByteBuffer.wrap(record.headers().lastHeader(TransferDltPublisher.ORIGINAL_OFFSET).value()).getLong())
                    .isEqualTo(index);
        }
        assertThat(audits.findAll()).hasSize(values.length * 2).allSatisfy(audit -> {
            assertThat(audit.getRequestId()).isNull();
            assertThat(audit.getErrorCode()).isEqualTo("INVALID_MESSAGE");
        });
        verify(settlement, never()).handle(any());
    }

    @Test
    void simulatedLostCommitResponseRechecksRealCommittedTransferBeforeAck() throws Exception {
        var source = saveAccount("10000.00");
        var target = saveAccount("5000.00");
        var command = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        var boundary = mock(TransferMessageTransactions.class);
        doAnswer(invocation -> messageTransactions.prepare(invocation.getArgument(0)))
                .when(boundary).prepare(any());
        when(boundary.confirmCompleted(any())).thenAnswer(invocation ->
                messageTransactions.confirmCompleted(invocation.getArgument(0)));
        when(boundary.settle(any(), any(), any())).thenAnswer(invocation -> {
            messageTransactions.settle(invocation.getArgument(0), invocation.getArgument(1), settlement);
            // The outer protected transaction has committed before losing its response.
            throw new TransactionSystemException("simulated lost commit response");
        });
        useProcessorAtConsumerBoundary(new TransferRecordProcessor(settlement, completedLookup, auditService,
                recovery, mapper, groupId, boundary, topicIds));
        producer.publish(command);
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        verify(completedLookup).find(command);
        assertBalances(source, target, "9000.00", "6000.00");
        assertThat(accountTransferRepository.count()).isEqualTo(1);
        assertThat(audits.count()).isZero();
        verifyNoInteractions(dltPublisher);
    }

    @Test
    void uncertainOutcomeWithoutCommittedTransferStopsWithoutFailureDecision() throws Exception {
        var command = new TransferCommand(UUID.randomUUID(), 1L, 2L, new BigDecimal("10.00"));
        useHandlerAtConsumerBoundary(received -> { throw new TransactionSystemException("simulated uncertain outcome"); });
        producer.publish(command);
        awaitConsumerStopped();
        verify(completedLookup).find(command);
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(accountTransferRepository.count()).isZero();
        assertThat(audits.count()).isZero();
        verifyNoInteractions(dltPublisher);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void realRequestIdConstraintRollbackIsRecheckedForMatchOrConflict(boolean differentPayload) throws Exception {
        var source = saveAccount("10000.00");
        var target = saveAccount("5000.00");
        var winner = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        settlement.handle(winner);
        var incoming = new TransferCommand(winner.requestId(), source.getId(), target.getId(),
                new BigDecimal(differentPayload ? "2000.00" : "1000.00"));
        var transactions = new TransactionTemplate(transactionManager);
        // Force the database constraint path, bypassing Settlement's normal duplicate pre-check.
        useHandlerAtConsumerBoundary(received -> transactions.executeWithoutResult(status -> {
            var debit = accounts.findByIdForUpdate(source.getId()).orElseThrow();
            var credit = accounts.findByIdForUpdate(target.getId()).orElseThrow();
            debit.withdraw(received.amount());
            credit.deposit(received.amount());
            accounts.flush();
            var duplicate = AccountTransfer.request(received.requestId(), debit, credit, received.amount());
            duplicate.complete();
            accountTransferRepository.saveAndFlush(duplicate);
        }));
        producer.publish(incoming);
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        verify(completedLookup).find(incoming);
        assertBalances(source, target, "9000.00", "6000.00");
        assertThat(accountTransferRepository.count()).isEqualTo(1);
        if (differentPayload) {
            assertThat(audits.findAll()).hasSize(2).allSatisfy(audit -> assertThat(audit.getErrorCode()).isEqualTo("REQUEST_CONFLICT"));
            assertThat(readDlt(1)).hasSize(1);
        } else {
            assertThat(audits.count()).isZero();
            verifyNoInteractions(dltPublisher);
        }
    }

    @Test
    void pausedBrokerDuringDltPublicationStopsWithoutCommittingOffset() throws Exception {
        var pauseCount = new AtomicInteger();
        var publicationNanos = new java.util.concurrent.atomic.AtomicLong();
        doAnswer(invocation -> {
            var docker = KAFKA.getDockerClient();
            docker.pauseContainerCmd(KAFKA.getContainerId()).exec();
            pauseCount.incrementAndGet();
            long started = System.nanoTime();
            try {
                return invocation.callRealMethod();
            } finally {
                publicationNanos.set(System.nanoTime() - started);
                docker.unpauseContainerCmd(KAFKA.getContainerId()).exec();
            }
        }).when(dltPublisher).publishCommand(any(), anyString(), any());
        var command = new TransferCommand(UUID.randomUUID(), 999999L, 1000000L, new BigDecimal("10.00"));
        producer.publish(command);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(listenerContainer().isRunning()).isFalse());
        assertThat(pauseCount.get()).isEqualTo(1);
        assertThat(publicationNanos.get()).isPositive().isLessThan(Duration.ofSeconds(20).toNanos());
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(audits.findAll()).extracting("eventType").containsExactly("FINAL_FAILURE");
        listenerContainer().start();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        assertThat(audits.count()).isEqualTo(2);
        verify(settlement).handle(command);
        // A timed-out send can still appear later; do not assert exactly one DLT record.
        assertThat(readDlt(1)).isNotEmpty();
    }

    @Test
    void ownershipMovesWhileOldDeliveryWaitsAfterCommitWithoutRepeatingBalanceChange() throws Exception {
        listenerContainer().stop();
        var source = saveAccount("10000.00");
        var target = saveAccount("5000.00");
        var command = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        var committedBeforeAck = new CountDownLatch(1);
        var releaseOldDelivery = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(2);
        try {
            producer.publish(command);
            var oldDelivery = workers.submit(() -> {
                var client = newSettlementClient("old-owner", 1000);
                try {
                    client.subscribe(List.of(topicName));
                    var record = pollOne(client);
                    processor.process(record);
                    committedBeforeAck.countDown();
                    // No poll: heartbeat thread relinquishes ownership when max.poll.interval expires.
                    if (!releaseOldDelivery.await(45, TimeUnit.SECONDS)) throw new TimeoutException("old owner release timed out");
                    org.assertj.core.api.Assertions.assertThatThrownBy(() -> client.commitSync(Map.of(
                            new TopicPartition(record.topic(), record.partition()), new OffsetAndMetadata(record.offset() + 1)), Duration.ofSeconds(5)))
                            .isInstanceOfAny(CommitFailedException.class, RebalanceInProgressException.class);
                    return record.offset();
                } finally {
                    client.close(CloseOptions.timeout(Duration.ofSeconds(3)));
                }
            });
            assertThat(committedBeforeAck.await(20, TimeUnit.SECONDS)).isTrue();
            assertThat(committedOffset()).isLessThan(1L);
            var newDelivery = workers.submit(() -> {
                var client = newSettlementClient("new-owner", 10000);
                try {
                    client.subscribe(List.of(topicName));
                    var record = pollOne(client);
                    processor.process(record);
                    client.commitSync(Map.of(new TopicPartition(record.topic(), record.partition()),
                            new OffsetAndMetadata(record.offset() + 1)), Duration.ofSeconds(5));
                    return record.offset();
                } finally {
                    client.close(CloseOptions.timeout(Duration.ofSeconds(3)));
                }
            });
            assertThat(newDelivery.get(30, TimeUnit.SECONDS)).isZero();
            assertThat(oldDelivery.isDone()).isFalse();
            assertThat(committedOffset()).isEqualTo(1L);
            assertBalances(source, target, "9000.00", "6000.00");
            assertThat(accountTransferRepository.count()).isEqualTo(1);
            assertThat(audits.count()).isZero();
            verify(settlement).handle(command);
            releaseOldDelivery.countDown();
            assertThat(oldDelivery.get(10, TimeUnit.SECONDS)).isZero();
        } finally {
            releaseOldDelivery.countDown();
            workers.shutdownNow();
            assertThat(workers.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private void useHandlerAtConsumerBoundary(TransferCommandHandler handler) {
        useProcessorAtConsumerBoundary(new TransferRecordProcessor(handler, completedLookup, auditService,
                recovery, mapper, groupId, messageTransactions, topicIds));
    }

    private void useProcessorAtConsumerBoundary(TransferRecordProcessor testProcessor) {
        doAnswer(invocation -> {
            ConsumerRecord<byte[], byte[]> record = invocation.getArgument(0);
            Acknowledgment acknowledgment = invocation.getArgument(1);
            new TransferCommandConsumer(testProcessor).consume(record, acknowledgment);
            return null;
        }).when(consumer).consume(anyRecord(), any());
    }

    private KafkaConsumer<byte[], byte[]> newSettlementClient(String clientId, int pollInterval) {
        var properties = new HashMap<String, Object>();
        properties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        properties.put(ConsumerConfig.CLIENT_ID_CONFIG, clientId);
        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 1);
        properties.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, pollInterval);
        // The old callback does not poll/flush LeaveGroup while blocked. Bound the broker's
        // membership expiry too, instead of inheriting a 45s session inside a 20s test wait.
        properties.put(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, 6000);
        properties.put(ConsumerConfig.HEARTBEAT_INTERVAL_MS_CONFIG, 500);
        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        return new KafkaConsumer<>(properties);
    }

    private ConsumerRecord<byte[], byte[]> pollOne(KafkaConsumer<byte[], byte[]> client) throws TimeoutException {
        long started = System.nanoTime();
        while (System.nanoTime() - started < Duration.ofSeconds(20).toNanos()) {
            var records = client.poll(Duration.ofMillis(100));
            if (!records.isEmpty()) return records.iterator().next();
        }
        throw new TimeoutException("test consumer did not receive a record");
    }

    private void publishBytes(byte[] key, byte[] value) throws Exception {
        var properties = new HashMap<String, Object>();
        properties.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        try (var client = new KafkaProducer<byte[], byte[]>(properties)) {
            var record = new ProducerRecord<byte[], byte[]>(topicName, 0, key, value);
            record.headers().add("Authorization", new byte[]{1});
            record.headers().add("__TypeId__", new byte[]{1});
            record.headers().add(TransferDltPublisher.ORIGINAL_OFFSET, new byte[]{99});
            client.send(record).get(5, TimeUnit.SECONDS);
        }
    }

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
        // Configure the spy target, without invoking MANDATORY advice outside a transaction.
        AuditLogService auditTarget = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(auditService);
        doThrow(new IllegalStateException("simulated audit storage failure"))
                .when(auditTarget).saveMessageInCurrentTransaction(any());
        var command = new TransferCommand(UUID.randomUUID(), 999999L, 1000000L, new BigDecimal("1000.00"));
        producer.publish(command);
        awaitConsumerStopped();
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(audits.count()).isZero();
        verify(dltPublisher, never()).publishCommand(any(), anyString(), any());
        doCallRealMethod().when(auditTarget).saveMessageInCurrentTransaction(any());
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
        }).when(consumer).consume(anyRecord(), any());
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
        verify(consumer, times(2)).consume(anyRecord(), any());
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
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "dlt-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        try (var consumer = new KafkaConsumer<byte[], byte[]>(props)) {
            var partition = new TopicPartition(dltTopicName, 0);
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
                KAFKA.getBootstrapServers()
        );
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

        try (KafkaProducer<String, String> rawProducer = new KafkaProducer<>(properties)) {
            rawProducer.send(new ProducerRecord<>(topicName, key, payload))
                    .get(5, TimeUnit.SECONDS);
        }
    }

    private long committedOffset() throws Exception {
        Map<String, Object> properties = Map.of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers()
        );

        try (AdminClient adminClient = AdminClient.create(properties)) {
            Map<TopicPartition, OffsetAndMetadata> offsets = adminClient
                    .listConsumerGroupOffsets(groupId)
                    .partitionsToOffsetAndMetadata()
                    .get(5, TimeUnit.SECONDS);
            OffsetAndMetadata offset = offsets.get(new TopicPartition(topicName, 0));
            return offset == null ? -1L : offset.offset();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ConsumerTestConfiguration {

        @Bean TransactionFailureProbe transactionFailureProbe(JdbcTemplate jdbc) {
            return new TransactionFailureProbe(jdbc);
        }

        @Bean NewTopic transferDltTopic(@Value("${app.kafka.topics.transfer-command-dlt}") String name) {
            return TopicBuilder.name(name).partitions(1).replicas(1).build();
        }

        @Bean
        NewTopic transferCommandTopic(@Value("${app.kafka.topics.transfer-command}") String name) {
            return TopicBuilder.name(name)
                    .partitions(1)
                    .replicas(1)
                    .build();
        }
    }

    /** Gives each test context its own topic, DLT topic and consumer group on the shared broker. */
    static class IsolatedKafkaNames implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            String suffix = UUID.randomUUID().toString().substring(0, 8);
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("isolatedKafkaNames", Map.of(
                    "app.kafka.topics.transfer-command", "transfer-command-" + suffix,
                    "app.kafka.topics.transfer-command-dlt", "transfer-command-dlt-" + suffix,
                    "spring.kafka.consumer.group-id", "settlement-" + suffix)));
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
