package com.example.realtime.operations;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import static com.example.realtime.operations.Stage12Workload.*;
import static com.example.realtime.operations.Stage12WorkloadTest.*;
import static org.assertj.core.api.Assertions.*;

class Stage12LoadRunnerTest {
    final Fixture fixture = fixture(Pattern.DISTRIBUTED, 20);
    final Stage12LoadRunner runner = new Stage12LoadRunner(Duration.ofMillis(1));

    static class FakeGateway implements Stage12LoadRunner.Gateway {
        final List<TransferCommand> completed = new ArrayList<>();
        final Map<Long, BigDecimal> balances;
        FakeGateway(Fixture fixture) { balances = new HashMap<>(fixture.initialBalances()); }
        @Override public synchronized int post(TransferCommand command, Duration budget) throws Exception {
            assertThat(budget).isPositive();
            completed.add(command);
            balances.compute(command.sourceAccountId(), (id, balance) -> balance.subtract(command.amount()));
            balances.compute(command.targetAccountId(), (id, balance) -> balance.add(command.amount()));
            return 202;
        }
        @Override public synchronized Snapshot read(Fixture fixture, Duration budget) throws Exception {
            return new Snapshot(completed, balances);
        }
    }

    @Test void fakeClosedLoopCompletesWithSeparateHttpAndCompletionSummaries() throws Exception {
        var result = runner.run(fixture, 8, Duration.ofSeconds(2), new FakeGateway(fixture));
        assertThat(result.status()).isEqualTo("PASS");
        assertThat(result.submitted()).isEqualTo(20);
        assertThat(result.httpStatuses()).containsExactlyEntriesOf(Map.of(202, 20L));
        assertThat(result.uniqueCompleted()).isEqualTo(20);
        assertThat(result.unresolved()).isZero();
        assertThat(result.balancesMatch()).isTrue();
        assertThat(result.deadlineExceeded()).isFalse();
        assertThat(result.acceptedHttp().samples()).isEqualTo(20);
        assertThat(result.completionObserved().samples()).isEqualTo(20);
    }

    @Test void acceptedIsNotCompletedAndDeadlineLeavesUnresolvedWork() throws Exception {
        var gateway = new FakeGateway(fixture) {
            @Override public synchronized int post(TransferCommand command, Duration budget) { return 202; }
        };
        var result = runner.run(fixture, 1, Duration.ofMillis(100), gateway);
        assertThat(result.status()).isEqualTo("BLOCKED");
        assertThat(result.unresolved()).isEqualTo(20);
        assertThat(result.deadlineExceeded()).isTrue();
        assertThat(result.balancesMatch()).isNull();
    }

    @Test void lostHttpResponseCanStillCommitButDoesNotBecomeSuccessfulAcceptance() throws Exception {
        var gateway = new FakeGateway(fixture) {
            @Override public synchronized int post(TransferCommand command, Duration budget) throws Exception {
                super.post(command, budget);
                throw new IllegalStateException("SECRET_TOKEN_DATABASE_URL");
            }
        };
        var result = runner.run(fixture, 8, Duration.ofSeconds(2), gateway);
        assertThat(result.status()).isEqualTo("FAIL");
        assertThat(result.uniqueCompleted()).isEqualTo(20);
        assertThat(result.transportUnknown()).isEqualTo(20);
        assertThat(result.acceptedHttp().samples()).isZero();
        assertThat(JsonMapper.builder().build().writeValueAsString(result)).doesNotContain("SECRET", "Authorization", "jdbc:");
    }

    @Test void observationFailureDoesNotReuseOldSuccessOrBecomeZeroBacklog() throws Exception {
        var gateway = new FakeGateway(fixture) {
            @Override public Snapshot read(Fixture fixture, Duration budget) { throw new IllegalStateException("secret"); }
        };
        var result = runner.run(fixture, 8, Duration.ofMillis(100), gateway);
        assertThat(result.status()).isEqualTo("BLOCKED");
        assertThat(result.observationErrors()).isPositive();
        assertThat(result.balancesMatch()).isNull();
        assertThat(result.unresolved()).isEqualTo(20);
    }

    @Test void detectsBalanceCorruptionWithSameTotal() throws Exception {
        var gateway = new FakeGateway(fixture) {
            @Override public synchronized Snapshot read(Fixture fixture, Duration budget) {
                var wrong = new HashMap<>(balances);
                wrong.compute(1L, (id, balance) -> balance.add(BigDecimal.ONE));
                wrong.compute(2L, (id, balance) -> balance.subtract(BigDecimal.ONE));
                return new Snapshot(completed, wrong);
            }
        };
        var result = runner.run(fixture, 8, Duration.ofSeconds(2), gateway);
        assertThat(result.status()).isEqualTo("FAIL");
        assertThat(result.balancesMatch()).isFalse();
    }

    @Test void rejectsUnboundedInputsBeforeUsingGateway() {
        assertThatIllegalArgumentException().isThrownBy(() -> runner.run(fixture, 9, Duration.ofSeconds(1), null));
        assertThatIllegalArgumentException().isThrownBy(() -> runner.run(fixture, 1, Duration.ofSeconds(121), null));
        assertThatIllegalArgumentException().isThrownBy(() -> runner.run(fixture, 1, Duration.ZERO, null));
    }
}
