package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.audit.repository.AuditLogRepository;
import com.example.realtime.support.KafkaTestcontainersConfiguration;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import com.example.realtime.transfer.messaging.producer.TransferDltPublisher;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import com.example.realtime.transfer.service.SettlementService;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * The listener stops on an unknown failure without acknowledging the record, then restarts by
 * itself after each configured delay. The delays are 1 s here so the test does not wait long.
 */
@Testcontainers
@ActiveProfiles("test")
@Import({
        PostgreSqlTestcontainersConfiguration.class,
        TransferCommandConsumerRestartIntegrationTest.TopicConfiguration.class
})
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "app.kafka.consumer.transfer-command.enabled=true",
                "app.kafka.consumer.transfer-command.restart-delays=1s,1s"
        }
)
@ContextConfiguration(initializers = TransferCommandConsumerRestartIntegrationTest.IsolatedKafkaNames.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TransferCommandConsumerRestartIntegrationTest {

    @Container
    @ServiceConnection
    static final ConfluentKafkaContainer KAFKA = new ConfluentKafkaContainer(KafkaTestcontainersConfiguration.IMAGE);

    @Value("${app.kafka.topics.transfer-command}") private String topicName;
    @Value("${spring.kafka.consumer.group-id}") private String groupId;

    @Autowired private TransferCommandProducer producer;
    @Autowired private AccountRepository accounts;
    @Autowired private AccountTransferRepository transfers;
    @Autowired private AuditLogRepository audits;
    @Autowired private KafkaListenerEndpointRegistry listenerRegistry;
    @MockitoSpyBean private SettlementService settlement;
    @MockitoSpyBean private TransferDltPublisher dltPublisher;
    @MockitoSpyBean private TransferConsumerRestarts restarts;

    @Test
    void unknownFailureThatClearsIsSettledAfterTheAutomaticRestart() throws Exception {
        var source = saveAccount("10000.00");
        var target = saveAccount("0.00");
        var command = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        doThrow(new IllegalStateException("unexpected state")).doCallRealMethod().when(settlement).handle(any());

        producer.publish(command);

        // The count resets right after the acknowledgement, so wait for both.
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(committedOffset()).isEqualTo(1L);
            assertThat(restarts.observe()).isEqualTo(new TransferConsumerRestarts.Observation(
                    TransferConsumerRestarts.Status.IDLE, 0, 2, null));
        });
        verify(restarts).stopping(any(), any(org.apache.kafka.clients.consumer.ConsumerRecord.class));
        // More than one call only if the stop was still finishing; each extra call just looks again.
        verify(restarts, atLeastOnce()).restart();
        verify(settlement, times(2)).handle(command);
        assertThat(transfers.findByRequestId(command.requestId())).isPresent();
        assertThat(transfers.count()).isOne();
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("9000.00");
        assertThat(audits.count()).isZero();
        verify(dltPublisher, never()).publishCommand(any(), anyString(), any());
        assertThat(listenerContainer().isRunning()).isTrue();
    }

    @Test
    void failureThatStaysUsesEveryRestartThenWaitsForAnOperator() throws Exception {
        var source = saveAccount("10000.00");
        var target = saveAccount("0.00");
        var command = new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), new BigDecimal("1000.00"));
        doThrow(new IllegalStateException("unexpected state")).when(settlement).handle(any());

        producer.publish(command);

        await().atMost(Duration.ofSeconds(40)).untilAsserted(() -> {
            assertThat(restarts.observe().status()).isEqualTo(TransferConsumerRestarts.Status.EXHAUSTED);
            assertThat(listenerContainer().isRunning()).isFalse();
        });
        // The first delivery and one per restart; the offset never moves past the record.
        verify(settlement, times(3)).handle(command);
        verify(restarts, times(3)).stopping(any(), any(org.apache.kafka.clients.consumer.ConsumerRecord.class));
        assertThat(restarts.observe().used()).isEqualTo(2);
        assertThat(committedOffset()).isLessThan(1L);
        assertThat(transfers.count()).isZero();
        assertThat(audits.count()).isZero();
        verify(dltPublisher, never()).publishCommand(any(), anyString(), any());

        // No further restart comes by itself.
        Thread.sleep(2500);
        verify(settlement, times(3)).handle(command);

        doCallRealMethod().when(settlement).handle(any());
        listenerContainer().start();

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(committedOffset()).isEqualTo(1L);
            assertThat(restarts.observe().status()).isEqualTo(TransferConsumerRestarts.Status.IDLE);
        });
        assertThat(transfers.count()).isOne();
    }

    private Account saveAccount(String balance) {
        return accounts.saveAndFlush(Account.create(UUID.randomUUID().toString(), new BigDecimal(balance)));
    }

    private MessageListenerContainer listenerContainer() {
        var container = listenerRegistry.getListenerContainer(TransferCommandConsumer.LISTENER_ID);
        if (container == null) {
            throw new IllegalStateException("transfer command listener container is missing");
        }
        return container;
    }

    private long committedOffset() throws Exception {
        try (AdminClient admin = AdminClient.create(Map.of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()))) {
            Map<TopicPartition, OffsetAndMetadata> offsets = admin.listConsumerGroupOffsets(groupId)
                    .partitionsToOffsetAndMetadata().get(5, TimeUnit.SECONDS);
            OffsetAndMetadata offset = offsets.get(new TopicPartition(topicName, 0));
            return offset == null ? -1L : offset.offset();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TopicConfiguration {

        @Bean
        NewTopic transferCommandTopic(@Value("${app.kafka.topics.transfer-command}") String name) {
            return TopicBuilder.name(name).partitions(1).replicas(1).build();
        }

        @Bean
        NewTopic transferDltTopic(@Value("${app.kafka.topics.transfer-command-dlt}") String name) {
            return TopicBuilder.name(name).partitions(1).replicas(1).build();
        }
    }

    /** Gives each test context its own topics and consumer group on the shared broker. */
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
}
