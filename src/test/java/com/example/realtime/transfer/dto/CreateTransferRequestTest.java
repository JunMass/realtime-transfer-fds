package com.example.realtime.transfer.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CreateTransferRequestTest {

    private static final UUID REQUEST_ID =
            UUID.fromString("6a8f4bd1-4c37-4b45-87fd-0de43e0bc190");

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    private final ObjectMapper objectMapper = new ObjectMapper();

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
        assertThat(validator.validate(request(1L, 2L, new BigDecimal("50000.00"))))
                .isEmpty();
    }

    @Test
    void accountsDifferentValidationPropertyIsNotSerialized() throws Exception {
        CreateTransferRequest request = request(1L, 2L, new BigDecimal("50000.00"));

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsBytes(request));

        assertThat(json.size()).isEqualTo(4);
        assertThat(json.has("accountsDifferent")).isFalse();
    }

    @Test
    void nullRequestIdIsRejected() {
        CreateTransferRequest request = new CreateTransferRequest(
                null,
                1L,
                2L,
                new BigDecimal("50000.00")
        );

        assertViolation(request, "requestId", "요청 ID는 필수입니다.");
    }

    @Test
    void nullSourceAccountIdIsRejected() {
        CreateTransferRequest request = new CreateTransferRequest(
                REQUEST_ID,
                null,
                2L,
                new BigDecimal("50000.00")
        );

        assertViolation(request, "sourceAccountId", "출금 계좌 ID는 필수입니다.");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    void nonPositiveSourceAccountIdIsRejected(long sourceAccountId) {
        assertViolation(
                request(sourceAccountId, 2L, new BigDecimal("50000.00")),
                "sourceAccountId",
                "출금 계좌 ID는 1 이상의 정수여야 합니다."
        );
    }

    @Test
    void nullTargetAccountIdIsRejected() {
        CreateTransferRequest request = new CreateTransferRequest(
                REQUEST_ID,
                1L,
                null,
                new BigDecimal("50000.00")
        );

        assertViolation(request, "targetAccountId", "입금 계좌 ID는 필수입니다.");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    void nonPositiveTargetAccountIdIsRejected(long targetAccountId) {
        assertViolation(
                request(1L, targetAccountId, new BigDecimal("50000.00")),
                "targetAccountId",
                "입금 계좌 ID는 1 이상의 정수여야 합니다."
        );
    }

    @Test
    void sameSourceAndTargetAccountIsRejected() {
        assertViolation(
                request(1L, 1L, new BigDecimal("50000.00")),
                "accountsDifferent",
                "출금 계좌와 입금 계좌는 달라야 합니다."
        );
    }

    @Test
    void nullAmountIsRejected() {
        assertViolation(
                request(1L, 2L, null),
                "amount",
                "이체 금액은 필수입니다."
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "-0.01"})
    void nonPositiveAmountIsRejected(String amount) {
        assertViolation(
                request(1L, 2L, new BigDecimal(amount)),
                "amount",
                "이체 금액은 0보다 커야 합니다."
        );
    }

    @Test
    void amountWithMoreThanTwoFractionDigitsIsRejected() {
        assertViolation(
                request(1L, 2L, new BigDecimal("100.001")),
                "amount",
                "이체 금액은 정수부 최대 17자리, 소수부 최대 2자리여야 합니다."
        );
    }

    @Test
    void amountWithMoreThanSeventeenIntegerDigitsIsRejected() {
        assertViolation(
                request(1L, 2L, new BigDecimal("100000000000000000.00")),
                "amount",
                "이체 금액은 정수부 최대 17자리, 소수부 최대 2자리여야 합니다."
        );
    }

    private CreateTransferRequest request(
            Long sourceAccountId,
            Long targetAccountId,
            BigDecimal amount
    ) {
        return new CreateTransferRequest(
                REQUEST_ID,
                sourceAccountId,
                targetAccountId,
                amount
        );
    }

    private static void assertViolation(
            CreateTransferRequest request,
            String property,
            String message
    ) {
        Set<ConstraintViolation<CreateTransferRequest>> violations = validator.validate(request);

        assertThat(violations)
                .anySatisfy(violation -> {
                    assertThat(violation.getPropertyPath().toString()).isEqualTo(property);
                    assertThat(violation.getMessage()).isEqualTo(message);
                });
    }
}
