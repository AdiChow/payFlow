package com.payflow.payment;

import com.payflow.account.Account;
import com.payflow.account.AccountNotFoundException;
import com.payflow.account.AccountRepository;
import com.payflow.ledger.LedgerService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentService {

    private static final String DEFAULT_CURRENCY = "INR";
    private static final String PAYMENT_REFERENCE_PREFIX = "PAY-";

    private final AccountRepository accountRepository;
    private final PaymentRepository paymentRepository;
    private final LedgerService ledgerService;

    public PaymentService(
            AccountRepository accountRepository,
            PaymentRepository paymentRepository,
            LedgerService ledgerService
    ) {
        this.accountRepository = accountRepository;
        this.paymentRepository = paymentRepository;
        this.ledgerService = ledgerService;
    }

    @Transactional
    public PaymentResponse createPayment(PaymentRequest request) {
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

        return toResponse(paymentRepository.save(payment));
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
}
