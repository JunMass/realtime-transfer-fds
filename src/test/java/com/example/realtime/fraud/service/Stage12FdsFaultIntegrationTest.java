package com.example.realtime.fraud.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.domain.FdsStatus;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import com.example.realtime.transfer.service.SettlementService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

@Tag("stage12-load")
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.application.name=stage12-fds-fault", "spring.autoconfigure.exclude=", "spring.config.import=",
        "app.fds.aggregation.enabled=true", "app.fds.recovery.enabled=true", "app.fds.recovery.scan-interval=1h", "app.fds.manual.enabled=false",
        "app.notification.enabled=false", "app.notification.dispatch.enabled=false", "app.notification.manual.enabled=false",
        "app.kafka.consumer.transfer-command.enabled=false", "app.fds.rules.amount-threshold=5.00"})
class Stage12FdsFaultIntegrationTest {
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4.2-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }
    @Autowired AccountRepository accounts;
    @Autowired AccountTransferRepository transfers;
    @Autowired FraudAlertRepository alerts;
    @Autowired SettlementService settlement;
    @Autowired FdsProcessingService processing;
    @Autowired StringRedisTemplate redis;

    @Test void realRedisTimeoutDoesNotRollbackTransferAndCanRecoverWithPreservedHistory() throws Exception {
        var source = accounts.saveAndFlush(Account.create("s12-source", new BigDecimal("100000")));
        var target = accounts.saveAndFlush(Account.create("s12-target", BigDecimal.ZERO));
        for (int i = 0; i < 20; i++) {
            settlement.handle(new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), BigDecimal.ONE));
            if (i == 0) redis.opsForHash().put("fds:{" + source.getId() + "}:meta", "started",
                    Long.toString(Instant.now().minusSeconds(1200).toEpochMilli()));
        }
        assertThat(transfers.count()).isEqualTo(20);
        var id = UUID.randomUUID();
        var restored = new AtomicBoolean();
        Runnable restore = () -> {
            if (restored.compareAndSet(false, true)) REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();
        };
        try (var watchdog = Executors.newSingleThreadScheduledExecutor()) {
            REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
            watchdog.schedule(restore, 10, TimeUnit.SECONDS);
            try { settlement.handle(new TransferCommand(id, source.getId(), target.getId(), BigDecimal.ONE)); }
            finally { restore.run(); watchdog.shutdownNow(); }
        }
        var transfer = transfers.findByRequestId(id).orElseThrow();
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_REDIS_UNAVAILABLE");
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("99979");
        await().pollInterval(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(60)).untilAsserted(() -> {
            processing.recover(transfer.getId());
            assertThat(transfers.findById(transfer.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        });
        long count = alerts.countByTransfer_Id(transfer.getId());
        assertThat(count).isPositive();
        processing.recover(transfer.getId());
        assertThat(alerts.countByTransfer_Id(transfer.getId())).isEqualTo(count);
        assertThat(accounts.findById(target.getId()).orElseThrow().getBalance()).isEqualByComparingTo("21");
    }
}
