package com.example.realtime.persistence;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.repository.AccountRepository;
import com.example.realtime.fraud.domain.AlertStatus;
import com.example.realtime.fraud.domain.FraudAlert;
import com.example.realtime.fraud.domain.NotificationStatus;
import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class DatabaseIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16.4-alpine");

    private final AccountRepository accountRepository;
    private final AccountTransferRepository accountTransferRepository;
    private final FraudAlertRepository fraudAlertRepository;
    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;

    @Autowired
    DatabaseIntegrationTest(
            AccountRepository accountRepository,
            AccountTransferRepository accountTransferRepository,
            FraudAlertRepository fraudAlertRepository,
            JdbcTemplate jdbcTemplate,
            EntityManager entityManager
    ) {
        this.accountRepository = accountRepository;
        this.accountTransferRepository = accountTransferRepository;
        this.fraudAlertRepository = fraudAlertRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.entityManager = entityManager;
    }

    @Test
    void accountNumberMustBeUnique() {
        String accountNumber = uniqueAccountNumber("unique");
        accountRepository.saveAndFlush(Account.create(accountNumber, new BigDecimal("10000.00")));

        assertThatThrownBy(() -> accountRepository.saveAndFlush(
                Account.create(accountNumber, new BigDecimal("20000.00"))
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void transferRequestIdMustBeUnique() {
        Account source = saveAccount("request-source");
        Account target = saveAccount("request-target");
        UUID requestId = UUID.randomUUID();

        accountTransferRepository.saveAndFlush(
                AccountTransfer.request(requestId, source, target, new BigDecimal("1000.00"))
        );

        assertThatThrownBy(() -> accountTransferRepository.saveAndFlush(
                AccountTransfer.request(requestId, source, target, new BigDecimal("2000.00"))
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void accountBalanceMustNotBeNegative() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO account (account_number, balance)
                VALUES (?, ?)
                """,
                uniqueAccountNumber("negative-balance"),
                new BigDecimal("-0.01")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void transferAmountMustBePositive() {
        Account source = saveAccount("amount-source");
        Account target = saveAccount("amount-target");

        assertThatThrownBy(() -> insertTransfer(
                UUID.randomUUID(),
                source.getId(),
                target.getId(),
                BigDecimal.ZERO
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sourceAndTargetAccountsMustBeDifferent() {
        Account account = saveAccount("same-account");

        assertThatThrownBy(() -> insertTransfer(
                UUID.randomUUID(),
                account.getId(),
                account.getId(),
                new BigDecimal("1000.00")
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void transferAndRuleCodeCombinationMustBeUnique() {
        Account source = saveAccount("alert-source");
        Account target = saveAccount("alert-target");
        AccountTransfer transfer = saveTransfer(source, target);

        fraudAlertRepository.saveAndFlush(FraudAlert.open(
                transfer,
                source,
                "HIGH_FREQUENCY",
                80,
                Map.of("transferCount", 6, "threshold", 5)
        ));

        assertThatThrownBy(() -> fraudAlertRepository.saveAndFlush(FraudAlert.open(
                transfer,
                source,
                "HIGH_FREQUENCY",
                90,
                Map.of("transferCount", 7, "threshold", 5)
        ))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void fraudAlertEvidenceCanBeStoredAndLoadedAsJsonb() {
        Account source = saveAccount("json-source");
        Account target = saveAccount("json-target");
        AccountTransfer transfer = saveTransfer(source, target);

        FraudAlert saved = fraudAlertRepository.saveAndFlush(FraudAlert.open(
                transfer,
                source,
                "HIGH_AMOUNT_SUM",
                75,
                Map.of(
                        "windowMinutes", 10,
                        "amountSum", "5500000.00",
                        "threshold", "5000000.00"
                )
        ));

        Long alertId = saved.getId();
        entityManager.clear();

        FraudAlert found = fraudAlertRepository.findById(alertId).orElseThrow();

        assertThat(((Number) found.getEvidence().get("windowMinutes")).intValue()).isEqualTo(10);
        assertThat(found.getEvidence())
                .containsEntry("amountSum", "5500000.00")
                .containsEntry("threshold", "5000000.00");
        assertThat(found.getStatus()).isEqualTo(AlertStatus.OPEN);
        assertThat(found.getNotificationStatus()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void accountCanBeLoadedWithPessimisticWriteLock() {
        Account saved = saveAccount("lock");
        Long accountId = saved.getId();
        entityManager.clear();

        Account locked = accountRepository.findByIdForUpdate(accountId).orElseThrow();

        assertThat(locked.getId()).isEqualTo(accountId);
        assertThat(entityManager.getLockMode(locked)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }

    private Account saveAccount(String prefix) {
        return accountRepository.saveAndFlush(Account.create(
                uniqueAccountNumber(prefix),
                new BigDecimal("10000.00")
        ));
    }

    private AccountTransfer saveTransfer(Account source, Account target) {
        return accountTransferRepository.saveAndFlush(AccountTransfer.request(
                UUID.randomUUID(),
                source,
                target,
                new BigDecimal("1000.00")
        ));
    }

    private void insertTransfer(
            UUID requestId,
            Long sourceAccountId,
            Long targetAccountId,
            BigDecimal amount
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO account_transfer (
                    request_id,
                    source_account_id,
                    target_account_id,
                    amount,
                    status,
                    fds_status
                )
                VALUES (?, ?, ?, ?, 'REQUESTED', 'PENDING')
                """,
                requestId,
                sourceAccountId,
                targetAccountId,
                amount
        );
    }

    private String uniqueAccountNumber(String prefix) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return prefix + "-" + suffix;
    }
}
