package com.payflow.payment;

public record PaymentCreationResult(
        PaymentResponse payment,
        boolean replayed
) {
}
