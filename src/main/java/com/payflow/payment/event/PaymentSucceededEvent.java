package com.payflow.payment.event;

import com.payflow.payment.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentSucceededEvent(
        UUID eventId,
        String eventType,
        UUID paymentId,
        String paymentReference,
        UUID payerAccountId,
        UUID merchantAccountId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        Instant occurredAt
) {
    public static final String TYPE = "PAYMENT_SUCCEEDED";
}
