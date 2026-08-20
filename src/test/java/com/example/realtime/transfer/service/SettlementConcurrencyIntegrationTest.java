package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class SettlementConcurrencyIntegrationTest {

    private final SettlementService settlementService;
    private final AccountRepository accountRepository;
    private final AccountTransferRepository accountTransferRepository;

    private ExecutorService executor;

    @Autowired
    SettlementConcurrencyIntegrationTest(
            SettlementService settlementService,
            AccountRepository accountRepository,
            AccountTransferRepository accountTransferRepository
    ) {
        this.settlementService = settlementService;
        this.accountRepository = accountRepository;
        this.accountTransferRepository = accountTransferRepository;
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

    private Account saveAccount(String prefix, String balance) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return accountRepository.saveAndFlush(Account.create(
                prefix + "-" + suffix,
                new BigDecimal(balance)
        ));
    }

    private TransferCommand command(Account source, Account target, String amount) {
        return new TransferCommand(
                UUID.randomUUID(),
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
