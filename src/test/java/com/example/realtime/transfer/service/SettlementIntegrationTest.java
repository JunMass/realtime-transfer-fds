package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.exception.InsufficientBalanceException;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.support.PostgreSqlTestcontainersConfiguration;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.FdsStatus;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.event.TransferCompletedEventListener;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class SettlementIntegrationTest {

    private final SettlementService settlementService;
    private final AccountRepository accountRepository;
    private final AccountTransferRepository accountTransferRepository;
    private final TransactionTemplate transactionTemplate;

    @MockitoSpyBean
    private TransferCompletedEventListener eventListener;

    @MockitoSpyBean
    private TransferPostCommitService postCommitService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void postCommitProcessingReadsCommittedDataInADifferentDatabaseTransaction() {
        Account source = saveAccount("new-tx-source", "10000.00");
        Account target = saveAccount("new-tx-target", "5000.00");
        TransferCommand command = command(source, target, "1000.00");
        AtomicReference<Long> settlementTx = new AtomicReference<>();
        AtomicReference<Long> postCommitTx = new AtomicReference<>();
        AtomicReference<String> databaseReadOnly = new AtomicReference<>();
        AtomicBoolean validationCompleted = new AtomicBoolean();
        AtomicBoolean activeTransaction = new AtomicBoolean();

        doAnswer(invocation -> {
            activeTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            postCommitTx.set(jdbcTemplate.queryForObject("select txid_current()", Long.class));
            databaseReadOnly.set(jdbcTemplate.queryForObject("show transaction_read_only", String.class));
            invocation.callRealMethod(); // Includes the real repository reload and event validation.
            validationCompleted.set(true);
            return null;
        }).when(postCommitService).process(any(TransferCompletedEvent.class));

        transactionTemplate.executeWithoutResult(status -> {
            settlementTx.set(jdbcTemplate.queryForObject("select txid_current()", Long.class));
            settlementService.handle(command);
            assertThat(validationCompleted).isFalse();
        });

        // Assert outside the listener: its failure boundary must not swallow test failures.
        assertThat(validationCompleted).isTrue();
        assertThat(activeTransaction).isTrue();
        assertThat(postCommitTx.get()).isNotNull().isNotEqualTo(settlementTx.get());
        assertThat(databaseReadOnly.get()).isEqualTo("on");
    }

    @Autowired
    SettlementIntegrationTest(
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
    @AfterEach
    void cleanDatabase() {
        accountTransferRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    void invokesListenerOnlyAfterSettlementTransactionCommits() {
        Account source = saveAccount("after-commit-source", "10000.00");
        Account target = saveAccount("after-commit-target", "5000.00");
        TransferCommand command = command(source, target, "1000.00");

        transactionTemplate.executeWithoutResult(status -> {
            settlementService.handle(command);
            verify(eventListener, never())
                    .onTransferCompleted(any(TransferCompletedEvent.class));
            verify(postCommitService, never())
                    .process(any(TransferCompletedEvent.class));
        });

        ArgumentCaptor<TransferCompletedEvent> eventCaptor =
                ArgumentCaptor.forClass(TransferCompletedEvent.class);
        verify(eventListener, times(1)).onTransferCompleted(eventCaptor.capture());
        verify(postCommitService, times(1))
                .process(any(TransferCompletedEvent.class));

        TransferCompletedEvent event = eventCaptor.getValue();
        var stored = accountTransferRepository.findByRequestId(command.requestId()).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(stored.getFdsStatus()).isEqualTo(FdsStatus.PENDING);
        assertThat(stored.getFdsAttemptCount()).isZero();
        assertThat(stored.getCompletedAt()).isNotNull().isEqualTo(stored.getCreatedAt()).isEqualTo(stored.getUpdatedAt());
        assertThat(event.transferId()).isEqualTo(stored.getId());
        assertThat(event.completedAt()).isEqualTo(stored.getCompletedAt());
        assertThat(event.requestId()).isEqualTo(command.requestId());
        assertThat(event.sourceAccountId()).isEqualTo(source.getId());
        assertThat(event.targetAccountId()).isEqualTo(target.getId());
        assertThat(event.amount()).isEqualByComparingTo(command.amount());
    }

    @Test
    void doesNotInvokeListenerWhenSettlementTransactionRollsBack() {
        Account source = saveAccount("event-rollback-source", "10000.00");
        Account target = saveAccount("event-rollback-target", "5000.00");
        TransferCommand command = command(source, target, "1000.00");

        transactionTemplate.executeWithoutResult(status -> {
            settlementService.handle(command);
            verify(eventListener, never())
                    .onTransferCompleted(any(TransferCompletedEvent.class));
            verify(postCommitService, never())
                    .process(any(TransferCompletedEvent.class));
            status.setRollbackOnly();
        });

        verify(eventListener, never())
                .onTransferCompleted(any(TransferCompletedEvent.class));
        verify(postCommitService, never())
                .process(any(TransferCompletedEvent.class));
        assertBalance(source.getId(), "10000.00");
        assertBalance(target.getId(), "5000.00");
        assertThat(accountTransferRepository.findByRequestId(command.requestId()))
                .isEmpty();
    }

    @Test
    void postCommitFailureDoesNotUndoCommittedSettlement() {
        Account source = saveAccount("post-commit-failure-source", "10000.00");
        Account target = saveAccount("post-commit-failure-target", "5000.00");
        TransferCommand command = command(source, target, "1000.00");
        doThrow(new IllegalStateException("post-commit processing failed"))
                .when(postCommitService)
                .process(any(TransferCompletedEvent.class));

        assertThatCode(() -> settlementService.handle(command))
                .doesNotThrowAnyException();

        assertBalance(source.getId(), "9000.00");
        assertBalance(target.getId(), "6000.00");

        AccountTransfer transfer = accountTransferRepository
                .findByRequestId(command.requestId())
                .orElseThrow();
        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(transfer.getFdsStatus()).isEqualTo(FdsStatus.PENDING);
        verify(postCommitService, times(1))
                .process(any(TransferCompletedEvent.class));
    }

    @Test
    void insufficientBalanceDoesNotChangeAccountsOrCreateTransfer() {
        Account source = saveAccount("insufficient-source", "1000.00");
        Account target = saveAccount("insufficient-target", "500.00");
        TransferCommand command = command(source, target, "1000.01");

        assertThatThrownBy(() -> settlementService.handle(command))
                .isInstanceOf(InsufficientBalanceException.class);

        assertBalance(source.getId(), "1000.00");
        assertBalance(target.getId(), "500.00");
        assertThat(accountTransferRepository.findByRequestId(command.requestId()))
                .isEmpty();
    }

    @Test
    void withdrawalIsRolledBackWhenDepositFails() {
        Account source = saveAccount("rollback-source", "10000.00");
        Account target = saveAccount("rollback-target", "99999999999999999.99");
        TransferCommand command = command(source, target, "1.00");

        assertThatThrownBy(() -> settlementService.handle(command))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("balance must not exceed 17 integer digits");

        assertBalance(source.getId(), "10000.00");
        assertBalance(target.getId(), "99999999999999999.99");
        assertThat(accountTransferRepository.findByRequestId(command.requestId()))
                .isEmpty();
    }

    private Account saveAccount(String prefix, String balance) {
        return accountRepository.saveAndFlush(Account.create(
                uniqueAccountNumber(prefix),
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

    private String uniqueAccountNumber(String prefix) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return prefix + "-" + suffix;
    }
}
