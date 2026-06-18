package com.payflow.payment;

import com.payflow.account.Account;
import com.payflow.account.AccountStatus;
import com.payflow.account.AccountType;
import com.payflow.idempotency.IdempotencyService;
import com.payflow.ledger.LedgerEntry;
import com.payflow.ledger.LedgerImbalanceException;
import com.payflow.ledger.LedgerEntryType;
import com.payflow.ledger.LedgerService;
import com.payflow.payment.event.PaymentEventPublisher;
import com.payflow.payment.event.PaymentSucceededEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentProcessingServiceTest {

    private PaymentRepository paymentRepository;
    private LedgerService ledgerService;
    private PaymentEventPublisher paymentEventPublisher;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        ledgerService = mock(LedgerService.class);
        paymentEventPublisher = mock(PaymentEventPublisher.class);
        paymentService = new PaymentService(
                mock(com.payflow.account.AccountRepository.class),
                paymentRepository,
                ledgerService,
                mock(IdempotencyService.class),
                paymentEventPublisher
        );
    }

    @Test
    void processInitiatedPaymentCreatesBalancedLedgerEntriesAndMarksSuccess() {
        Payment payment = payment(PaymentStatus.INITIATED);
        List<LedgerEntry> entries = ledgerEntries(payment);

        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));
        when(ledgerService.postPaymentLedgerEntries(payment)).thenReturn(entries);

        PaymentResponse response = paymentService.processPayment(payment.getId());

        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(entries).hasSize(2);
        assertThat(entries).filteredOn(entry -> entry.getEntryType() == LedgerEntryType.DEBIT).hasSize(1);
        assertThat(entries).filteredOn(entry -> entry.getEntryType() == LedgerEntryType.CREDIT).hasSize(1);

        BigDecimal debitAmount = entries.stream()
                .filter(entry -> entry.getEntryType() == LedgerEntryType.DEBIT)
                .findFirst()
                .orElseThrow()
                .getAmount();
        BigDecimal creditAmount = entries.stream()
                .filter(entry -> entry.getEntryType() == LedgerEntryType.CREDIT)
                .findFirst()
                .orElseThrow()
                .getAmount();
        assertThat(debitAmount).isEqualByComparingTo(creditAmount);
        verify(ledgerService).postPaymentLedgerEntries(payment);
        verify(paymentEventPublisher).publishPaymentSucceeded(any(PaymentSucceededEvent.class));
    }

    @Test
    void processInitiatedPaymentPublishesPaymentSucceededEventWithPaymentDetails() {
        Payment payment = payment(PaymentStatus.INITIATED);

        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));
        when(ledgerService.postPaymentLedgerEntries(payment)).thenReturn(ledgerEntries(payment));

        paymentService.processPayment(payment.getId());

        var eventCaptor = forClass(PaymentSucceededEvent.class);
        verify(paymentEventPublisher).publishPaymentSucceeded(eventCaptor.capture());

        PaymentSucceededEvent event = eventCaptor.getValue();
        assertThat(event.eventId()).isNotNull();
        assertThat(event.eventType()).isEqualTo(PaymentSucceededEvent.TYPE);
        assertThat(event.paymentId()).isEqualTo(payment.getId());
        assertThat(event.paymentReference()).isEqualTo(payment.getPaymentReference());
        assertThat(event.payerAccountId()).isEqualTo(payment.getPayerAccount().getId());
        assertThat(event.merchantAccountId()).isEqualTo(payment.getMerchantAccount().getId());
        assertThat(event.amount()).isEqualByComparingTo(payment.getAmount());
        assertThat(event.currency()).isEqualTo("INR");
        assertThat(event.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(event.occurredAt()).isNotNull();
    }

    @Test
    void processMissingPaymentThrowsNotFound() {
        UUID paymentId = UUID.randomUUID();
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.processPayment(paymentId))
                .isInstanceOf(PaymentNotFoundException.class)
                .hasMessageContaining(paymentId.toString());
        verify(ledgerService, never()).postPaymentLedgerEntries(any(Payment.class));
        verify(paymentEventPublisher, never()).publishPaymentSucceeded(any(PaymentSucceededEvent.class));
    }

    @Test
    void processSuccessfulPaymentFails() {
        Payment payment = payment(PaymentStatus.SUCCESS);
        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentService.processPayment(payment.getId()))
                .isInstanceOf(InvalidPaymentStateException.class)
                .hasMessageContaining("SUCCESS");
        verify(ledgerService, never()).postPaymentLedgerEntries(any(Payment.class));
        verify(paymentEventPublisher, never()).publishPaymentSucceeded(any(PaymentSucceededEvent.class));
    }

    @Test
    void processFailedPaymentFails() {
        Payment payment = payment(PaymentStatus.FAILED);
        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentService.processPayment(payment.getId()))
                .isInstanceOf(InvalidPaymentStateException.class)
                .hasMessageContaining("FAILED");
        verify(ledgerService, never()).postPaymentLedgerEntries(any(Payment.class));
        verify(paymentEventPublisher, never()).publishPaymentSucceeded(any(PaymentSucceededEvent.class));
    }

    @Test
    void processProcessingPaymentFails() {
        Payment payment = payment(PaymentStatus.PROCESSING);
        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentService.processPayment(payment.getId()))
                .isInstanceOf(InvalidPaymentStateException.class)
                .hasMessageContaining("PROCESSING");
        verify(ledgerService, never()).postPaymentLedgerEntries(any(Payment.class));
        verify(paymentEventPublisher, never()).publishPaymentSucceeded(any(PaymentSucceededEvent.class));
    }

    @Test
    void duplicateProcessingDoesNotCreateDuplicateLedgerEntries() {
        Payment payment = payment(PaymentStatus.SUCCESS);
        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentService.processPayment(payment.getId()))
                .isInstanceOf(InvalidPaymentStateException.class);
        verify(ledgerService, never()).postPaymentLedgerEntries(any(Payment.class));
        verify(paymentEventPublisher, never()).publishPaymentSucceeded(any(PaymentSucceededEvent.class));
    }

    @Test
    void ledgerImbalanceDoesNotPublishEvent() {
        Payment payment = payment(PaymentStatus.INITIATED);

        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));
        when(ledgerService.postPaymentLedgerEntries(payment)).thenThrow(new LedgerImbalanceException("Ledger is imbalanced"));

        assertThatThrownBy(() -> paymentService.processPayment(payment.getId()))
                .isInstanceOf(LedgerImbalanceException.class);

        verify(paymentEventPublisher, never()).publishPaymentSucceeded(any(PaymentSucceededEvent.class));
    }

    private Payment payment(PaymentStatus status) {
        Account payer = account("Payer", AccountType.CUSTOMER);
        Account merchant = account("Merchant", AccountType.MERCHANT);
        Payment payment = new Payment(
                "PAY-" + UUID.randomUUID(),
                payer,
                merchant,
                new BigDecimal("1000.00"),
                "INR",
                status
        );
        ReflectionTestUtils.setField(payment, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(payment, "createdAt", Instant.now());
        ReflectionTestUtils.setField(payment, "updatedAt", Instant.now());
        return payment;
    }

    private Account account(String ownerName, AccountType accountType) {
        Account account = new Account(ownerName, accountType, AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(account, "createdAt", Instant.now());
        ReflectionTestUtils.setField(account, "updatedAt", Instant.now());
        return account;
    }

    private List<LedgerEntry> ledgerEntries(Payment payment) {
        return List.of(
                new LedgerEntry(payment, payment.getPayerAccount(), LedgerEntryType.DEBIT, payment.getAmount(), "INR"),
                new LedgerEntry(payment, payment.getMerchantAccount(), LedgerEntryType.CREDIT, payment.getAmount(), "INR")
        );
    }
}
