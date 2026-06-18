package com.payflow.payment;

import com.payflow.account.Account;
import com.payflow.account.AccountNotFoundException;
import com.payflow.account.AccountRepository;
import com.payflow.account.AccountStatus;
import com.payflow.account.AccountType;
import com.payflow.ledger.LedgerService;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private AccountRepository accountRepository;
    private PaymentRepository paymentRepository;
    private LedgerService ledgerService;
    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        ledgerService = mock(LedgerService.class);
        paymentService = new PaymentService(accountRepository, paymentRepository, ledgerService);
    }

    @Test
    void createPaymentPersistsInitiatedPayment() {
        UUID payerAccountId = UUID.randomUUID();
        UUID merchantAccountId = UUID.randomUUID();
        Account payer = account(payerAccountId, "Payer", AccountType.CUSTOMER);
        Account merchant = account(merchantAccountId, "Merchant", AccountType.MERCHANT);
        PaymentRequest request = new PaymentRequest(payerAccountId, merchantAccountId, new BigDecimal("1000.00"));

        when(accountRepository.findById(payerAccountId)).thenReturn(Optional.of(payer));
        when(accountRepository.findById(merchantAccountId)).thenReturn(Optional.of(merchant));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PaymentResponse response = paymentService.createPayment(request);

        assertThat(response.paymentReference()).startsWith("PAY-");
        assertThat(response.payerAccountId()).isEqualTo(payerAccountId);
        assertThat(response.merchantAccountId()).isEqualTo(merchantAccountId);
        assertThat(response.amount()).isEqualByComparingTo("1000.00");
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.status()).isEqualTo(PaymentStatus.INITIATED);
        verify(paymentRepository).save(any(Payment.class));
    }

    @Test
    void createPaymentFailsWhenPayerAccountMissing() {
        UUID payerAccountId = UUID.randomUUID();
        UUID merchantAccountId = UUID.randomUUID();
        PaymentRequest request = new PaymentRequest(payerAccountId, merchantAccountId, new BigDecimal("1000.00"));

        when(accountRepository.findById(payerAccountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.createPayment(request))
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

        when(accountRepository.findById(payerAccountId)).thenReturn(Optional.of(payer));
        when(accountRepository.findById(merchantAccountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.createPayment(request))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessageContaining(merchantAccountId.toString());
        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void createPaymentFailsWhenPayerAndMerchantAreSameAccount() {
        UUID accountId = UUID.randomUUID();
        PaymentRequest request = new PaymentRequest(accountId, accountId, new BigDecimal("1000.00"));

        assertThatThrownBy(() -> paymentService.createPayment(request))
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
}
