package com.example.realtime.fraud.aggregation;

import com.example.realtime.transfer.event.TransferCompletedEvent;
import org.junit.jupiter.api.*;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

@Testcontainers
class RedisFdsWindowIntegrationTest {
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4.2-alpine").withExposedPorts(6379);
    static LettuceConnectionFactory connection;
    static StringRedisTemplate redis;
    static final FdsAggregationProperties POLICY = new FdsAggregationProperties(Duration.ofMinutes(5),
            Duration.ofMinutes(10), Duration.ofMinutes(10), Duration.ofMinutes(5), Duration.ofMinutes(20), Duration.ofHours(1), 1000);
    RedisFdsWindowStore store;
    final String prefix = "fds:{2}:";

    @BeforeAll static void connect() {
        connection = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connection.afterPropertiesSet();
        connection.start();
        redis = new StringRedisTemplate(connection);
    }
    @AfterAll static void disconnect() { if (connection != null) connection.destroy(); }
    @BeforeEach void resetIsolatedContainer() {
        try (var client = connection.getConnection()) { client.serverCommands().flushDb(); }
        store = new RedisFdsWindowStore(redis, POLICY);
    }
    long now() {
        return Long.parseLong(redis.execute(new DefaultRedisScript<>(
                "local t=redis.call('TIME'); return string.format('%.0f',t[1]*1000+math.floor(t[2]/1000))", String.class), List.of()));
    }
    TransferCompletedEvent event(long id, long time, String amount, long target) {
        return new TransferCompletedEvent(UUID.randomUUID(), 1, id, UUID.randomUUID(), 2, target,
                new BigDecimal(amount), Instant.ofEpochMilli(time));
    }

    @Test void duplicatePreservesExactMoneyAndLargeIdentifiers() {
        var event = event(9_007_199_254_740_993L, now() - 10, "99999999999999999.99", 9_007_199_254_740_995L);
        var first = store.recordAndSnapshot(event);
        var repeated = store.recordAndSnapshot(event);
        assertThat(first.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.WARMING_UP);
        assertThat(repeated.frequencyCount()).isEqualTo(1);
        assertThat(repeated.amountSum()).isEqualByComparingTo("99999999999999999.99");
        assertThat(redis.opsForHash().get(prefix + "recipients", Long.toString(event.transferId())))
                .isEqualTo("9007199254740995");
    }

    @Test void conflictingDuplicateDoesNotOverwriteEvidence() {
        long t = now() - 10;
        store.recordAndSnapshot(event(1, t, "1", 3));
        assertThatThrownBy(() -> store.recordAndSnapshot(event(1, t, "2", 3)))
                .hasStackTraceContaining("FDS_TRANSFER_CONFLICT");
        assertThat(store.recordAndSnapshot(event(1, t, "1", 3)).amountSum()).isEqualByComparingTo("1");
    }

    @Test void sameTimestampConcurrentTradesAndDuplicatesAreCountedOnce() throws Exception {
        long t = now() - 10;
        try (var pool = Executors.newFixedThreadPool(6)) {
            var futures = new java.util.ArrayList<Future<?>>();
            for (int i = 0; i < 24; i++) {
                long id = i % 12 + 1;
                futures.add(pool.submit(() -> store.recordAndSnapshot(event(id, t, "0.10", 3 + id % 3))));
            }
            for (var future : futures) future.get(15, TimeUnit.SECONDS);
        }
        var snapshot = store.recordAndSnapshot(event(1, t, "0.10", 4));
        assertThat(snapshot.frequencyCount()).isEqualTo(12);
        assertThat(snapshot.amountSum()).isEqualByComparingTo("1.20");
        assertThat(snapshot.distinctRecipients()).isEqualTo(3);
    }

    @Test void outOfOrderObservationExcludesLaterTrades() {
        long t = now() - 10;
        store.recordAndSnapshot(event(1, t, "10", 3));
        var earlier = store.recordAndSnapshot(event(2, t - 1000, "20", 4));
        assertThat(earlier.frequencyCount()).isEqualTo(1);
        assertThat(earlier.amountSum()).isEqualByComparingTo("20");
        assertThat(store.recordAndSnapshot(event(1, t, "10", 3)).amountSum()).isEqualByComparingTo("30");
    }

    @Test void rejectsTooOldAndFutureWithoutWriting() {
        long t = now();
        assertThatThrownBy(() -> store.recordAndSnapshot(event(1, t - 301000, "1", 3)))
                .hasStackTraceContaining("FDS_EVENT_TOO_OLD");
        assertThatThrownBy(() -> store.recordAndSnapshot(event(2, t + 60000, "1", 3)))
                .hasStackTraceContaining("FDS_FUTURE_EVENT");
        assertThat(redis.hasKey(prefix + "transfers")).isFalse();
    }

    @Test void rejectsPartialHistoryAndWrongTypeAndPolicyChange() {
        var event = event(1, now() - 10, "1", 3);
        store.recordAndSnapshot(event);
        redis.delete(prefix + "amounts");
        assertThatThrownBy(() -> store.recordAndSnapshot(event)).hasStackTraceContaining("FDS_PARTIAL_HISTORY");
        redis.opsForValue().set(prefix + "amounts", "wrong");
        assertThatThrownBy(() -> store.recordAndSnapshot(event)).hasStackTraceContaining("FDS_WRONG_KEY_TYPE");
        redis.delete(prefix + "amounts");
        redis.opsForHash().put(prefix + "amounts", "1", "1.00");
        redis.opsForHash().put(prefix + "meta", "policy", "other-policy");
        assertThatThrownBy(() -> store.recordAndSnapshot(event)).hasStackTraceContaining("FDS_HISTORY_METADATA_MISMATCH");
    }

