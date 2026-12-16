package com.example.realtime.fraud.rule;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import static com.example.realtime.fraud.rule.FdsRuleEvaluation.*;

/** Pure evaluation: no Redis, database, clock reads or state changes. */
public final class FdsRuleEvaluator {
    private final FdsRuleProperties policy;

    public FdsRuleEvaluator(FdsRuleProperties policy) { this.policy = Objects.requireNonNull(policy); }

    public FdsRuleEvaluation evaluate(FdsWindowSnapshot snapshot) {
        validate(snapshot);
        // AVAILABLE (long Redis history) and DATABASE_VERIFIED (short history confirmed by PostgreSQL) are both complete.
        boolean complete = snapshot.historyStatus().complete();
        return new FdsRuleEvaluation(snapshot, List.of(
                result(RuleCode.HIGH_FREQUENCY, BigDecimal.valueOf(snapshot.frequencyCount()),
                        BigDecimal.valueOf(policy.frequencyThreshold()), snapshot.frequencyWindow(), complete),
                result(RuleCode.HIGH_AMOUNT_SUM, snapshot.amountSum(), policy.amountThreshold(), snapshot.amountWindow(), complete),
                result(RuleCode.MANY_DISTINCT_RECIPIENTS, BigDecimal.valueOf(snapshot.distinctRecipients()),
                        BigDecimal.valueOf(policy.recipientThreshold()), snapshot.recipientWindow(), complete)));
    }

    private RuleResult result(RuleCode code, BigDecimal value, BigDecimal threshold, Duration window, boolean complete) {
        Decision decision = value.compareTo(threshold) >= 0 ? Decision.MATCHED
                : complete ? Decision.NOT_MATCHED : Decision.INSUFFICIENT_HISTORY;
        return new RuleResult(code, value, threshold, window, decision);
    }

    private void validate(FdsWindowSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot.transferId() <= 0 || snapshot.sourceAccountId() <= 0
                || snapshot.frequencyCount() < 1 || snapshot.distinctRecipients() < 1
                || snapshot.amountSum() == null || snapshot.amountSum().signum() <= 0
                || snapshot.amountSum().stripTrailingZeros().scale() > 2
                || snapshot.evaluatedAt() == null || snapshot.observedAt() == null
                || snapshot.historyStartedAt() == null || snapshot.historyStatus() == null) {
            throw new IllegalArgumentException("Invalid FDS snapshot");
        }
        Duration largest = Duration.ZERO;
        for (Duration window : new Duration[]{snapshot.frequencyWindow(), snapshot.amountWindow(), snapshot.recipientWindow()}) {
            if (window == null || window.isNegative() || window.isZero() || window.compareTo(Duration.ofDays(7)) > 0) {
                throw new IllegalArgumentException("Invalid snapshot window");
            }
            if (window.compareTo(largest) > 0) largest = window;
        }
        // AVAILABLE must match the Redis history length; WARMING_UP and DATABASE_VERIFIED both mean a short history.
        boolean available = !snapshot.evaluatedAt().minus(largest).isBefore(snapshot.historyStartedAt());
        if (snapshot.evaluatedAt().isAfter(snapshot.observedAt())
                || snapshot.historyStartedAt().isAfter(snapshot.observedAt())
                || available != (snapshot.historyStatus() == FdsWindowSnapshot.HistoryStatus.AVAILABLE)) {
            throw new IllegalArgumentException("Inconsistent snapshot history");
        }
    }
}
