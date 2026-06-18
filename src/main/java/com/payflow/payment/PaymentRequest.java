package com.payflow.payment;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentRequest(
        @NotNull UUID payerAccountId,
        @NotNull UUID merchantAccountId,
        @NotNull @Positive BigDecimal amount
) {
}
