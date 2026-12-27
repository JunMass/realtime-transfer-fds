package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.fraud.aggregation.FdsWindowSnapshot.HistoryStatus;
import com.example.realtime.fraud.aggregation.FdsWindowCalculator.Entry;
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
        when(jdbc.query(FdsHistoryVerifier.SQL, FdsHistoryVerifier.ROW, 2L, FROM, TO, 4))
                .thenReturn(List.of(ids).stream().map(id -> new Entry(id, TIME.toEpochMilli(), BigDecimal.TEN, id + 10)).toList());
    }

    @Test void fullyObservedShortHistoryIsDatabaseVerifiedWithSameAggregates() {
        completedInDatabase(1L, 7L);
        var warming = warming(Set.of(1L, 7L));
        var verified = verifier.verify(warming);
        assertThat(verified.historyStatus()).isEqualTo(HistoryStatus.DATABASE_VERIFIED);
        assertThat(verified).usingRecursiveComparison().ignoringFields("historyStatus").isEqualTo(warming);
    }

    @Test void sameIdsCannotHideWrongRecipientOrFrequency() {
        for (boolean older : List.of(true, false)) {
            when(jdbc.query(FdsHistoryVerifier.SQL, FdsHistoryVerifier.ROW, 2L, FROM, TO, 4))
                    .thenReturn(List.of(new Entry(1, TIME.toEpochMilli(), BigDecimal.TEN, 11),
                            new Entry(7, TIME.minusSeconds(older ? 301 : 1).toEpochMilli(), BigDecimal.TEN, older ? 17 : 11)));
            var result = verifier.verify(warming(Set.of(1L, 7L)));
            assertThat(result.historyStatus()).isEqualTo(HistoryStatus.DATABASE_REBUILT);
            assertThat(result.frequencyCount()).isEqualTo(older ? 1 : 2);
            assertThat(result.distinctRecipients()).isEqualTo(older ? 2 : 1);
        }
    }

    @Test void missingTransferIsCountedOnceFromTheDatabase() {
        completedInDatabase(1L, 7L); // 7 is completed but was never observed (FDS not run yet, or Redis lost it).
        var warming = warming(Set.of(1L));
        var result = verifier.verify(warming);
        assertThat(result.historyStatus()).isEqualTo(HistoryStatus.DATABASE_REBUILT);
        assertThat(result.frequencyCount()).isEqualTo(2);
        assertThat(result.amountSum()).isEqualByComparingTo("20.00");
        assertThat(result.distinctRecipients()).isEqualTo(2);
    }

    @Test void currentTransferMissingFromDatabaseIsNotTreatedAsComplete() {
        completedInDatabase();
        var warming = warming(Set.of(1L));
        assertThat(verifier.verify(warming).historyStatus()).isEqualTo(HistoryStatus.INCOMPLETE);
    }

    @Test void excessiveRowCountDoesNotProducePartialRebuild() {
        completedInDatabase(1L, 7L, 8L, 9L);
        var warming = warming(Set.of(1L, 7L, 8L, 9L));
        assertThat(verifier.verify(warming).historyStatus()).isEqualTo(HistoryStatus.INCOMPLETE);
    }

    @Test void longRedisHistoryWithMatchingIdsKeepsItsAggregates() {
        completedInDatabase(1L);
        var available = new FdsWindowSnapshot(1, 2, TIME, TIME, TIME.minus(Duration.ofMinutes(10)), HistoryStatus.AVAILABLE,
                1, BigDecimal.TEN, 1, Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10), Set.of(1L));
        assertThat(verifier.verify(available)).isSameAs(available);
    }

    @Test void delayedFourthTransferDoesNotHideFifthTransferFrequencyAlert() {
        var verifier = new FdsHistoryVerifier(jdbc, 5);
        var available = new FdsWindowSnapshot(5, 2, TIME, TIME, TIME.minusSeconds(601), HistoryStatus.AVAILABLE,
                4, new BigDecimal("40.00"), 1, Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10),
                Set.of(1L, 2L, 3L, 5L));
        when(jdbc.query(FdsHistoryVerifier.SQL, FdsHistoryVerifier.ROW, 2L, FROM, TO, 6))
                .thenReturn(java.util.stream.LongStream.rangeClosed(1, 5)
                        .mapToObj(id -> new Entry(id, TIME.toEpochMilli() - (5 - id), BigDecimal.TEN, 3)).toList());
        var result = verifier.verify(available);
        assertThat(result.historyStatus()).isEqualTo(HistoryStatus.DATABASE_REBUILT);
        assertThat(result.frequencyCount()).isEqualTo(5);
        assertThat(result.amountSum()).isEqualByComparingTo("50.00");
        assertThat(result.distinctRecipients()).isOne();
        var evaluator = new com.example.realtime.fraud.rule.FdsRuleEvaluator(
                new com.example.realtime.fraud.rule.FdsRuleProperties(5, new BigDecimal("5000000"), 4));
        assertThat(evaluator.evaluate(result).matches()).singleElement()
                .satisfies(rule -> assertThat(rule.code().name()).isEqualTo("HIGH_FREQUENCY"));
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
                BigDecimal.TEN.multiply(BigDecimal.valueOf(observed.size())), observed.size(),
                Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10), observed);
    }
}
