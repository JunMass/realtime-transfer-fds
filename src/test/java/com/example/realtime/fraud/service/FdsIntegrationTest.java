package com.example.realtime.fraud.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.domain.*;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import com.example.realtime.transfer.service.SettlementService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Testcontainers
@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "app.fds.aggregation.enabled=true", "spring.autoconfigure.exclude=",
        "app.fds.rules.frequency-threshold=2", "app.fds.rules.amount-threshold=5.00",
        "app.fds.rules.recipient-threshold=2"})
class FdsIntegrationTest {
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4.2-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void redisProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.data.redis.host", REDIS::getHost);
        properties.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }
    @Autowired AccountRepository accounts;
    @Autowired AccountTransferRepository transfers;
    @MockitoSpyBean FraudAlertRepository alerts;
    @Autowired FraudAlertService alertService;
    @MockitoSpyBean FdsStateService states;
    @Autowired FdsProcessingService processing;
    @Autowired FdsHistoryVerifier history;
    @Autowired SettlementService settlement;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    Account source;
    Account target;

    @BeforeEach void prepare() {
        reset(alerts);
        alerts.deleteAll();
        transfers.deleteAll();
        accounts.deleteAll();
        try (var connection = redis.getConnectionFactory().getConnection()) { connection.serverCommands().flushDb(); }
        source = accounts.saveAndFlush(Account.create(UUID.randomUUID().toString(), new BigDecimal("100")));
        target = accounts.saveAndFlush(Account.create(UUID.randomUUID().toString(), BigDecimal.ZERO));
    }

    @Test void historicalAmountMismatch() {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        settlement.handle(new TransferCommand(first, source.getId(), target.getId(), new BigDecimal("3.00")));
        var row = transfers.findByRequestId(first).orElseThrow();
        assertThat(row.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        String key = "fds:{" + source.getId() + "}:amounts";
        assertThat(redis.opsForHash().get(key, row.getId().toString())).isEqualTo("3.00");
        redis.opsForHash().put(key, row.getId().toString(), "1.00");
        settlement.handle(new TransferCommand(second, source.getId(), target.getId(), new BigDecimal("3.00")));
        var result = transfers.findByRequestId(second).orElseThrow();
        var sum = jdbc.queryForObject("SELECT sum(amount) FROM account_transfer WHERE source_account_id=? AND status='COMPLETED'", BigDecimal.class, source.getId());
        assertThat(sum).isEqualByComparingTo("6.00");
        assertThat(alerts.findByTransfer_IdAndRuleCode(result.getId(), "HIGH_AMOUNT_SUM").orElseThrow().getEvidence())
                .containsEntry("observedValue", "6.00").containsEntry("historyStatus", "DATABASE_REBUILT");
    }

    @Test void sameAmountUntouched() {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        settlement.handle(new TransferCommand(first, source.getId(), target.getId(), new BigDecimal("3.00")));
        settlement.handle(new TransferCommand(second, source.getId(), target.getId(), new BigDecimal("3.00")));
        var result = transfers.findByRequestId(second).orElseThrow();
        assertThat(alerts.findByTransfer_IdAndRuleCode(result.getId(), "HIGH_AMOUNT_SUM").orElseThrow().getEvidence())
                .containsEntry("observedValue", "6.00").containsEntry("historyStatus", "DATABASE_VERIFIED");
    }


    @Test void applicationClockAheadDoesNotTurnFreshSettlementIntoFutureEvent() {
        var request = UUID.randomUUID();
        var ahead = databaseTime().plusSeconds(30);
        // Thread-local only. Never change the host, PostgreSQL or Redis clocks.
        try (var clock = mockStatic(Instant.class, CALLS_REAL_METHODS)) {
            clock.when(Instant::now).thenReturn(ahead);
            settlement.handle(new TransferCommand(request, source.getId(), target.getId(), BigDecimal.TEN));
        }
        var transfer = transfers.findByRequestId(request).orElseThrow();
        assertThat(transfer.getFdsFailureReason()).isNull();
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(transfer.getCompletedAt()).isBeforeOrEqualTo(databaseTime());
        assertThat(transfer.getFdsAttemptCount()).isOne();
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("90");
    }

    @Test void genuinelyFutureDatabaseRowStillFailsBeforeRedis() {
        var transfer = completed();
        moveCompletedAt(transfer, databaseTime().plusSeconds(60));
        processing.process(event(transfer));
        var row = transfers.findById(transfer.getId()).orElseThrow();
        assertThat(row.getFdsFailureReason()).isEqualTo("FDS_EVENT_IN_FUTURE");
        assertThat(row.getFdsAttemptCount()).isZero();
        assertThat(redis.hasKey("fds:{" + source.getId() + "}:transfers")).isFalse();
    }

    private Instant databaseTime() {
        return jdbc.queryForObject("SELECT clock_timestamp()", (rs, n) -> rs.getTimestamp(1).toInstant());
    }

    @Test void settlementAfterCommitDatabaseVerifiesFirstTransferOfAccount() {
        var request = UUID.randomUUID();
        settlement.handle(new TransferCommand(request, source.getId(), target.getId(), BigDecimal.TEN));
        var transfer = transfers.findByRequestId(request).orElseThrow();
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        // The Redis history is new, but PostgreSQL has no other completed transfer of the account in the window.
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(transfer.getFdsFailureReason()).isNull();
        assertThat(transfer.getFdsAttemptCount()).isEqualTo(1);
        var alert = alerts.findByTransfer_IdAndRuleCode(transfer.getId(), "HIGH_AMOUNT_SUM").orElseThrow();
        assertThat(alert.getEvidence()).containsEntry("observedValue", "10.00")
                .containsEntry("historyStatus", "DATABASE_VERIFIED");
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("90");
        processing.process(event(transfer));
        assertThat(alerts.count()).isEqualTo(1);
        assertThat(redis.opsForZSet().zCard("fds:{" + source.getId() + "}:transfers")).isEqualTo(1);
    }

    @Test void unobservedCompletedTransferIsIncludedInRebuiltWindow() {
        var unobserved = completed(); // COMPLETED in PostgreSQL, but its FDS never reached Redis.
        var request = UUID.randomUUID();
        settlement.handle(new TransferCommand(request, source.getId(), target.getId(), BigDecimal.TEN));
        var transfer = transfers.findByRequestId(request).orElseThrow();
        assertThat(transfer.getCompletedAt()).isAfter(unobserved.getCompletedAt());
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        var alert = alerts.findByTransfer_IdAndRuleCode(transfer.getId(), "HIGH_AMOUNT_SUM").orElseThrow();
        assertThat(alert.getEvidence()).containsEntry("observedValue", "20.00").containsEntry("historyStatus", "DATABASE_REBUILT");
        assertThat(alerts.countByTransfer_Id(transfer.getId())).isEqualTo(2);
        assertThat(transfers.findById(unobserved.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.PENDING);
    }

    @Test void databaseCheckUsesTheSameHalfOpenWindowAsRedis() {
        var current = completed();
        var other = completed();
        jdbc.update("""
                UPDATE account_transfer SET completed_at = date_trunc('milliseconds', clock_timestamp())
                    - interval '1 minute' + interval '999 microseconds' WHERE id=?
                """, current.getId());
        // Redis scores are the completed time floored to milliseconds.
        Instant time = Instant.ofEpochMilli(transfers.findById(current.getId()).orElseThrow().getCompletedAt().toEpochMilli());
        var currentOnly = warming(current.getId(), time, java.util.Set.of(current.getId()));
        moveCompletedAt(other, time.minus(Duration.ofMinutes(10)).plusNanos(999_000)); // floors to t - 10m: outside (t - 10m, t]
        assertThat(history.verify(currentOnly).historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.DATABASE_VERIFIED);
        moveCompletedAt(other, time.minus(Duration.ofMinutes(10)).plusMillis(1)); // inside, but Redis never observed it
        var rebuilt = history.verify(currentOnly);
        assertThat(rebuilt.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.DATABASE_REBUILT);
        assertThat(rebuilt.frequencyCount()).isOne();
        assertThat(rebuilt.amountSum()).isEqualByComparingTo("20.00");
        var both = warming(current.getId(), time, java.util.Set.of(current.getId(), other.getId()));
        assertThat(history.verify(both).historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.DATABASE_VERIFIED);
    }

    @Test void availableEvaluationCommitsAlertsAndFinalStateTogether() {
        var transfer = completed();
        var attempt = states.begin(event(transfer)).orElseThrow();
        states.finish(attempt, snapshot(transfer, 2));
        assertThat(transfers.findById(transfer.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(alerts.count()).isEqualTo(3);
        states.fail(attempt);
        assertThat(transfers.findById(transfer.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
    }

    @Test void secondAlertFailureRollsBackFirstAlertAndCompletion() {
        var transfer = completed();
        var attempt = states.begin(event(transfer)).orElseThrow();
        doThrow(new IllegalStateException("injected second insert failure")).when(alerts)
                .insertIfAbsent(anyLong(), anyLong(), eq("HIGH_AMOUNT_SUM"), anyInt(), anyString());
        assertThatThrownBy(() -> states.finish(attempt, snapshot(transfer, 2))).isInstanceOf(RuntimeException.class);
        assertThat(alerts.count()).isZero();
        assertThat(transfers.findById(transfer.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
        states.fail(attempt);
        assertThat(transfers.findById(transfer.getId()).orElseThrow().getFdsStatus()).isEqualTo(FdsStatus.FAILED);
    }

    @Test void concurrentClaimsHaveOneWinner() throws Exception {
        var transfer = completed();
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> claim = () -> { start.await(); return states.begin(event(transfer)).isPresent(); };
            var first = pool.submit(claim);
            var second = pool.submit(claim);
            start.countDown();
            assertThat(java.util.List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(transfers.findById(transfer.getId()).orElseThrow().getFdsAttemptCount()).isEqualTo(1);
    }

    @Test void concurrentDuplicateAlertInsertPreservesFirstEvidenceAndReviewState() throws Exception {
        var transfer = completed();
        var snapshot = snapshot(transfer, 2);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Long> save = () -> { start.await(); return alertService.saveMatches(snapshot).getFirst().getId(); };
            var first = pool.submit(save);
            var second = pool.submit(save);
            start.countDown();
            assertThat(first.get(15, TimeUnit.SECONDS)).isEqualTo(second.get(15, TimeUnit.SECONDS));
        }
        assertThat(alerts.count()).isEqualTo(3);
        var first = alerts.findByTransfer_IdAndRuleCode(transfer.getId(), "HIGH_FREQUENCY").orElseThrow();
        jdbc.update("update fraud_alert set status='REVIEWED', notification_status='SENT' where id=?", first.getId());
        alertService.saveMatches(snapshot(transfer, 9));
        var after = alerts.findById(first.getId()).orElseThrow();
        assertThat(after.getEvidence()).containsEntry("observedValue", "2");
        assertThat(after.getStatus().name()).isEqualTo("REVIEWED");
        assertThat(after.getNotificationStatus().name()).isEqualTo("SENT");
        assertThat(after.getCreatedAt()).isEqualTo(first.getCreatedAt());
    }

    @Test void brokenRedisHistoryDoesNotRollBackSettlement() {
        redis.opsForValue().set("fds:{" + source.getId() + "}:transfers", "invalid type");
        var request = UUID.randomUUID();
        settlement.handle(new TransferCommand(request, source.getId(), target.getId(), BigDecimal.TEN));
        var transfer = transfers.findByRequestId(request).orElseThrow();
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(transfer.getFdsFailureReason()).isEqualTo("FDS_HISTORY_INVALID");
        assertThat(alerts.count()).isZero();
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("90");
        assertThat(accounts.findById(target.getId()).orElseThrow().getBalance()).isEqualByComparingTo("10");
    }

    @Test void failedFailureRecordingLeavesProcessingButSettlementCommitted() {
        FdsStateService targetService = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(states);
        doThrow(new IllegalStateException("injected failure recording outage")).when(targetService).fail(any(), any());
        redis.opsForValue().set("fds:{" + source.getId() + "}:transfers", "invalid type");
        var request = UUID.randomUUID();
        settlement.handle(new TransferCommand(request, source.getId(), target.getId(), BigDecimal.TEN));
        var transfer = transfers.findByRequestId(request).orElseThrow();
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PROCESSING);
        assertThat(transfer.getFdsAttemptCount()).isEqualTo(1);
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("90");
        assertThat(alerts.count()).isZero();
    }

    @Test void matureRedisWindowAlsoDetectsAMissingCompletedTransfer() {
        settlement.handle(new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), BigDecimal.TEN));
        redis.opsForHash().put("fds:{" + source.getId() + "}:meta", "started",
                Long.toString(Instant.now().minusSeconds(1200).toEpochMilli()));
        completed();
        var request = UUID.randomUUID();
        settlement.handle(new TransferCommand(request, source.getId(), target.getId(), BigDecimal.TEN));
        var transfer = transfers.findByRequestId(request).orElseThrow();
        assertThat(alerts.findByTransfer_IdAndRuleCode(transfer.getId(), "HIGH_FREQUENCY").orElseThrow().getEvidence())
                .containsEntry("observedValue", "3").containsEntry("historyStatus", "DATABASE_REBUILT");
        assertThat(redis.opsForZSet().zCard("fds:{" + source.getId() + "}:transfers")).isEqualTo(2);
    }

    @Test void listenerCompletesWhenHistoryFixtureCoversWindow() {
        settlement.handle(new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), BigDecimal.TEN));
        // Simulate an established observation history, not proof that every historical DB event arrived.
        redis.opsForHash().put("fds:{" + source.getId() + "}:meta", "started",
                Long.toString(Instant.now().minusSeconds(1200).toEpochMilli()));
        var request = UUID.randomUUID();
        settlement.handle(new TransferCommand(request, source.getId(), target.getId(), BigDecimal.TEN));
        var transfer = transfers.findByRequestId(request).orElseThrow();
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.COMPLETED);
        assertThat(alerts.findByTransfer_IdAndRuleCode(transfer.getId(), "HIGH_FREQUENCY")).isPresent();
        assertThat(alerts.findByTransfer_IdAndRuleCode(transfer.getId(), "HIGH_AMOUNT_SUM")).isPresent();
        assertThat(accounts.findById(source.getId()).orElseThrow().getBalance()).isEqualByComparingTo("80");
    }

    AccountTransfer completed() {
        var transfer = AccountTransfer.request(UUID.randomUUID(), source, target, BigDecimal.TEN);
        transfer.complete(databaseTime());
        transfer = transfers.saveAndFlush(transfer);
        return transfers.findById(transfer.getId()).orElseThrow();
    }
    TransferCompletedEvent event(AccountTransfer transfer) {
        return new TransferCompletedEvent(UUID.randomUUID(), 1, transfer.getId(), transfer.getRequestId(),
                source.getId(), target.getId(), transfer.getAmount(), transfer.getCompletedAt());
    }
    FdsWindowSnapshot snapshot(AccountTransfer transfer, int count) {
        Instant time = Instant.ofEpochMilli(transfer.getCompletedAt().toEpochMilli());
        return new FdsWindowSnapshot(transfer.getId(), source.getId(), time, time, time.minusSeconds(600),
                FdsWindowSnapshot.HistoryStatus.AVAILABLE, count, BigDecimal.TEN, 2,
                Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10), java.util.Set.of(transfer.getId()));
    }
    FdsWindowSnapshot warming(long transferId, Instant time, java.util.Set<Long> observed) {
        return new FdsWindowSnapshot(transferId, source.getId(), time, time, time, FdsWindowSnapshot.HistoryStatus.WARMING_UP,
                // The second fixture is inside the 10-minute amount window but outside 5-minute frequency.
                1, BigDecimal.TEN.multiply(BigDecimal.valueOf(observed.size())), 1, Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10), observed);
    }
    void moveCompletedAt(AccountTransfer transfer, Instant completedAt) {
        jdbc.update("UPDATE account_transfer SET completed_at=? WHERE id=?",
                java.time.OffsetDateTime.ofInstant(completedAt, java.time.ZoneOffset.UTC), transfer.getId());
    }
}
