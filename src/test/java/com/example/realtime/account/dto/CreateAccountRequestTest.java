package com.example.realtime.account.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CreateAccountRequestTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        validatorFactory.close();
    }

    @Test
    void validRequestHasNoViolation() {
        CreateAccountRequest request = new CreateAccountRequest(
                "110-123-456789",
                new BigDecimal("100000.00")
        );

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void blankAccountNumberIsRejected() {
        CreateAccountRequest request = new CreateAccountRequest("   ", BigDecimal.ZERO);

        assertViolation(request, "accountNumber", "계좌번호는 필수입니다.");
    }

    @Test
    void accountNumberLongerThanFiftyCharactersIsRejected() {
        CreateAccountRequest request = new CreateAccountRequest("a".repeat(51), BigDecimal.ZERO);

        assertViolation(request, "accountNumber", "계좌번호는 50자 이하여야 합니다.");
    }

    @Test
    void nullInitialBalanceIsRejected() {
        CreateAccountRequest request = new CreateAccountRequest("account-001", null);

        assertViolation(request, "initialBalance", "초기 잔액은 필수입니다.");
    }

    @Test
    void negativeInitialBalanceIsRejected() {
        CreateAccountRequest request = new CreateAccountRequest(
                "account-001",
                new BigDecimal("-0.01")
        );

        assertViolation(request, "initialBalance", "초기 잔액은 0 이상이어야 합니다.");
    }

    @Test
    void initialBalanceWithMoreThanTwoFractionDigitsIsRejected() {
        CreateAccountRequest request = new CreateAccountRequest(
                "account-001",
                new BigDecimal("100.001")
        );

        assertViolation(
                request,
                "initialBalance",
                "초기 잔액은 정수부 최대 17자리, 소수부 최대 2자리여야 합니다."
        );
    }

    @Test
    void initialBalanceWithMoreThanSeventeenIntegerDigitsIsRejected() {
        CreateAccountRequest request = new CreateAccountRequest(
                "account-001",
                new BigDecimal("100000000000000000.00")
        );

        assertViolation(
                request,
                "initialBalance",
                "초기 잔액은 정수부 최대 17자리, 소수부 최대 2자리여야 합니다."
        );
    }

    private static void assertViolation(
            CreateAccountRequest request,
            String property,
            String message
    ) {
        Set<ConstraintViolation<CreateAccountRequest>> violations = validator.validate(request);

        assertThat(violations)
                .anySatisfy(violation -> {
                    assertThat(violation.getPropertyPath().toString()).isEqualTo(property);
                    assertThat(violation.getMessage()).isEqualTo(message);
                });
    }
}
