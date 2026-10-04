package com.example.realtime.operations;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.info.Info;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PendingBacklogInfoContributorTest {
    final PendingBacklogObservation observation = mock(PendingBacklogObservation.class);
    final AtomicLong ticks = new AtomicLong();
    final Instant now = Instant.parse("2026-10-02T03:00:00Z");
    final PendingBacklogObservation.Measurement success =
            new PendingBacklogObservation.Measurement("AVAILABLE", 1L, false, 20L, now);
    final PendingBacklogInfoContributor contributor = new PendingBacklogInfoContributor(observation,
            Map.of("fdsAggregationEnabled", false), Clock.fixed(now, ZoneOffset.UTC), ticks::get);

    @Test void lazilyObservesDisabledProcessingAndCachesUntilExactExpiry() {
        verifyNoInteractions(observation);
        when(observation.fds()).thenReturn(success);
        when(observation.notification()).thenReturn(success);
        var first = details(contributor);
        assertThat(first.get("processingConfiguration")).isEqualTo(Map.of("fdsAggregationEnabled", false));
        assertThat(first.get("countCap")).isEqualTo(1000);
        assertThat(first.get("cacheTtlSeconds")).isEqualTo(10L);
        var snapshot = (PendingBacklogInfoContributor.Snapshot) first.get("snapshot");
        assertThat(snapshot.attemptedAt()).isEqualTo(now);
        assertThat(snapshot.fds()).isSameAs(success);
        ticks.set(PendingBacklogInfoContributor.CACHE_TTL.toNanos() - 1);
        assertThat(details(contributor).get("snapshot")).isSameAs(snapshot);
        verify(observation).fds();
        verify(observation).notification();
        ticks.incrementAndGet();
        assertThat(details(contributor).get("snapshot")).isNotSameAs(snapshot);
        verify(observation, times(2)).fds();
        verify(observation, times(2)).notification();
    }

    @Test void cachesFailureWithoutReusingLastSuccessAndCanRecoverAfterTtl() {
        when(observation.fds()).thenReturn(success, PendingBacklogObservation.Measurement.unknown(), success);
        when(observation.notification()).thenReturn(success);
        details(contributor);
        ticks.addAndGet(PendingBacklogInfoContributor.CACHE_TTL.toNanos());
        var failed = (PendingBacklogInfoContributor.Snapshot) details(contributor).get("snapshot");
        assertThat(failed.fds().status()).isEqualTo("UNKNOWN");
        assertThat(failed.fds().count()).isNull();
        assertThat(failed.fds().observedAt()).isNull();
        assertThat(failed.notification()).isSameAs(success);
        assertThat(details(contributor).get("snapshot")).isSameAs(failed);
        verify(observation, times(2)).fds();
        ticks.addAndGet(PendingBacklogInfoContributor.CACHE_TTL.toNanos());
        var recovered = (PendingBacklogInfoContributor.Snapshot) details(contributor).get("snapshot");
        assertThat(recovered.fds()).isSameAs(success);
    }

    @Test void ttlStartsAfterQueriesAndConcurrentReadersShareRefresh() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(observation.fds()).thenAnswer(call -> {
            entered.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("reader not released");
            ticks.set(TimeUnit.SECONDS.toNanos(12));
            return success;
        });
        when(observation.notification()).thenReturn(success);
        var first = CompletableFuture.supplyAsync(() -> details(contributor));
        try {
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            var second = CompletableFuture.supplyAsync(() -> details(contributor));
            release.countDown();
            assertThat(second.get(5, TimeUnit.SECONDS).get("snapshot"))
                    .isSameAs(first.get(5, TimeUnit.SECONDS).get("snapshot"));
            verify(observation).fds();
            verify(observation).notification();
        } finally {
            release.countDown();
        }
    }

    @Test void recordSnapshotSerializesUnknownAsNullNotZero() throws Exception {
        when(observation.fds()).thenReturn(PendingBacklogObservation.Measurement.unknown());
        when(observation.notification()).thenReturn(success);
        var mapper = new ObjectMapper().registerModule(new JavaTimeModule())
                .setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL);
        var json = mapper.readTree(mapper.writeValueAsString(details(contributor)));
        assertThat(json.at("/snapshot/fds/status").asText()).isEqualTo("UNKNOWN");
        assertThat(json.at("/snapshot/fds/count").isNull()).isTrue();
        assertThat(json.at("/snapshot/notification/count").asLong()).isEqualTo(1);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> details(PendingBacklogInfoContributor contributor) {
        var builder = new Info.Builder();
        contributor.contribute(builder);
        return (Map<String, Object>) builder.build().getDetails().get("backlog");
    }
}
