package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.support.KafkaTestcontainersConfiguration;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.FdsStatus;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.producer.TransferCommandProducer;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import com.example.realtime.transfer.service.TransferPostCommitService;
import com.example.realtime.transfer.service.SettlementService;
import com.example.realtime.transfer.service.CompletedTransferLookup;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import java.util.concurrent.atomic.AtomicBoolean;
import org.testcontainers.kafka.ConfluentKafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ActiveProfiles("test")
@Import({
        PostgreSqlTestcontainersConfiguration.class,
        KafkaTestcontainersConfiguration.class,
        TransferCommandConsumerIntegrationTest.ConsumerTestConfiguration.class
})
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "app.kafka.consumer.transfer-command.enabled=true",
                // These tests start the stopped listener by hand; automatic restarts have their own test.
                "app.kafka.consumer.transfer-command.restart-delays="
        }
)
class TransferCommandConsumerIntegrationTest {
    // Typed matcher; any(ConsumerRecord.class) is a raw type.
    private static ConsumerRecord<byte[], byte[]> anyRecord() { return any(); }


    private static final String TOPIC_NAME = "transfer-command";
    private static final String GROUP_ID = "settlement";

    @Autowired
    private TransferCommandProducer producer;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountTransferRepository accountTransferRepository;

    @Autowired
    private ConfluentKafkaContainer kafkaContainer;

    @MockitoBean
    private TransferPostCommitService postCommitService;

    @MockitoSpyBean
    private TransferCommandConsumer consumer;

    @Autowired
    private TransferRecordProcessor processor;

    @Autowired
    private CompletedTransferLookup completedLookup;

    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        accountTransferRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    void settlesTransferAndCommitsOffsetWhenPostCommitProcessingFails() throws Exception {
        Account source = saveAccount("source", "10000.00");
        Account target = saveAccount("target", "5000.00");
        TransferCommand command = new TransferCommand(
                UUID.randomUUID(),
                source.getId(),
                target.getId(),
                new BigDecimal("3000.00")
        );
        doThrow(new IllegalStateException("simulated post-commit failure"))
                .when(postCommitService)
                .process(any(TransferCompletedEvent.class));

        producer.publish(command);

        await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> {
                    Optional<AccountTransfer> foundTransfer = accountTransferRepository
                            .findByRequestId(command.requestId());
                    assertThat(foundTransfer).isPresent();
                    AccountTransfer transfer = foundTransfer.orElseThrow();
                    Account updatedSource = accountRepository
                            .findById(source.getId())
                            .orElseThrow();
                    Account updatedTarget = accountRepository
                            .findById(target.getId())
                            .orElseThrow();

                    assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
                    assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PENDING);
                    assertThat(transfer.getCompletedAt()).isNotNull();
                    assertThat(updatedSource.getBalance()).isEqualByComparingTo("7000.00");
                    assertThat(updatedTarget.getBalance()).isEqualByComparingTo("8000.00");
                });

        await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(committedOffset()).isEqualTo(1L));
        verify(postCommitService, times(1))
                .process(any(TransferCompletedEvent.class));

        assertThat(completedLookup.find(command)).isEqualTo(CompletedTransferLookup.Result.MATCH);
        assertThat(completedLookup.find(new TransferCommand(command.requestId(), source.getId(), target.getId(),
                new BigDecimal("1.00")))).isEqualTo(CompletedTransferLookup.Result.CONFLICT);
        assertThat(completedLookup.find(new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(),
                command.amount()))).isEqualTo(CompletedTransferLookup.Result.ABSENT);

        // A second record commits in PostgreSQL, but its first ACK is interrupted.
        TransferCommand replay = new TransferCommand(UUID.randomUUID(), source.getId(),
                target.getId(), new BigDecimal("1000.00"));
        AtomicBoolean interruptOnce = new AtomicBoolean(true);
        doAnswer(invocation -> {
            ConsumerRecord<byte[], byte[]> received = invocation.getArgument(0);
            if (received.offset() == 1 && interruptOnce.getAndSet(false)) {
                new TransferCommandConsumer(processor).consume(received, () -> {
                    throw new IllegalStateException("simulated interruption before offset commit");
                });
            } else {
                invocation.callRealMethod();
            }
            return null;
        }).when(consumer).consume(anyRecord(), any());

        producer.publish(replay);
        var container = listenerRegistry.getListenerContainer(TransferCommandConsumer.LISTENER_ID);
        assertThat(container).isNotNull();
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(container.isRunning()).isFalse();
            assertThat(accountTransferRepository.findByRequestId(replay.requestId())).isPresent();
        });
        assertThat(committedOffset()).isEqualTo(1L);
        assertThat(accountRepository.findById(source.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo("6000.00");

        container.start();
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(committedOffset()).isEqualTo(2L));
        verify(consumer, times(2)).consume(org.mockito.ArgumentMatchers.argThat(record -> record.offset() == 1), any());
        assertThat(accountTransferRepository.count()).isEqualTo(2L);
        assertThat(accountRepository.findById(source.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo("6000.00");
        assertThat(accountRepository.findById(target.getId()).orElseThrow().getBalance())
                .isEqualByComparingTo("9000.00");
        verify(postCommitService, times(2)).process(any(TransferCompletedEvent.class));
    }

    private Account saveAccount(String prefix, String balance) {
        return accountRepository.saveAndFlush(Account.create(
                prefix + "-" + UUID.randomUUID(),
                new BigDecimal(balance)
        ));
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
