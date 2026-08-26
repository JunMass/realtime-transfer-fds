package com.example.realtime.account.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.dto.AccountResponse;
import com.example.realtime.account.dto.CreateAccountRequest;
import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.account.exception.DuplicateAccountNumberException;
import com.example.realtime.account.repository.AccountRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private AccountService accountService;

    @Test
    void createsAccountWithNormalizedAccountNumber() {
        CreateAccountRequest request = new CreateAccountRequest(
                "  110-123-456789  ",
                new BigDecimal("100000.00")
        );
        when(accountRepository.existsByAccountNumber("110-123-456789")).thenReturn(false);
        when(accountRepository.saveAndFlush(any(Account.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AccountResponse response = accountService.createAccount(request);

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).saveAndFlush(accountCaptor.capture());
        assertThat(accountCaptor.getValue().getAccountNumber()).isEqualTo("110-123-456789");
        assertThat(response.accountNumber()).isEqualTo("110-123-456789");
        assertThat(response.balance()).isEqualByComparingTo("100000.00");
    }

    @Test
    void rejectsAccountNumberFoundByPrecheck() {
        CreateAccountRequest request = new CreateAccountRequest(
                "account-001",
                BigDecimal.ZERO
        );
        when(accountRepository.existsByAccountNumber("account-001")).thenReturn(true);

        assertThatThrownBy(() -> accountService.createAccount(request))
                .isInstanceOf(DuplicateAccountNumberException.class)
                .hasMessage("이미 존재하는 계좌번호입니다.");
        verify(accountRepository, never()).saveAndFlush(any(Account.class));
    }

    @Test
    void convertsDatabaseUniqueViolationToDuplicateAccountNumberException() {
        CreateAccountRequest request = new CreateAccountRequest(
                "account-001",
                BigDecimal.ZERO
        );
        DataIntegrityViolationException databaseException =
                dataIntegrityViolation("uk_account_account_number");
        when(accountRepository.existsByAccountNumber("account-001")).thenReturn(false);
        when(accountRepository.saveAndFlush(any(Account.class))).thenThrow(databaseException);

        assertThatThrownBy(() -> accountService.createAccount(request))
                .isInstanceOf(DuplicateAccountNumberException.class)
                .hasMessage("이미 존재하는 계좌번호입니다.")
                .hasCause(databaseException);
    }

    @Test
    void propagatesOtherDatabaseIntegrityViolationWithoutConvertingIt() {
        CreateAccountRequest request = new CreateAccountRequest(
                "account-001",
                BigDecimal.ZERO
        );
        DataIntegrityViolationException databaseException =
                dataIntegrityViolation("ck_account_balance_non_negative");
        when(accountRepository.existsByAccountNumber("account-001")).thenReturn(false);
        when(accountRepository.saveAndFlush(any(Account.class))).thenThrow(databaseException);

        assertThatThrownBy(() -> accountService.createAccount(request))
                .isSameAs(databaseException);
    }

    @Test
    void returnsExistingAccount() {
        Account account = Account.create("account-001", new BigDecimal("5000.00"));
        when(accountRepository.findById(1L)).thenReturn(Optional.of(account));

        AccountResponse response = accountService.getAccount(1L);

        assertThat(response.accountNumber()).isEqualTo("account-001");
        assertThat(response.balance()).isEqualByComparingTo("5000.00");
    }

    @Test
    void throwsWhenAccountDoesNotExist() {
        when(accountRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.getAccount(1L))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("계좌를 찾을 수 없습니다.");
    }

    private DataIntegrityViolationException dataIntegrityViolation(String constraintName) {
        ConstraintViolationException constraintViolation = new ConstraintViolationException(
                "constraint violation",
                new SQLException("constraint violation"),
                constraintName
        );
        return new DataIntegrityViolationException("database integrity violation", constraintViolation);
    }
}
