package com.example.realtime.account.service;

import com.example.realtime.account.dto.AccountResponse;
import com.example.realtime.account.dto.CreateAccountRequest;
import com.example.realtime.account.exception.DuplicateAccountNumberException;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class AccountServiceConcurrencyIntegrationTest {

    private final AccountService accountService;
    private final AccountRepository accountRepository;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    private ExecutorService executor;

    @Autowired
    AccountServiceConcurrencyIntegrationTest(
            AccountService accountService,
            AccountRepository accountRepository,
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager
    ) {
        this.accountService = accountService;
        this.accountRepository = accountRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @BeforeEach
    void setUp() {
        accountRepository.deleteAll();
        executor = Executors.newFixedThreadPool(3);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        executor.shutdownNow();
        executor.awaitTermination(5, TimeUnit.SECONDS);
        accountRepository.deleteAll();
    }

    @Test
    void convertsTheLosingConcurrentUniqueViolationToDuplicateAccountNumber() throws Exception {
        String accountNumber = "concurrent-account-number";
        CreateAccountRequest request = new CreateAccountRequest(
                accountNumber,
                new BigDecimal("1000.00")
        );
        CountDownLatch tableLockAcquired = new CountDownLatch(1);
        CountDownLatch releaseTableLock = new CountDownLatch(1);
        AtomicInteger tableLockHolderPid = new AtomicInteger();
        Future<Void> tableLockHolder = executor.submit(() -> {
            transactionTemplate.executeWithoutResult(status -> {
                jdbcTemplate.execute("lock table account in share mode");
                tableLockHolderPid.set(currentBackendPid());
                tableLockAcquired.countDown();
                awaitLatch(releaseTableLock);
            });
            return null;
        });
        assertThat(tableLockAcquired.await(5, TimeUnit.SECONDS)).isTrue();

        Future<Object> first = executor.submit(() -> createAccountResult(request));
        Future<Object> second = executor.submit(() -> createAccountResult(request));
        try {
            await()
                    .atMost(Duration.ofSeconds(5))
                    .pollInterval(Duration.ofMillis(50))
                    .untilAsserted(() ->
                            assertThat(blockingTransactionCount(tableLockHolderPid.get()))
                                    .as("Both account creations passed the duplicate precheck")
                                    .isEqualTo(2)
                    );
        } finally {
            releaseTableLock.countDown();
        }

        tableLockHolder.get(5, TimeUnit.SECONDS);
        List<Object> results = List.of(
                first.get(10, TimeUnit.SECONDS),
                second.get(10, TimeUnit.SECONDS)
        );

        assertThat(results.stream().filter(AccountResponse.class::isInstance).count())
                .isEqualTo(1);
        List<DuplicateAccountNumberException> failures = results.stream()
                .filter(DuplicateAccountNumberException.class::isInstance)
                .map(DuplicateAccountNumberException.class::cast)
                .toList();
        assertThat(failures).hasSize(1);
        assertThat(rootCause(failures.getFirst()))
                .isInstanceOfSatisfying(SQLException.class, databaseFailure -> {
                    assertThat(databaseFailure.getSQLState()).isEqualTo("23505");
                    assertThat(databaseFailure.getMessage())
                            .contains("uk_account_account_number");
                });
        assertThat(accountRepository.count()).isEqualTo(1);
        assertThat(accountRepository.findByAccountNumber(accountNumber)).isPresent();
    }

    private Object createAccountResult(CreateAccountRequest request) {
        try {
            return accountService.createAccount(request);
        } catch (RuntimeException exception) {
            return exception;
        }
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("concurrent account prechecks timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("concurrent account prechecks were interrupted", exception);
        }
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

    private Throwable rootCause(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
