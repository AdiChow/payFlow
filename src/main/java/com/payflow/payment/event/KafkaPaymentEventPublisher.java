package com.payflow.payment.event;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KafkaPaymentEventPublisher implements PaymentEventPublisher {

    private final KafkaTemplate<String, PaymentSucceededEvent> kafkaTemplate;
    private final String paymentSucceededTopic;

    public KafkaPaymentEventPublisher(
            KafkaTemplate<String, PaymentSucceededEvent> kafkaTemplate,
            @Value("${payflow.kafka.topics.payment-succeeded}") String paymentSucceededTopic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.paymentSucceededTopic = paymentSucceededTopic;
    }

    @Override
    public void publishPaymentSucceeded(PaymentSucceededEvent event) {
        kafkaTemplate.send(paymentSucceededTopic, event.paymentId().toString(), event).join();
    }
}
