package com.example.realtime.account.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateAccountRequest(
        @NotBlank(message = "계좌번호는 필수입니다.")
        @Size(max = 50, message = "계좌번호는 50자 이하여야 합니다.")
        String accountNumber,

        @NotNull(message = "초기 잔액은 필수입니다.")
        @DecimalMin(value = "0.00", inclusive = true, message = "초기 잔액은 0 이상이어야 합니다.")
        @Digits(
                integer = 17,
                fraction = 2,
                message = "초기 잔액은 정수부 최대 17자리, 소수부 최대 2자리여야 합니다."
        )
        BigDecimal initialBalance
) {
}