    @Test void seededBoundaryAndStaleRowsAreExcludedAndPruned() {
        long t = now() - 10;
        store.recordAndSnapshot(event(1, t, "1", 3));
        // Controlled historical fixtures avoid waiting twenty minutes; production must not mutate keys.
        for (long id = 2; id <= 3; id++) {
            redis.opsForZSet().add(prefix + "transfers", Long.toString(id), t - (id == 2 ? 300000 : 1201000));
            redis.opsForHash().put(prefix + "amounts", Long.toString(id), "2.00");
            redis.opsForHash().put(prefix + "recipients", Long.toString(id), "4");
        }
        redis.opsForHash().put(prefix + "meta", "started", Long.toString(t - 600000));
        var snapshot = store.recordAndSnapshot(event(1, t, "1", 3));
        assertThat(snapshot.frequencyCount()).isEqualTo(1);
        assertThat(snapshot.amountSum()).isEqualByComparingTo("3");
        assertThat(snapshot.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.AVAILABLE);
        assertThat(redis.opsForZSet().score(prefix + "transfers", "3")).isNull();
        assertThat(redis.opsForHash().hasKey(prefix + "amounts", "3")).isFalse();
        assertThat(redis.opsForHash().hasKey(prefix + "recipients", "3")).isFalse();
    }

    @Test void fullHistoryRequiresDatabaseVerificationWithoutEvictingTrades() {
        store = new RedisFdsWindowStore(redis, new FdsAggregationProperties(POLICY.frequencyWindow(),
                POLICY.amountWindow(), POLICY.recipientWindow(), POLICY.allowedLateness(), POLICY.retention(), POLICY.idleTtl(), 1));
        long t = now() - 10;
        store.recordAndSnapshot(event(1, t, "1", 3));
        var snapshot = store.recordAndSnapshot(event(2, t, "2", 4));
        assertThat(snapshot.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.INCOMPLETE);
        assertThat(redis.opsForHash().hasKey(prefix + "amounts", "1")).isTrue();
        assertThat(redis.opsForHash().hasKey(prefix + "amounts", "2")).isFalse();
        assertThat(redis.opsForZSet().zCard(prefix + "transfers")).isEqualTo(1);
    }

    @Test void refillingAfterSaturationKeepsGapAndObservedLowerBoundsForLateEvents() {
        store = new RedisFdsWindowStore(redis, new FdsAggregationProperties(POLICY.frequencyWindow(),
                POLICY.amountWindow(), POLICY.recipientWindow(), POLICY.allowedLateness(),
                POLICY.retention(), POLICY.idleTtl(), 2));
        long t = now() - 100;
        store.recordAndSnapshot(event(1, t - 10, "1", 3));
        store.recordAndSnapshot(event(2, t - 9, "2", 4));
        store.recordAndSnapshot(event(3, t, "3", 5));
        store.recordAndSnapshot(event(4, t - 1, "4", 6));
        assertThat(redis.opsForHash().get(prefix + "meta", "skippedThrough")).isEqualTo(Long.toString(t));

        // Age one retained member in the isolated fixture to exercise pruning without a 20-minute wait.
        redis.opsForZSet().add(prefix + "transfers", "1", t - POLICY.retention().toMillis() - 1);
        var refill = store.recordAndSnapshot(event(5, t + 1, "5", 7));
        assertThat(refill.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.INCOMPLETE);
        assertThat(refill.windowTransferIds()).containsExactlyInAnyOrder(2L, 5L);
        assertThat(refill.amountSum()).isEqualByComparingTo("7.00");
        assertThat(redis.opsForZSet().zCard(prefix + "transfers")).isEqualTo(2);

        // The lower bound is exclusive. A later retry for an older transfer still needs DB aggregation.
        redis.opsForHash().put(prefix + "meta", "skippedThrough",
                Long.toString(t + 1 - POLICY.largestWindowMillis()));
        assertThat(store.recordAndSnapshot(event(5, t + 1, "5", 7)).historyStatus())
                .isEqualTo(FdsWindowSnapshot.HistoryStatus.WARMING_UP);
        assertThat(store.recordAndSnapshot(event(2, t - 9, "2", 4)).historyStatus())
                .isEqualTo(FdsWindowSnapshot.HistoryStatus.INCOMPLETE);
    }

    @Test void keysExpireTogetherAndRestartWithWarmup() {
        store = new RedisFdsWindowStore(redis, new FdsAggregationProperties(Duration.ofMillis(500),
                Duration.ofMillis(500), Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofSeconds(3), Duration.ofSeconds(4), 10));
        store.recordAndSnapshot(event(1, now() - 10, "1", 3));
        for (String suffix : List.of("transfers", "amounts", "recipients", "meta")) {
            assertThat(redis.getExpire(prefix + suffix, TimeUnit.MILLISECONDS)).isBetween(1L, 4000L);
        }
        await().atMost(Duration.ofSeconds(7)).until(() -> !redis.hasKey(prefix + "meta"));
        for (String suffix : List.of("transfers", "amounts", "recipients")) assertThat(redis.hasKey(prefix + suffix)).isFalse();
        assertThat(store.recordAndSnapshot(event(2, now() - 10, "1", 3)).historyStatus())
                .isEqualTo(FdsWindowSnapshot.HistoryStatus.WARMING_UP);
    }
}
