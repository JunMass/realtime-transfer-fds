package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.fraud.aggregation.FdsWindowSnapshot.HistoryStatus;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FdsHistoryVerifierTest {
    static final Instant TIME = Instant.parse("2026-09-26T00:10:00.123Z");
    // Redis keeps (t - 10m, t] on millisecond scores, so PostgreSQL is asked for [t - 10m + 1ms, t + 1ms).
    static final OffsetDateTime FROM = OffsetDateTime.parse("2026-09-26T00:00:00.124Z");
    static final OffsetDateTime TO = OffsetDateTime.parse("2026-09-26T00:10:00.124Z");
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final FdsHistoryVerifier verifier = new FdsHistoryVerifier(jdbc, 3);

    /** Stubs only the exact source account, bounds and limit (max entries + 1); anything else returns no rows. */
    void completedInDatabase(Long... ids) {
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(2L), eq(FROM), eq(TO), eq(4))).thenReturn(List.of(ids));
    }

    @Test void fullyObservedShortHistoryIsDatabaseVerifiedWithSameAggregates() {
        completedInDatabase(1L, 7L);
        var warming = warming(Set.of(1L, 7L));
        var verified = verifier.verify(warming);
        assertThat(verified.historyStatus()).isEqualTo(HistoryStatus.DATABASE_VERIFIED);
        assertThat(verified).usingRecursiveComparison().ignoringFields("historyStatus").isEqualTo(warming);
    }

    @Test void completedTransferMissingFromRedisKeepsWarmup() {
        completedInDatabase(1L, 7L); // 7 is completed but was never observed (FDS not run yet, or Redis lost it).
        var warming = warming(Set.of(1L));
        assertThat(verifier.verify(warming)).isSameAs(warming);
    }

    @Test void currentTransferMissingFromDatabaseIsNotTreatedAsComplete() {
        completedInDatabase();
        var warming = warming(Set.of(1L));
        assertThat(verifier.verify(warming)).isSameAs(warming);
    }

    @Test void moreRowsThanRedisCanHoldKeepsWarmup() {
        completedInDatabase(1L, 7L, 8L, 9L);
        var warming = warming(Set.of(1L, 7L, 8L, 9L));
        assertThat(verifier.verify(warming)).isSameAs(warming);
    }

    @Test void longRedisHistoryIsReturnedWithoutQuerying() {
        var available = new FdsWindowSnapshot(1, 2, TIME, TIME, TIME.minus(Duration.ofMinutes(10)), HistoryStatus.AVAILABLE,
                1, BigDecimal.TEN, 1, Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10), Set.of(1L));
        assertThat(verifier.verify(available)).isSameAs(available);
        verifyNoInteractions(jdbc);
    }

    @Test void runsInShortIndependentReadOnlyTransaction() throws Exception {
        var transaction = FdsHistoryVerifier.class.getMethod("verify", FdsWindowSnapshot.class)
                .getAnnotation(Transactional.class);
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new FdsHistoryVerifier(jdbc, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FdsHistoryVerifier(null, 1)).isInstanceOf(NullPointerException.class);
    }

    private FdsWindowSnapshot warming(Set<Long> observed) {
        return new FdsWindowSnapshot(1, 2, TIME, TIME, TIME, HistoryStatus.WARMING_UP, observed.size(),
                BigDecimal.TEN, 1, Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10), observed);
    }
}
