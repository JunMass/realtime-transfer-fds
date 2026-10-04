package com.example.realtime.operations;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.LongStream;
import static com.example.realtime.operations.Stage12Workload.*;
import static org.assertj.core.api.Assertions.*;

class Stage12WorkloadTest {
    static Fixture fixture(Pattern pattern, int count) {
        return create(UUID.randomUUID(), pattern, LongStream.rangeClosed(1, 20).boxed().toList(), count);
    }
    static Snapshot settled(Fixture fixture) {
        var balances = new HashMap<>(fixture.initialBalances());
        fixture.commands().forEach(command -> {
            balances.compute(command.sourceAccountId(), (id, balance) -> balance.subtract(command.amount()));
            balances.compute(command.targetAccountId(), (id, balance) -> balance.add(command.amount()));
        });
        return new Snapshot(fixture.commands(), balances);
    }

    @Test void patternsAreBoundedDeterministicAndHaveUniqueRequestIds() {
        var concentrated = fixture(Pattern.CONCENTRATED, 200);
        assertThat(concentrated.commands()).extracting(TransferCommand::sourceAccountId).containsOnly(1L);
        assertThat(concentrated.commands()).extracting(TransferCommand::requestId).doesNotHaveDuplicates();
        var ids = LongStream.rangeClosed(1, 20).boxed().toList();
        assertThat(create(concentrated.runId(), Pattern.CONCENTRATED, ids, 200)).isEqualTo(concentrated);
        var distributed = create(UUID.randomUUID(), Pattern.DISTRIBUTED, ids, 200);
        for (long id = 1; id <= 19; id += 2) {
            long selected = id;
            assertThat(distributed.commands().stream().filter(c -> c.sourceAccountId() == selected).count()).isEqualTo(20);
        }
        assertThat(distributed.commands()).allMatch(c -> c.amount().compareTo(new BigDecimal("1.00")) == 0);
        assertThat(balancesMatch(distributed, settled(distributed))).isTrue();
    }

    @Test void rejectsOversizedInvalidOrRepeatedAccountInputs() {
        var ids = LongStream.rangeClosed(1, 20).boxed().toList();
        for (int count : new int[]{0, 201}) assertThatIllegalArgumentException()
                .isThrownBy(() -> create(UUID.randomUUID(), Pattern.CONCENTRATED, ids, count));
        assertThatIllegalArgumentException().isThrownBy(() -> create(UUID.randomUUID(), Pattern.DISTRIBUTED, List.of(1L), 20));
        assertThatIllegalArgumentException().isThrownBy(() -> create(UUID.randomUUID(), Pattern.DISTRIBUTED,
                Collections.nCopies(20, 1L), 20));
    }

    @Test void checksEveryAccountNotOnlyTheTotalAndRejectsMissingAccounts() {
        var fixture = fixture(Pattern.CONCENTRATED, 20);
        var good = settled(fixture);
        var changed = new HashMap<>(good.balances());
        changed.compute(3L, (id, balance) -> balance.add(BigDecimal.ONE));
        changed.compute(4L, (id, balance) -> balance.subtract(BigDecimal.ONE));
        assertThat(balancesMatch(fixture, new Snapshot(good.completed(), changed))).isFalse();
        changed.remove(3L);
        assertThat(balancesMatch(fixture, new Snapshot(good.completed(), changed))).isFalse();
    }

    @Test void rejectsDuplicateRowsAndSameIdDifferentPayloadButAcceptsDecimalScale() {
        var fixture = fixture(Pattern.CONCENTRATED, 1);
        var command = fixture.commands().getFirst();
        var good = settled(fixture);
        assertThat(payloadsMatch(fixture, new Snapshot(List.of(command, command), good.balances()))).isFalse();
        var changed = new TransferCommand(command.requestId(), command.sourceAccountId(), command.targetAccountId(), new BigDecimal("2"));
        assertThat(payloadsMatch(fixture, new Snapshot(List.of(changed), good.balances()))).isFalse();
        var equivalent = new TransferCommand(command.requestId(), command.sourceAccountId(), command.targetAccountId(), BigDecimal.ONE);
        assertThat(balancesMatch(fixture, new Snapshot(List.of(equivalent), good.balances()))).isTrue();
    }

    @Test void percentileUsesNearestRankAndEmptySamplesAreUnknownNotZero() {
        assertThat(distribution(List.of())).isEqualTo(new Distribution(0, null, null, null));
        assertThat(distribution(LongStream.rangeClosed(1, 200).map(i -> i * 1_000_000).boxed().toList()))
                .isEqualTo(new Distribution(200, 100.0, 190.0, 198.0));
        assertThat(distribution(List.of(4_000_000L))).isEqualTo(new Distribution(1, 4.0, 4.0, 4.0));
        assertThatIllegalArgumentException().isThrownBy(() -> distribution(List.of(-1L)));
    }

    @Test void warmupUsesIndependentIdsAndFixtureCollectionsAreImmutable() {
        var warm = fixture(Pattern.CONCENTRATED, 20);
        var measured = create(UUID.randomUUID(), Pattern.CONCENTRATED,
                LongStream.rangeClosed(21, 40).boxed().toList(), 200);
        assertThat(measured.initialBalances().keySet()).doesNotContainAnyElementsOf(warm.initialBalances().keySet());
        assertThat(measured.commands()).extracting(TransferCommand::requestId)
                .doesNotContainAnyElementsOf(warm.commands().stream().map(TransferCommand::requestId).toList());
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> measured.commands().clear());
    }
}
