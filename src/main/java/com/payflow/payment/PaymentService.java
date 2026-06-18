package com.payflow.payment;

import com.payflow.account.Account;
import com.payflow.account.AccountNotFoundException;
import com.payflow.account.AccountRepository;
import com.payflow.idempotency.IdempotencyConflictException;
import com.payflow.idempotency.IdempotencyRecord;
import com.payflow.idempotency.IdempotencyService;
import com.payflow.idempotency.MissingIdempotencyKeyException;
import com.payflow.ledger.LedgerService;
import com.payflow.payment.event.PaymentEventPublisher;
import com.payflow.payment.event.PaymentSucceededEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class PaymentService {

    private static final String DEFAULT_CURRENCY = "INR";
    private static final String PAYMENT_REFERENCE_PREFIX = "PAY-";

    private final AccountRepository accountRepository;
    private final PaymentRepository paymentRepository;
    private final LedgerService ledgerService;
    private final IdempotencyService idempotencyService;
    private final PaymentEventPublisher paymentEventPublisher;

    public PaymentService(
            AccountRepository accountRepository,
            PaymentRepository paymentRepository,
            LedgerService ledgerService,
            IdempotencyService idempotencyService,
            PaymentEventPublisher paymentEventPublisher
    ) {
        this.accountRepository = accountRepository;
        this.paymentRepository = paymentRepository;
        this.ledgerService = ledgerService;
        this.idempotencyService = idempotencyService;
        this.paymentEventPublisher = paymentEventPublisher;
    }

    @Transactional
    public PaymentCreationResult createPayment(String idempotencyKey, PaymentRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new MissingIdempotencyKeyException();
        }

        String requestHash = idempotencyService.hashPaymentRequest(request, DEFAULT_CURRENCY);
        IdempotencyRecord existingRecord = idempotencyService.findByKey(idempotencyKey).orElse(null);
        if (existingRecord != null) {
            if (!existingRecord.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(idempotencyKey);
            }

            return new PaymentCreationResult(toResponse(existingRecord.getPayment()), true);
        }

        if (request.payerAccountId().equals(request.merchantAccountId())) {
            throw new InvalidPaymentException("Payer and merchant accounts must be different");
        }

        Account payerAccount = accountRepository.findById(request.payerAccountId())
                .orElseThrow(() -> new AccountNotFoundException(request.payerAccountId()));
        Account merchantAccount = accountRepository.findById(request.merchantAccountId())
                .orElseThrow(() -> new AccountNotFoundException(request.merchantAccountId()));

        Payment payment = new Payment(
                generatePaymentReference(),
                payerAccount,
                merchantAccount,
                request.amount(),
                DEFAULT_CURRENCY,
                PaymentStatus.INITIATED
        );

        Payment savedPayment = paymentRepository.save(payment);
        idempotencyService.save(idempotencyKey, requestHash, savedPayment);
        return new PaymentCreationResult(toResponse(savedPayment), false);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));

        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse processPayment(UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));

        if (payment.getStatus() != PaymentStatus.INITIATED) {
            throw new InvalidPaymentStateException(
                    "Only INITIATED payments can be processed. Current status: " + payment.getStatus()
            );
        }

        payment.setStatus(PaymentStatus.PROCESSING);
        ledgerService.postPaymentLedgerEntries(payment);
        payment.setStatus(PaymentStatus.SUCCESS);

        // TODO Phase 7: replace direct Kafka publishing with the Outbox Pattern so payment,
        // ledger, and event persistence commit atomically before asynchronous publication.
        paymentEventPublisher.publishPaymentSucceeded(toPaymentSucceededEvent(payment));

        return toResponse(payment);
    }

    private String generatePaymentReference() {
        return PAYMENT_REFERENCE_PREFIX + UUID.randomUUID();
    }

    private PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getPaymentReference(),
                payment.getPayerAccount().getId(),
                payment.getMerchantAccount().getId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getCreatedAt()
        );
    }

    private PaymentSucceededEvent toPaymentSucceededEvent(Payment payment) {
        return new PaymentSucceededEvent(
                UUID.randomUUID(),
                PaymentSucceededEvent.TYPE,
                payment.getId(),
                payment.getPaymentReference(),
                payment.getPayerAccount().getId(),
                payment.getMerchantAccount().getId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                Instant.now()
        );
    }
}
