package com.example.realtime.fraud.aggregation;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class FdsWindowCalculatorTest {
    static FdsAggregationProperties policy() {
        return new FdsAggregationProperties(Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(10),
                Duration.ofMinutes(5), Duration.ofMinutes(20), Duration.ofHours(1), 1000);
    }
    private final FdsWindowCalculator calculator = new FdsWindowCalculator();

    @Test void excludesLeftBoundaryAndFutureButIncludesCurrentAndSameTimestamp() {
        var snapshot = calculator.calculate(1, 100, 900000, 900001, 0, List.of(
                entry(1, 900000, "10.00", 200), entry(2, 900000, "20", 201),
                entry(3, 600000, "30", 200), entry(4, 300000, "40", 202),
                entry(5, 900001, "50", 203)), policy());
        assertThat(snapshot.frequencyCount()).isEqualTo(2);
        assertThat(snapshot.amountSum()).isEqualByComparingTo("60");
        assertThat(snapshot.distinctRecipients()).isEqualTo(2);
        assertThat(snapshot.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.AVAILABLE);
    }

    @Test void sumsLargeDecimalsExactlyWithoutRounding() {
        var snapshot = calculator.calculate(1, 100, 900000, 900000, 0, List.of(
                entry(1, 900000, "99999999999999999.99", 200),
                entry(2, 899999, "0.01", 200)), policy());
        assertThat(snapshot.amountSum()).isEqualByComparingTo("100000000000000000.00");
        assertThat(snapshot.distinctRecipients()).isEqualTo(1);
    }

    @Test void coldHistoryIsNotReportedAsComplete() {
        var snapshot = calculator.calculate(1, 100, 900000, 900010, 900010,
                List.of(entry(1, 900000, "10", 200)), policy());
        assertThat(snapshot.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.WARMING_UP);
        assertThat(snapshot.frequencyCount()).isEqualTo(1);
    }

    @Test void fullObservationWindowIsAvailableAtExactBoundary() {
        var snapshot = calculator.calculate(1, 100, 900000, 900010, 300000,
                List.of(entry(1, 900000, "10", 200)), policy());
        assertThat(snapshot.historyStatus()).isEqualTo(FdsWindowSnapshot.HistoryStatus.AVAILABLE);
    }

    @Test void duplicateSnapshotMembersAreRejectedInsteadOfDoubleCounted() {
        var current = entry(1, 900000, "10", 200);
        assertThatThrownBy(() -> calculator.calculate(1, 100, 900000, 900000, 0,
                List.of(current, current), policy())).isInstanceOf(IllegalStateException.class);
    }

    @Test void missingCurrentTransferIsNotZeroSuccess() {
        assertThatThrownBy(() -> calculator.calculate(1, 100, 900000, 900000, 0,
                List.of(), policy())).isInstanceOf(IllegalStateException.class);
    }

    @Test void canonicalMoneyRejectsExcessScaleAndRange() {
        assertThat(FdsWindowCalculator.canonicalAmount(new BigDecimal("10.0"))).isEqualTo(new BigDecimal("10.00"));
        assertThatThrownBy(() -> FdsWindowCalculator.canonicalAmount(new BigDecimal("0.001")))
                .isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> FdsWindowCalculator.canonicalAmount(new BigDecimal("100000000000000000")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FdsWindowCalculator.canonicalAmount(BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void policyRejectsInsufficientHistoryAndInvalidCapacity() {
        assertThatThrownBy(() -> new FdsAggregationProperties(Duration.ofMinutes(5), Duration.ofMinutes(10),
                Duration.ofMinutes(10), Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofHours(1), 1000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FdsAggregationProperties(Duration.ofMinutes(5), Duration.ofMinutes(10),
                Duration.ofMinutes(10), Duration.ofMinutes(5), Duration.ofMinutes(20), Duration.ofHours(1), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private FdsWindowCalculator.Entry entry(long id, long time, String amount, long recipient) {
        return new FdsWindowCalculator.Entry(id, time, new BigDecimal(amount), recipient);
    }
}
