package com.example.realtime.operations;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Synthetic test data only. No connection, environment or production configuration access. */
final class Stage12Workload {
    enum Pattern { CONCENTRATED, DISTRIBUTED }
    static final BigDecimal INITIAL_BALANCE = new BigDecimal("100000.00");

    record Fixture(UUID runId, Pattern pattern, Map<Long, BigDecimal> initialBalances,
                   List<TransferCommand> commands) {
        Fixture {
            initialBalances = Map.copyOf(initialBalances);
            commands = List.copyOf(commands);
        }
    }

    static Fixture create(UUID runId, Pattern pattern, List<Long> accountIds, int count) {
        Objects.requireNonNull(runId);
        Objects.requireNonNull(pattern);
        if (count < 1 || count > 200 || accountIds.size() != 20
                || new HashSet<>(accountIds).size() != 20
                || accountIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Expected 20 distinct accounts and 1..200 inputs");
        }
        var balances = new LinkedHashMap<Long, BigDecimal>();
        accountIds.forEach(id -> balances.put(id, INITIAL_BALANCE));
        var commands = new ArrayList<TransferCommand>();
        for (int i = 0; i < count; i++) {
            int pair = pattern == Pattern.CONCENTRATED ? 0 : i % 10;
            var id = UUID.nameUUIDFromBytes((runId + ":" + i).getBytes(StandardCharsets.UTF_8));
            commands.add(new TransferCommand(id, accountIds.get(pair * 2), accountIds.get(pair * 2 + 1),
                    new BigDecimal("1.00")));
        }
        return new Fixture(runId, pattern, balances, commands);
    }

    record Snapshot(List<TransferCommand> completed, Map<Long, BigDecimal> balances) {
        Snapshot { completed = List.copyOf(completed); balances = Map.copyOf(balances); }
    }

    static boolean payloadsMatch(Fixture fixture, Snapshot snapshot) {
        var expected = new HashMap<UUID, TransferCommand>();
        fixture.commands().forEach(command -> expected.put(command.requestId(), command));
        var seen = new HashSet<UUID>();
        for (var actual : snapshot.completed()) {
            var wanted = expected.get(actual.requestId());
            if (!seen.add(actual.requestId()) || wanted == null
                    || !wanted.sourceAccountId().equals(actual.sourceAccountId())
                    || !wanted.targetAccountId().equals(actual.targetAccountId())
                    || wanted.amount().compareTo(actual.amount()) != 0) return false;
        }
        return true;
    }

    static boolean balancesMatch(Fixture fixture, Snapshot snapshot) {
        if (!payloadsMatch(fixture, snapshot)) return false;
        var expected = new HashMap<>(fixture.initialBalances());
        for (var command : snapshot.completed()) {
            expected.compute(command.sourceAccountId(), (id, balance) -> balance.subtract(command.amount()));
            expected.compute(command.targetAccountId(), (id, balance) -> balance.add(command.amount()));
        }
        return expected.keySet().equals(snapshot.balances().keySet())
                && expected.entrySet().stream().allMatch(entry -> {
                    var actual = snapshot.balances().get(entry.getKey());
                    return actual.signum() >= 0 && actual.compareTo(entry.getValue()) == 0;
                });
    }

    record Distribution(int samples, Double p50Millis, Double p95Millis, Double p99Millis) { }

    static Distribution distribution(List<Long> nanos) {
        if (nanos.isEmpty()) return new Distribution(0, null, null, null);
        var sorted = nanos.stream().sorted().toList();
        if (sorted.getFirst() < 0) throw new IllegalArgumentException("Negative duration");
        return new Distribution(sorted.size(), percentile(sorted, .50), percentile(sorted, .95), percentile(sorted, .99));
    }

    private static double percentile(List<Long> sorted, double p) {
        return sorted.get((int) Math.ceil(p * sorted.size()) - 1) / 1_000_000.0;
    }
}
