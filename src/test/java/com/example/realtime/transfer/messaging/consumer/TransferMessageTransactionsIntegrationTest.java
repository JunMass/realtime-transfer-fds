package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.service.AuditLogService;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.service.SettlementService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static com.example.realtime.transfer.messaging.consumer.TransferMessageStateStore.State.*;
import static org.assertj.core.api.Assertions.*;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class TransferMessageTransactionsIntegrationTest {
    @Autowired TransferMessageTransactions transactions;
    @Autowired SettlementService settlement;
    @Autowired AccountRepository accounts;
    @Autowired AuditLogService audits;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean TransferMessageStateStore states;

    @Test void v3BackfillsV2FailuresWithoutChangingAudits() {
        String schema = "guard_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        org.flywaydb.core.Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                .target("2").load().migrate();
        jdbc.update("INSERT INTO " + schema + ".audit_log(event_type, processing_status, consumer_group, "
                + "source_topic, source_partition, source_offset, attempt_count) "
                + "VALUES ('FINAL_FAILURE', 'FAILED', 'settlement', 'transfer-command', 0, 42, 3)");
        org.flywaydb.core.Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
        assertThat(jdbc.queryForObject("SELECT state FROM " + schema + ".transfer_message_state", String.class))
                .isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM " + schema + ".audit_log", Integer.class)).isEqualTo(1);
    }

    @Test void unfinishedSettlementBlocksNewSettlementAndFailureThenCommitsTogether() throws Exception {
        var id = identity();
        var command = command();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var workers = Executors.newSingleThreadExecutor();
        try {
            var oldOwner = workers.submit(() -> transactions.settle(id, command, received -> {
                settlement.handle(received); // Balances have changed in this still-uncommitted transaction.
                entered.countDown();
                try {
                    if (!release.await(8, TimeUnit.SECONDS)) throw new IllegalStateException("Test release timed out");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                }
            }));
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> transactions.settle(id, command, settlement)).isInstanceOf(TransferMessageBusyException.class);
            assertThatThrownBy(() -> transactions.recordFailure(failure(id, command))).isInstanceOf(TransferMessageBusyException.class);
            assertThat(audits.findMessage(id.group(), id.topic(), 0, 0L, "FINAL_FAILURE")).isEmpty();
            release.countDown();
            assertThat(oldOwner.get(5, TimeUnit.SECONDS)).isEqualTo(COMPLETED);
            assertThat(transactions.recordFailure(failure(id, command))).isEmpty();
            assertThat(transactions.settle(id, command, received -> { throw new AssertionError("duplicate settlement"); }))
                    .isEqualTo(COMPLETED);
            assertBalance(command.sourceAccountId(), "90");
            assertBalance(command.targetAccountId(), "110");
        } finally {
            release.countDown();
            workers.shutdownNow();
            assertThat(workers.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test void rollbackReleasesClaimAndRollsBackBalancesBeforeFailureWins() {
        var id = identity();
        var command = command();
        assertThatThrownBy(() -> transactions.settle(id, command, received -> {
            settlement.handle(received);
            throw new IllegalStateException("Force rollback after account writes");
        })).isInstanceOf(IllegalStateException.class);
        assertBalance(command.sourceAccountId(), "100");
        assertBalance(command.targetAccountId(), "100");
        assertThat(transactions.recordFailure(failure(id, command))).isPresent();
        assertThat(transactions.settle(id, command, received -> { throw new AssertionError("late owner must not settle"); }))
                .isEqualTo(FAILED);
        assertThat(audits.findMessage(id.group(), id.topic(), 0, 0L, "FINAL_FAILURE")).isPresent();
    }

    @Test void failureTransactionRollsBackBothAuditAndTerminalState() {
        var id = identity();
        var command = command();
        TransferMessageStateStore stateTarget = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(states);
        org.mockito.Mockito.doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("Force rollback after audit and state writes");
        }).when(stateTarget).finish(id, FAILED);
        assertThatThrownBy(() -> transactions.recordFailure(failure(id, command)))
                .isInstanceOf(org.springframework.dao.InvalidDataAccessApiUsageException.class)
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Force rollback after audit and state writes");
        assertThat(audits.findMessage(id.group(), id.topic(), 0, 0L, "FINAL_FAILURE")).isEmpty();
        assertThat(transactions.settle(id, command, settlement)).isEqualTo(COMPLETED);
    }

    private TransferMessageIdentity identity() {
        var id = new TransferMessageIdentity("guard-" + UUID.randomUUID(), "transfer-command", 0, 0);
        transactions.prepare(id);
        return id;
    }

    private TransferCommand command() {
        var source = accounts.saveAndFlush(Account.create(UUID.randomUUID().toString(), new BigDecimal("100")));
        var target = accounts.saveAndFlush(Account.create(UUID.randomUUID().toString(), new BigDecimal("100")));
        return new TransferCommand(UUID.randomUUID(), source.getId(), target.getId(), BigDecimal.TEN);
    }

    private AuditLog failure(TransferMessageIdentity id, TransferCommand command) {
        return AuditLog.recordMessage(null, command.requestId(), "FINAL_FAILURE", "FAILED", "RETRIES_EXHAUSTED",
                "Retry attempts exhausted", id.group(), id.topic(), id.partition(), id.offset(), 3);
    }

    private void assertBalance(long accountId, String expected) {
        assertThat(accounts.findById(accountId).orElseThrow().getBalance()).isEqualByComparingTo(expected);
    }
}
