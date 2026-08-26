package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "app.settlement.transaction-timeout-seconds=1"
)
class SettlementTimeoutIntegrationTest {

    private final SettlementService settlementService;
    private final AccountRepository accountRepository;
    private final AccountTransferRepository accountTransferRepository;
    private final TransactionTemplate transactionTemplate;

    private ExecutorService executor;

    @Autowired
    SettlementTimeoutIntegrationTest(
            SettlementService settlementService,
            AccountRepository accountRepository,
            AccountTransferRepository accountTransferRepository,
            PlatformTransactionManager transactionManager
    ) {
        this.settlementService = settlementService;
        this.accountRepository = accountRepository;
        this.accountTransferRepository = accountTransferRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void setUp() {
        cleanDatabase();
        executor = Executors.newFixedThreadPool(2);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        executor.shutdownNow();
        executor.awaitTermination(5, TimeUnit.SECONDS);
        cleanDatabase();
    }

    @Test
    void rollsBackWhenPessimisticLockWaitExceedsTransactionTimeout() throws Exception {
        Account source = saveAccount("timeout-source", "10000.00");
        Account target = saveAccount("timeout-target", "5000.00");
        TransferCommand command = new TransferCommand(
                UUID.randomUUID(),
                source.getId(),
                target.getId(),
                new BigDecimal("1000.00")
        );
        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch releaseLock = new CountDownLatch(1);

        Future<Void> lockHolder = executor.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                accountRepository.findByIdForUpdate(source.getId()).orElseThrow();
                lockAcquired.countDown();
                awaitLatch(releaseLock);
            });
            return null;
        });

        assertThat(lockAcquired.await(5, TimeUnit.SECONDS)).isTrue();

        try {
            Future<Void> settlement = executor.submit(() -> {
                settlementService.handle(command);
                return null;
            });

            ExecutionException failure = catchThrowableOfType(
                    () -> settlement.get(10, TimeUnit.SECONDS),
                    ExecutionException.class
            );

            assertThat(failure).isNotNull();
            assertThat(rootCause(failure.getCause()))
                    .isInstanceOfSatisfying(SQLException.class, databaseFailure ->
                            assertThat(databaseFailure.getSQLState()).isEqualTo("57014")
                    );
        } finally {
            releaseLock.countDown();
        }

        lockHolder.get(5, TimeUnit.SECONDS);
        assertBalance(source.getId(), "10000.00");
        assertBalance(target.getId(), "5000.00");
        assertThat(accountTransferRepository.findByRequestId(command.requestId())).isEmpty();
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("lock release timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("lock holder was interrupted", exception);
        }
    }

    private Throwable rootCause(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }

    private Account saveAccount(String prefix, String balance) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return accountRepository.saveAndFlush(Account.create(
                prefix + "-" + suffix,
                new BigDecimal(balance)
        ));
    }

    private void assertBalance(Long accountId, String expectedBalance) {
        Account account = accountRepository.findById(accountId).orElseThrow();
        assertThat(account.getBalance()).isEqualByComparingTo(expectedBalance);
    }

    private void cleanDatabase() {
        accountTransferRepository.deleteAll();
        accountRepository.deleteAll();
    }
}
