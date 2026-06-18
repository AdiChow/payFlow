package com.payflow.ledger;

import com.payflow.payment.InvalidPaymentStateException;
import com.payflow.payment.Payment;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;

    public LedgerService(LedgerEntryRepository ledgerEntryRepository) {
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    public List<LedgerEntry> postPaymentLedgerEntries(Payment payment) {
        List<LedgerEntry> existingEntries = ledgerEntryRepository.findByPaymentId(payment.getId());
        if (!existingEntries.isEmpty()) {
            throw new InvalidPaymentStateException("Ledger entries already exist for payment: " + payment.getId());
        }

        LedgerEntry debit = new LedgerEntry(
                payment,
                payment.getPayerAccount(),
                LedgerEntryType.DEBIT,
                payment.getAmount(),
                payment.getCurrency()
        );
        LedgerEntry credit = new LedgerEntry(
                payment,
                payment.getMerchantAccount(),
                LedgerEntryType.CREDIT,
                payment.getAmount(),
                payment.getCurrency()
        );

        List<LedgerEntry> entries = List.of(debit, credit);
        validateBalancedEntries(entries);

        return ledgerEntryRepository.saveAll(entries);
    }

    public void validateBalancedEntries(List<LedgerEntry> entries) {
        BigDecimal totalDebits = total(entries, LedgerEntryType.DEBIT);
        BigDecimal totalCredits = total(entries, LedgerEntryType.CREDIT);

        if (totalDebits.compareTo(totalCredits) != 0) {
            throw new LedgerImbalanceException("Ledger entries are not balanced");
        }
    }

    private BigDecimal total(List<LedgerEntry> entries, LedgerEntryType entryType) {
        return entries.stream()
                .filter(entry -> entry.getEntryType() == entryType)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
