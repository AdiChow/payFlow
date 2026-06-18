package com.payflow.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        String paymentReference,
        UUID payerAccountId,
        UUID merchantAccountId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        Instant createdAt
) {
}
