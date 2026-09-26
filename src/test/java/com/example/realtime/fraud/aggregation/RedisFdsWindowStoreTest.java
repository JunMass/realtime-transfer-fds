package com.example.realtime.fraud.aggregation;

import com.example.realtime.transfer.event.TransferCompletedEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class RedisFdsWindowStoreTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final RedisFdsWindowStore store = new RedisFdsWindowStore(redis, FdsWindowCalculatorTest.policy());

    @Test void oneScriptUsesSameAccountKeysAndStringMoneyAndIds() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(
                List.of("900000", "0", "9007199254740993", "900000", "10.00", "201"));
        var snapshot = store.recordAndSnapshot(event(new BigDecimal("10.0")));
        assertThat(snapshot.transferId()).isEqualTo(9007199254740993L);
        assertThat(snapshot.amountSum()).isEqualByComparingTo("10");
        var args = ArgumentCaptor.forClass(Object[].class);
        verify(redis).execute(any(RedisScript.class), eq(List.of("fds:{100}:transfers", "fds:{100}:amounts",
                "fds:{100}:recipients", "fds:{100}:meta")), args.capture());
        assertThat(args.getValue()).startsWith("9007199254740993", "900000", "10.00", "201");
        verifyNoMoreInteractions(redis);
    }

    @Test void redisFailurePropagatesWithoutEmptyFallback() {
        var failure = new org.springframework.dao.DataAccessResourceFailureException("unavailable");
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenThrow(failure);
        assertThatThrownBy(() -> store.recordAndSnapshot(event(BigDecimal.TEN))).isSameAs(failure);
    }

    @Test void nullAndMalformedRepliesAreRejected() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenReturn(null, List.of("900000", "0", "incomplete"));
        assertThatThrownBy(() -> store.recordAndSnapshot(event(BigDecimal.TEN))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> store.recordAndSnapshot(event(BigDecimal.TEN))).isInstanceOf(IllegalStateException.class);
    }

    @Test void invalidAmountNeverCallsRedis() {
        assertThatThrownBy(() -> store.recordAndSnapshot(event(new BigDecimal("0.001"))))
                .isInstanceOf(ArithmeticException.class);
        verifyNoInteractions(redis);
    }

    private TransferCompletedEvent event(BigDecimal amount) {
        return new TransferCompletedEvent(UUID.randomUUID(), 1, 9007199254740993L, UUID.randomUUID(),
                100, 201, amount, Instant.ofEpochMilli(900000));
    }
}
