package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.awaitility.Awaitility.await;
import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class SettlementConcurrencyIntegrationTest {

    private final SettlementService settlementService;
    private final AccountRepository accountRepository;
    private final AccountTransferRepository accountTransferRepository;
    private final EntityManager entityManager;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    private ExecutorService executor;

    @Autowired
    SettlementConcurrencyIntegrationTest(
            SettlementService settlementService,
            AccountRepository accountRepository,
            AccountTransferRepository accountTransferRepository,
            EntityManager entityManager,
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager
    ) {
        this.settlementService = settlementService;
        this.accountRepository = accountRepository;
        this.accountTransferRepository = accountTransferRepository;
        this.entityManager = entityManager;
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void setUp() {
        cleanDatabase();
        executor = Executors.newFixedThreadPool(3);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        executor.shutdownNow();
        executor.awaitTermination(5, TimeUnit.SECONDS);
        cleanDatabase();
    }

    @Test
    void serializesConcurrentTransfersFromSameSourceAccount() throws Exception {
        Account source = saveAccount("shared-source", "10000.00");
        Account firstTarget = saveAccount("first-target", "0.00");
        Account secondTarget = saveAccount("second-target", "0.00");
        TransferCommand firstCommand = command(source, firstTarget, "3000.00");
        TransferCommand secondCommand = command(source, secondTarget, "4000.00");

        runConcurrently(firstCommand, secondCommand);

        assertBalance(source.getId(), "3000.00");
        assertBalance(firstTarget.getId(), "3000.00");
        assertBalance(secondTarget.getId(), "4000.00");
        assertTotalBalance("10000.00", source, firstTarget, secondTarget);
        assertCompleted(firstCommand.requestId());
        assertCompleted(secondCommand.requestId());
    }

    @Test
    void completesOppositeDirectionTransfersWithoutDeadlock() throws Exception {
        Account firstAccount = saveAccount("first-account", "10000.00");
        Account secondAccount = saveAccount("second-account", "10000.00");
        TransferCommand forwardCommand = command(
                firstAccount,
                secondAccount,
                "3000.00"
        );
        TransferCommand reverseCommand = command(
                secondAccount,
                firstAccount,
                "2000.00"
        );

        runConcurrently(forwardCommand, reverseCommand);

        assertBalance(firstAccount.getId(), "9000.00");
        assertBalance(secondAccount.getId(), "11000.00");
        assertTotalBalance("20000.00", firstAccount, secondAccount);
        assertCompleted(forwardCommand.requestId());
        assertCompleted(reverseCommand.requestId());
    }

    @Test
    void appliesConcurrentDuplicateCommandOnlyOnce() throws Exception {
        Account source = saveAccount("duplicate-source", "10000.00");
        Account target = saveAccount("duplicate-target", "5000.00");
        TransferCommand duplicateCommand = command(source, target, "3000.00");

        runConcurrently(duplicateCommand, duplicateCommand);

        assertBalance(source.getId(), "7000.00");
        assertBalance(target.getId(), "8000.00");
        assertThat(accountTransferRepository.count()).isEqualTo(1);
        assertCompleted(duplicateCommand.requestId());
    }

    @Test
    void rollsBackLosingTransactionWhenDifferentPayloadsUseSameRequestId()
            throws Exception {
        UUID sharedRequestId = UUID.randomUUID();
        Account firstSource = saveAccount("conflict-first-source", "10000.00");
        Account firstTarget = saveAccount("conflict-first-target", "100.00");
        Account secondSource = saveAccount("conflict-second-source", "20000.00");
        Account secondTarget = saveAccount("conflict-second-target", "200.00");
        TransferCommand firstCommand = command(
                sharedRequestId,
                firstSource,
                firstTarget,
                "1000.00"
        );
        TransferCommand secondCommand = command(
                sharedRequestId,
                secondSource,
                secondTarget,
                "2000.00"
        );
        CountDownLatch tableLockAcquired = new CountDownLatch(1);
        CountDownLatch releaseTableLock = new CountDownLatch(1);
        AtomicInteger tableLockHolderPid = new AtomicInteger();
        Future<Void> tableLockHolder = executor.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                jdbcTemplate.execute("lock table account_transfer in share mode");
                tableLockHolderPid.set(currentBackendPid());
                tableLockAcquired.countDown();
                awaitLatch(releaseTableLock, "account_transfer table lock release");
            });
            return null;
        });
        assertThat(tableLockAcquired.await(5, TimeUnit.SECONDS)).isTrue();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Void> first = executor.submit(settlementTask(firstCommand, ready, start));
        Future<Void> second = executor.submit(settlementTask(secondCommand, ready, start));

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        try {
            await()
                    .atMost(Duration.ofSeconds(5))
                    .pollInterval(Duration.ofMillis(50))
                    .untilAsserted(() ->
                            assertThat(blockingTransactionCount(tableLockHolderPid.get()))
                                    .as("Both settlements reached the account_transfer insert")
                                    .isEqualTo(2)
                    );
        } finally {
            releaseTableLock.countDown();
        }

        tableLockHolder.get(5, TimeUnit.SECONDS);

        Throwable firstFailure = getFailure(first);
        Throwable secondFailure = getFailure(second);
        List<Throwable> failures = Stream.of(firstFailure, secondFailure)
                .filter(Objects::nonNull)
                .toList();

        assertThat(failures).hasSize(1);
        Throwable losingFailure = failures.getFirst();
        assertThat(losingFailure).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(rootCause(losingFailure))
                .isInstanceOfSatisfying(SQLException.class, databaseFailure -> {
                    assertThat(databaseFailure.getSQLState()).isEqualTo("23505");
                    assertThat(databaseFailure.getMessage())
                            .contains("uk_account_transfer_request_id");
                });
        assertThat(accountTransferRepository.count()).isEqualTo(1);

        AccountTransfer winner = accountTransferRepository.findByRequestId(sharedRequestId)
                .orElseThrow();
        assertThat(winner.getStatus()).isEqualTo(TransferStatus.COMPLETED);

        if (winner.getSourceAccount().getId().equals(firstSource.getId())) {
            assertThat(winner.getTargetAccount().getId()).isEqualTo(firstTarget.getId());
            assertThat(winner.getAmount()).isEqualByComparingTo("1000.00");
            assertBalance(firstSource.getId(), "9000.00");
            assertBalance(firstTarget.getId(), "1100.00");
            assertBalance(secondSource.getId(), "20000.00");
            assertBalance(secondTarget.getId(), "200.00");
        } else {
            assertThat(winner.getSourceAccount().getId()).isEqualTo(secondSource.getId());
            assertThat(winner.getTargetAccount().getId()).isEqualTo(secondTarget.getId());
            assertThat(winner.getAmount()).isEqualByComparingTo("2000.00");
            assertBalance(firstSource.getId(), "10000.00");
            assertBalance(firstTarget.getId(), "100.00");
            assertBalance(secondSource.getId(), "18000.00");
            assertBalance(secondTarget.getId(), "2200.00");
        }
    }

    @Test
    void waitsWhileAnotherTransactionHoldsTheFirstAccountRowLock() throws Exception {
        Account source = saveAccount("blocked-source", "10000.00");
        Account target = saveAccount("blocked-target", "5000.00");
        TransferCommand command = command(source, target, "1000.00");
        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);
        CountDownLatch settlementStarted = new CountDownLatch(1);
        AtomicInteger lockHolderPid = new AtomicInteger();

        Future<Void> lockHolder = executor.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                accountRepository.findByIdForUpdate(source.getId()).orElseThrow();
                Number backendPid = (Number) entityManager
                        .createNativeQuery("select pg_backend_pid()")
                        .getSingleResult();
                lockHolderPid.set(backendPid.intValue());
                lockAcquired.countDown();
                awaitLatch(releaseLock, "row lock release");
            });
            return null;
        });

        assertThat(lockAcquired.await(5, TimeUnit.SECONDS)).isTrue();

        Future<Void> settlement = executor.submit(() -> {
            settlementStarted.countDown();
            settlementService.handle(command);
            return null;
        });
        assertThat(settlementStarted.await(5, TimeUnit.SECONDS)).isTrue();

        try {
            await()
                    .atMost(Duration.ofSeconds(5))
                    .pollInterval(Duration.ofMillis(50))
                    .untilAsserted(() -> {
                        assertThat(isBlockedBy(lockHolderPid.get()))
                                .as("Settlement transaction is blocked by the row-lock holder")
                                .isTrue();
                        assertThat(settlement.isDone()).isFalse();
                    });
        } finally {
            releaseLock.countDown();
        }

        lockHolder.get(5, TimeUnit.SECONDS);
        settlement.get(5, TimeUnit.SECONDS);
        assertBalance(source.getId(), "9000.00");
        assertBalance(target.getId(), "6000.00");
        assertCompleted(command.requestId());
    }

    private void runConcurrently(
            TransferCommand firstCommand,
            TransferCommand secondCommand
    ) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Void> first = executor.submit(settlementTask(firstCommand, ready, start));
        Future<Void> second = executor.submit(settlementTask(secondCommand, ready, start));

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        first.get(10, TimeUnit.SECONDS);
        second.get(10, TimeUnit.SECONDS);
    }

    private Callable<Void> settlementTask(
            TransferCommand command,
            CountDownLatch ready,
            CountDownLatch start
    ) {
        return () -> {
            ready.countDown();
            start.await();
            settlementService.handle(command);
            return null;
        };
    }

    private Throwable getFailure(Future<Void> future) throws Exception {
        try {
            future.get(10, TimeUnit.SECONDS);
            return null;
        } catch (ExecutionException exception) {
            return exception.getCause();
        }
    }

    private Throwable rootCause(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }

    private boolean isBlockedBy(int blockingPid) {
        return blockingTransactionCount(blockingPid) > 0;
    }

    private long blockingTransactionCount(int blockingPid) {
        Long count = jdbcTemplate.queryForObject("""
                select count(*)
                from pg_stat_activity activity
                where activity.wait_event_type = 'Lock'
                  and cast(? as integer) = any(pg_blocking_pids(activity.pid))
                """, Long.class, blockingPid);
        return count == null ? 0L : count;
    }

    private int currentBackendPid() {
        Integer backendPid = jdbcTemplate.queryForObject(
                "select pg_backend_pid()",
                Integer.class
        );
        if (backendPid == null) {
            throw new IllegalStateException("PostgreSQL backend PID is missing");
        }
        return backendPid;
    }

    private void awaitLatch(CountDownLatch latch, String description) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException(description + " timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(description + " was interrupted", exception);
        }
    }

    private Account saveAccount(String prefix, String balance) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return accountRepository.saveAndFlush(Account.create(
                prefix + "-" + suffix,
                new BigDecimal(balance)
        ));
    }

    private TransferCommand command(Account source, Account target, String amount) {
        return command(UUID.randomUUID(), source, target, amount);
    }

    private TransferCommand command(
            UUID requestId,
            Account source,
            Account target,
            String amount
    ) {
        return new TransferCommand(
                requestId,
                source.getId(),
                target.getId(),
                new BigDecimal(amount)
        );
    }

    private void assertBalance(Long accountId, String expectedBalance) {
        Account account = accountRepository.findById(accountId).orElseThrow();
        assertThat(account.getBalance()).isEqualByComparingTo(expectedBalance);
    }

    private void assertTotalBalance(String expectedBalance, Account... accounts) {
        BigDecimal totalBalance = BigDecimal.ZERO;

        for (Account account : accounts) {
            BigDecimal balance = accountRepository.findById(account.getId())
                    .orElseThrow()
                    .getBalance();
            totalBalance = totalBalance.add(balance);
        }

        assertThat(totalBalance).isEqualByComparingTo(expectedBalance);
    }

    private void assertCompleted(UUID requestId) {
        AccountTransfer transfer = accountTransferRepository.findByRequestId(requestId)
                .orElseThrow();
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
    }

    private void cleanDatabase() {
        accountTransferRepository.deleteAll();
        accountRepository.deleteAll();
    }
}
