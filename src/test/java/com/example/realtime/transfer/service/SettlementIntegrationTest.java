package com.example.realtime.transfer.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.exception.InsufficientBalanceException;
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

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@Import(PostgreSqlTestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class SettlementIntegrationTest {

    private final SettlementService settlementService;
    private final AccountRepository accountRepository;
    private final AccountTransferRepository accountTransferRepository;

    @Autowired
    SettlementIntegrationTest(
            SettlementService settlementService,
            AccountRepository accountRepository,
            AccountTransferRepository accountTransferRepository
    ) {
        this.settlementService = settlementService;
        this.accountRepository = accountRepository;
        this.accountTransferRepository = accountTransferRepository;
    }

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        accountTransferRepository.deleteAll();
        accountRepository.deleteAll();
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
