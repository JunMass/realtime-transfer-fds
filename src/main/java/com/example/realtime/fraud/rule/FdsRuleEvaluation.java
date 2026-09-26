package com.example.realtime.fraud.rule;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/** Immutable evaluation evidence; not a persisted FraudAlert or an API response. */
public record FdsRuleEvaluation(FdsWindowSnapshot snapshot, List<RuleResult> rules) {
    public FdsRuleEvaluation {
        Objects.requireNonNull(snapshot, "snapshot");
        rules = List.copyOf(rules);
    }
    public enum RuleCode { HIGH_FREQUENCY, HIGH_AMOUNT_SUM, MANY_DISTINCT_RECIPIENTS }
    public enum Decision { MATCHED, NOT_MATCHED, INSUFFICIENT_HISTORY }
    public record RuleResult(RuleCode code, BigDecimal observedValue, BigDecimal threshold,
                             Duration window, Decision decision) { }

    public List<RuleResult> matches() {
        return rules.stream().filter(rule -> rule.decision() == Decision.MATCHED).toList();
    }
}
