package com.payflow.domain;

import com.payflow.account.Account;
import com.payflow.account.AccountRepository;
import com.payflow.account.AccountStatus;
import com.payflow.account.AccountType;
import com.payflow.ledger.LedgerEntry;
import com.payflow.ledger.LedgerEntryRepository;
import com.payflow.ledger.LedgerEntryType;
import com.payflow.payment.Payment;
import com.payflow.payment.PaymentRepository;
import com.payflow.payment.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CoreDomainRepositoryTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Test
    void accountCanBePersisted() {
        Account account = accountRepository.saveAndFlush(
                new Account("Aarav Customer", AccountType.CUSTOMER, AccountStatus.ACTIVE)
        );

        assertThat(account.getId()).isNotNull();
        assertThat(account.getCreatedAt()).isNotNull();
        assertThat(account.getUpdatedAt()).isNotNull();
    }

    @Test
    void paymentCanBePersistedWithPayerAndMerchantAccounts() {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));

        Payment payment = paymentRepository.saveAndFlush(new Payment(
                "PAY-REF-001",
                payer,
                merchant,
                new BigDecimal("1250.00"),
                "INR",
                PaymentStatus.INITIATED
        ));

        assertThat(payment.getId()).isNotNull();
        assertThat(payment.getPayerAccount().getId()).isEqualTo(payer.getId());
        assertThat(payment.getMerchantAccount().getId()).isEqualTo(merchant.getId());
        assertThat(paymentRepository.findByPaymentReference("PAY-REF-001")).isPresent();
    }

    @Test
    void ledgerDebitAndCreditEntriesCanBePersistedForPayment() {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));
        Payment payment = paymentRepository.save(new Payment(
                "PAY-REF-LEDGER-001",
                payer,
                merchant,
                new BigDecimal("500.00"),
                "INR",
                PaymentStatus.SUCCESS
        ));

        LedgerEntry debit = ledgerEntryRepository.save(new LedgerEntry(
                payment,
                payer,
                LedgerEntryType.DEBIT,
                new BigDecimal("500.00"),
                "INR"
        ));
        LedgerEntry credit = ledgerEntryRepository.saveAndFlush(new LedgerEntry(
                payment,
                merchant,
                LedgerEntryType.CREDIT,
                new BigDecimal("500.00"),
                "INR"
        ));

        assertThat(debit.getId()).isNotNull();
        assertThat(credit.getId()).isNotNull();
        assertThat(ledgerEntryRepository.count()).isEqualTo(2);
    }

    @Test
    void paymentReferenceUniquenessIsEnforced() {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));

        paymentRepository.saveAndFlush(new Payment(
                "PAY-REF-DUPLICATE",
                payer,
                merchant,
                new BigDecimal("100.00"),
                "INR",
                PaymentStatus.INITIATED
        ));

        Payment duplicate = new Payment(
                "PAY-REF-DUPLICATE",
                payer,
                merchant,
                new BigDecimal("100.00"),
                "INR",
                PaymentStatus.INITIATED
        );

        assertThatThrownBy(() -> paymentRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
