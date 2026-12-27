package com.example.realtime.transfer.dto;

import com.example.realtime.common.json.StrictJson;
import com.fasterxml.jackson.annotation.JsonIgnore;
import tools.jackson.databind.annotation.JsonDeserialize;
import com.example.realtime.common.json.StrictLongDeserializer;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateTransferRequest(
        @NotNull(message = "요청 ID는 필수입니다.")
        @JsonDeserialize(using = StrictJson.RequestId.class)
        UUID requestId,

        @NotNull(message = "출금 계좌 ID는 필수입니다.")
        @Positive(message = "출금 계좌 ID는 1 이상의 정수여야 합니다.")
        @JsonDeserialize(using = StrictLongDeserializer.class)
        Long sourceAccountId,

        @NotNull(message = "입금 계좌 ID는 필수입니다.")
        @Positive(message = "입금 계좌 ID는 1 이상의 정수여야 합니다.")
        @JsonDeserialize(using = StrictLongDeserializer.class)
        Long targetAccountId,

        @NotNull(message = "이체 금액은 필수입니다.")
        @DecimalMin(
                value = "0.00",
                inclusive = false,
                message = "이체 금액은 0보다 커야 합니다."
        )
        @Digits(
                integer = 17,
                fraction = 2,
                message = "이체 금액은 정수부 최대 17자리, 소수부 최대 2자리여야 합니다."
        )
        @JsonDeserialize(using = StrictJson.Money.class)
        BigDecimal amount
) {

    @JsonIgnore
    @AssertTrue(message = "출금 계좌와 입금 계좌는 달라야 합니다.")
    public boolean isAccountsDifferent() {
        return sourceAccountId == null
                || targetAccountId == null
                || !sourceAccountId.equals(targetAccountId);
    }
}
