package com.example.realtime.account.service;

import com.example.realtime.account.domain.Account;
import com.example.realtime.account.dto.AccountResponse;
import com.example.realtime.account.dto.CreateAccountRequest;
import com.example.realtime.account.exception.AccountNotFoundException;
import com.example.realtime.account.exception.DuplicateAccountNumberException;
import com.example.realtime.account.repository.AccountRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
public class AccountService {

    private static final String ACCOUNT_NUMBER_UNIQUE_CONSTRAINT = "uk_account_account_number";

    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        String accountNumber = normalizeAccountNumber(request.accountNumber());
        Account account = Account.create(accountNumber, request.initialBalance());

        if (accountRepository.existsByAccountNumber(accountNumber)) {
            throw new DuplicateAccountNumberException();
        }

        try {
            Account savedAccount = accountRepository.saveAndFlush(account);
            return AccountResponse.from(savedAccount);
        } catch (DataIntegrityViolationException exception) {
            if (isAccountNumberUniqueConstraintViolation(exception)) {
                throw new DuplicateAccountNumberException(exception);
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(Long accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(AccountNotFoundException::new);

        return AccountResponse.from(account);
    }

    private String normalizeAccountNumber(String accountNumber) {
        return accountNumber == null ? null : accountNumber.strip();
    }

    private boolean isAccountNumberUniqueConstraintViolation(Throwable exception) {
        Throwable cause = exception;

        while (cause != null) {
            if (cause instanceof ConstraintViolationException constraintViolation
                    && ACCOUNT_NUMBER_UNIQUE_CONSTRAINT.equals(constraintViolation.getConstraintName())) {
                return true;
            }
            cause = cause.getCause();
        }

        return false;
    }
}
