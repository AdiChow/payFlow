package com.payflow.payment.event;

public interface PaymentEventPublisher {

    void publishPaymentSucceeded(PaymentSucceededEvent event);
}
