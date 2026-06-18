package com.payflow.payment;

import com.payflow.account.Account;
import com.payflow.account.AccountNotFoundException;
import com.payflow.account.AccountRepository;
import com.payflow.account.AccountStatus;
import com.payflow.account.AccountType;
import com.payflow.idempotency.IdempotencyConflictException;
import com.payflow.idempotency.IdempotencyRecord;
import com.payflow.idempotency.IdempotencyService;
import com.payflow.idempotency.MissingIdempotencyKeyException;
import com.payflow.ledger.LedgerService;
import com.payflow.payment.event.PaymentEventPublisher;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private static final String IDEMPOTENCY_KEY = "payment-create-key";
    private static final String REQUEST_HASH = "request-hash";

    private AccountRepository accountRepository;
    private PaymentRepository paymentRepository;
    private LedgerService ledgerService;
    private IdempotencyService idempotencyService;
    private PaymentEventPublisher paymentEventPublisher;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        ledgerService = mock(LedgerService.class);
        idempotencyService = mock(IdempotencyService.class);
        paymentEventPublisher = mock(PaymentEventPublisher.class);
        paymentService = new PaymentService(
                accountRepository,
                paymentRepository,
                ledgerService,
                idempotencyService,
                paymentEventPublisher
        );
    }

    @Test
    void createPaymentPersistsInitiatedPayment() {
        UUID payerAccountId = UUID.randomUUID();
        UUID merchantAccountId = UUID.randomUUID();
        Account payer = account(payerAccountId, "Payer", AccountType.CUSTOMER);
        Account merchant = account(merchantAccountId, "Merchant", AccountType.MERCHANT);
        PaymentRequest request = new PaymentRequest(payerAccountId, merchantAccountId, new BigDecimal("1000.00"));

        when(idempotencyService.hashPaymentRequest(request, "INR")).thenReturn(REQUEST_HASH);
        when(idempotencyService.findByKey(IDEMPOTENCY_KEY)).thenReturn(Optional.empty());
        when(accountRepository.findById(payerAccountId)).thenReturn(Optional.of(payer));
        when(accountRepository.findById(merchantAccountId)).thenReturn(Optional.of(merchant));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentCreationResult result = paymentService.createPayment(IDEMPOTENCY_KEY, request);
        PaymentResponse response = result.payment();

        assertThat(result.replayed()).isFalse();
        assertThat(response.paymentReference()).startsWith("PAY-");
        assertThat(response.payerAccountId()).isEqualTo(payerAccountId);
        assertThat(response.merchantAccountId()).isEqualTo(merchantAccountId);
        assertThat(response.amount()).isEqualByComparingTo("1000.00");
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.status()).isEqualTo(PaymentStatus.INITIATED);
        verify(paymentRepository).save(any(Payment.class));
        verify(idempotencyService).save(eq(IDEMPOTENCY_KEY), eq(REQUEST_HASH), any(Payment.class));
    }

    @Test
    void createPaymentFailsWhenIdempotencyKeyIsMissing() {
        PaymentRequest request = new PaymentRequest(UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("1000.00"));

        assertThatThrownBy(() -> paymentService.createPayment(null, request))
                .isInstanceOf(MissingIdempotencyKeyException.class)
                .hasMessageContaining("Idempotency-Key");
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void createPaymentReplaysExistingPaymentForSameKeyAndPayload() {
        UUID payerAccountId = UUID.randomUUID();
        UUID merchantAccountId = UUID.randomUUID();
        PaymentRequest request = new PaymentRequest(payerAccountId, merchantAccountId, new BigDecimal("1000.00"));
        Payment existingPayment = payment(
                payerAccountId,
                merchantAccountId,
                "PAY-EXISTING-001",
                new BigDecimal("1000.00")
        );

        when(idempotencyService.hashPaymentRequest(request, "INR")).thenReturn(REQUEST_HASH);
        when(idempotencyService.findByKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(new IdempotencyRecord(IDEMPOTENCY_KEY, REQUEST_HASH, existingPayment)));

        PaymentCreationResult result = paymentService.createPayment(IDEMPOTENCY_KEY, request);

        assertThat(result.replayed()).isTrue();
        assertThat(result.payment().paymentId()).isEqualTo(existingPayment.getId());
        assertThat(result.payment().paymentReference()).isEqualTo("PAY-EXISTING-001");
        verify(paymentRepository, never()).save(any(Payment.class));
        verify(idempotencyService, never()).save(any(), any(), any(Payment.class));
    }

    @Test
    void createPaymentFailsWhenSameKeyHasDifferentAmount() {
        UUID payerAccountId = UUID.randomUUID();
        UUID merchantAccountId = UUID.randomUUID();
        PaymentRequest request = new PaymentRequest(payerAccountId, merchantAccountId, new BigDecimal("2000.00"));
        Payment existingPayment = payment(
                payerAccountId,
                merchantAccountId,
                "PAY-EXISTING-001",
                new BigDecimal("1000.00")
        );

        when(idempotencyService.hashPaymentRequest(request, "INR")).thenReturn("different-request-hash");
        when(idempotencyService.findByKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(new IdempotencyRecord(IDEMPOTENCY_KEY, REQUEST_HASH, existingPayment)));

        assertThatThrownBy(() -> paymentService.createPayment(IDEMPOTENCY_KEY, request))
                .isInstanceOf(IdempotencyConflictException.class)
                .hasMessageContaining("different request payload");
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void createPaymentFailsWhenSameKeyHasDifferentMerchant() {
        UUID payerAccountId = UUID.randomUUID();
        UUID originalMerchantId = UUID.randomUUID();
        UUID changedMerchantId = UUID.randomUUID();
        PaymentRequest request = new PaymentRequest(payerAccountId, changedMerchantId, new BigDecimal("1000.00"));
        Payment existingPayment = payment(
                payerAccountId,
                originalMerchantId,
                "PAY-EXISTING-001",
                new BigDecimal("1000.00")
        );

        when(idempotencyService.hashPaymentRequest(request, "INR")).thenReturn("different-request-hash");
        when(idempotencyService.findByKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(new IdempotencyRecord(IDEMPOTENCY_KEY, REQUEST_HASH, existingPayment)));

        assertThatThrownBy(() -> paymentService.createPayment(IDEMPOTENCY_KEY, request))
                .isInstanceOf(IdempotencyConflictException.class)
                .hasMessageContaining("different request payload");
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void createPaymentFailsWhenPayerAccountMissing() {
        UUID payerAccountId = UUID.randomUUID();
        UUID merchantAccountId = UUID.randomUUID();
        PaymentRequest request = new PaymentRequest(payerAccountId, merchantAccountId, new BigDecimal("1000.00"));

        when(idempotencyService.hashPaymentRequest(request, "INR")).thenReturn(REQUEST_HASH);
        when(idempotencyService.findByKey(IDEMPOTENCY_KEY)).thenReturn(Optional.empty());
        when(accountRepository.findById(payerAccountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.createPayment(IDEMPOTENCY_KEY, request))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessageContaining(payerAccountId.toString());
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void createPaymentFailsWhenMerchantAccountMissing() {
        UUID payerAccountId = UUID.randomUUID();
        UUID merchantAccountId = UUID.randomUUID();
        Account payer = account(payerAccountId, "Payer", AccountType.CUSTOMER);
        PaymentRequest request = new PaymentRequest(payerAccountId, merchantAccountId, new BigDecimal("1000.00"));

        when(idempotencyService.hashPaymentRequest(request, "INR")).thenReturn(REQUEST_HASH);
        when(idempotencyService.findByKey(IDEMPOTENCY_KEY)).thenReturn(Optional.empty());
        when(accountRepository.findById(payerAccountId)).thenReturn(Optional.of(payer));
        when(accountRepository.findById(merchantAccountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.createPayment(IDEMPOTENCY_KEY, request))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessageContaining(merchantAccountId.toString());
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void createPaymentFailsWhenPayerAndMerchantAreSameAccount() {
        UUID accountId = UUID.randomUUID();
        PaymentRequest request = new PaymentRequest(accountId, accountId, new BigDecimal("1000.00"));

        when(idempotencyService.hashPaymentRequest(request, "INR")).thenReturn(REQUEST_HASH);
        when(idempotencyService.findByKey(IDEMPOTENCY_KEY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.createPayment(IDEMPOTENCY_KEY, request))
                .isInstanceOf(InvalidPaymentException.class)
                .hasMessageContaining("must be different");
        verify(accountRepository, never()).findById(any(UUID.class));
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void paymentRequestRequiresPositiveAmount() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        PaymentRequest request = new PaymentRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ZERO);

        assertThat(validator.validate(request))
                .anySatisfy(violation -> assertThat(violation.getPropertyPath().toString()).isEqualTo("amount"));
    }

    private Account account(UUID id, String ownerName, AccountType accountType) {
        Account account = new Account(ownerName, accountType, AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    private Payment payment(UUID payerAccountId, UUID merchantAccountId, String reference, BigDecimal amount) {
        Account payer = account(payerAccountId, "Payer", AccountType.CUSTOMER);
        Account merchant = account(merchantAccountId, "Merchant", AccountType.MERCHANT);
        Payment payment = new Payment(reference, payer, merchant, amount, "INR", PaymentStatus.INITIATED);
        ReflectionTestUtils.setField(payment, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(payment, "createdAt", java.time.Instant.now());
        ReflectionTestUtils.setField(payment, "updatedAt", java.time.Instant.now());
        return payment;
    }
}
