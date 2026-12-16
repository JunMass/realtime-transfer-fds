package com.example.realtime.fraud.rule;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import static com.example.realtime.fraud.rule.FdsRuleEvaluation.*;
import static org.assertj.core.api.Assertions.*;

class FdsRuleEvaluatorTest {
    private final FdsRuleEvaluator evaluator = new FdsRuleEvaluator(new FdsRuleProperties(5, new BigDecimal("5000000"), 4));

    @ParameterizedTest
    @CsvSource({"4,NOT_MATCHED", "5,MATCHED", "6,MATCHED"})
    void frequencyBoundary(int count, Decision expected) {
        assertThat(evaluator.evaluate(snapshot(count, "1", 1, false)).rules().get(0).decision()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"4999999.99,NOT_MATCHED", "5000000.00,MATCHED", "5000000.01,MATCHED"})
    void amountBoundary(String amount, Decision expected) {
        assertThat(evaluator.evaluate(snapshot(1, amount, 1, false)).rules().get(1).decision()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"3,NOT_MATCHED", "4,MATCHED", "5,MATCHED"})
    void recipientBoundary(int count, Decision expected) {
        assertThat(evaluator.evaluate(snapshot(1, "1", count, false)).rules().get(2).decision()).isEqualTo(expected);
    }

    @Test void returnsAllMatchesWithImmutableEvidence() {
        var snapshot = snapshot(5, "5000000.0", 4, false);
        var evaluation = evaluator.evaluate(snapshot);
        assertThat(evaluation.snapshot()).isSameAs(snapshot);
        assertThat(evaluation.matches()).extracting(RuleResult::code)
                .containsExactly(RuleCode.HIGH_FREQUENCY, RuleCode.HIGH_AMOUNT_SUM, RuleCode.MANY_DISTINCT_RECIPIENTS);
        var amount = evaluation.rules().get(1);
        assertThat(amount.observedValue()).isEqualByComparingTo("5000000");
        assertThat(amount.threshold()).isEqualTo(new BigDecimal("5000000.00"));
        assertThat(amount.window()).isEqualTo(Duration.ofMinutes(10));
        assertThatThrownBy(() -> evaluation.rules().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThat(evaluator.evaluate(snapshot)).isEqualTo(evaluation);
    }

    @Test void warmingUpCanMatchButNeverClaimsUnmatchedRulesAreNormal() {
        var result = evaluator.evaluate(snapshot(5, "10", 1, true));
        assertThat(result.rules()).extracting(RuleResult::decision)
                .containsExactly(Decision.MATCHED, Decision.INSUFFICIENT_HISTORY, Decision.INSUFFICIENT_HISTORY);
        assertThat(result.snapshot().historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.WARMING_UP);
    }

    @Test void databaseVerifiedShortHistoryReportsUnmatchedRulesAsNotMatched() {
        var result = evaluator.evaluate(snapshot(5, "10", 1, true).databaseVerified());
        assertThat(result.rules()).extracting(RuleResult::decision)
                .containsExactly(Decision.MATCHED, Decision.NOT_MATCHED, Decision.NOT_MATCHED);
        assertThat(result.snapshot().historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.DATABASE_VERIFIED);
    }

    @Test void emptyMatchesDuringWarmupAreNotANormalVerdict() {
        var result = evaluator.evaluate(snapshot(1, "10", 1, true));
        assertThat(result.matches()).isEmpty();
        assertThat(result.rules()).allMatch(rule -> rule.decision() == Decision.INSUFFICIENT_HISTORY);
    }

    @Test void customThresholdsAreUsed() {
        var custom = new FdsRuleEvaluator(new FdsRuleProperties(2, new BigDecimal("100.00"), 2));
        assertThat(custom.evaluate(snapshot(2, "100", 2, false)).matches()).hasSize(3);
    }

    @Test void invalidInputIsRejectedInsteadOfNormalResult() {
        assertThatThrownBy(() -> evaluator.evaluate(snapshot(-1, "10", 1, false))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> evaluator.evaluate(snapshot(1, "-10", 1, false))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> evaluator.evaluate(null)).isInstanceOf(NullPointerException.class);
    }

    @Test void inconsistentHistoryIsRejected() {
        var s = snapshot(1, "10", 1, true);
        var invalid = new FdsWindowSnapshot(s.transferId(), s.sourceAccountId(), s.evaluatedAt(), s.observedAt(),
                s.historyStartedAt(), FdsWindowSnapshot.HistoryStatus.AVAILABLE, s.frequencyCount(), s.amountSum(),
                s.distinctRecipients(), s.frequencyWindow(), s.amountWindow(), s.recipientWindow(), s.windowTransferIds());
        assertThatThrownBy(() -> evaluator.evaluate(invalid)).isInstanceOf(IllegalArgumentException.class);
        // DATABASE_VERIFIED is only for a short Redis history; a long one must stay AVAILABLE.
        var l = snapshot(1, "10", 1, false);
        var verifiedLong = new FdsWindowSnapshot(l.transferId(), l.sourceAccountId(), l.evaluatedAt(), l.observedAt(),
                l.historyStartedAt(), FdsWindowSnapshot.HistoryStatus.DATABASE_VERIFIED, l.frequencyCount(), l.amountSum(),
                l.distinctRecipients(), l.frequencyWindow(), l.amountWindow(), l.recipientWindow(), l.windowTransferIds());
        assertThatThrownBy(() -> evaluator.evaluate(verifiedLong)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void evidenceUsesWindowsFromSnapshotNotSeparateEvaluatorDefaults() {
        var s = snapshot(1, "10", 1, false);
        var custom = new FdsWindowSnapshot(s.transferId(), s.sourceAccountId(), s.evaluatedAt(), s.observedAt(),
                s.historyStartedAt(), s.historyStatus(), s.frequencyCount(), s.amountSum(), s.distinctRecipients(),
                Duration.ofMinutes(2), Duration.ofMinutes(3), Duration.ofMinutes(4), s.windowTransferIds());
        assertThat(evaluator.evaluate(custom).rules()).extracting(RuleResult::window)
                .containsExactly(Duration.ofMinutes(2), Duration.ofMinutes(3), Duration.ofMinutes(4));
    }

    @Test void nonPositiveOrOverPreciseThresholdsAreRejected() {
        assertThatThrownBy(() -> new FdsRuleProperties(0, BigDecimal.ONE, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FdsRuleProperties(1, BigDecimal.ZERO, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FdsRuleProperties(1, new BigDecimal("0.001"), 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FdsRuleProperties(1, BigDecimal.ONE, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    private FdsWindowSnapshot snapshot(int count, String amount, int recipients, boolean warming) {
        return new FdsWindowSnapshot(1, 100, Instant.ofEpochSecond(1200), Instant.ofEpochSecond(1201),
                Instant.ofEpochSecond(warming ? 1199 : 0), warming ? FdsWindowSnapshot.HistoryStatus.WARMING_UP
                : FdsWindowSnapshot.HistoryStatus.AVAILABLE, count, new BigDecimal(amount), recipients,
                Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10), Set.of(1L));
    }
}
