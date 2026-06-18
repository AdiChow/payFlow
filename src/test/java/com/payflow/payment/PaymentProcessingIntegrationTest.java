package com.payflow.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payflow.account.AccountCreateRequest;
import com.payflow.account.AccountType;
import com.payflow.ledger.LedgerEntry;
import com.payflow.ledger.LedgerEntryRepository;
import com.payflow.ledger.LedgerEntryType;
import com.payflow.payment.event.PaymentEventPublisher;
import com.payflow.payment.event.PaymentSucceededEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PaymentProcessingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @MockBean
    private PaymentEventPublisher paymentEventPublisher;

    @Test
    void processPaymentCreatesBalancedLedgerEntriesAndReturnsSuccess() throws Exception {
        UUID payerAccountId = createAccount("Customer", AccountType.CUSTOMER);
        UUID merchantAccountId = createAccount("Merchant", AccountType.MERCHANT);
        UUID paymentId = createPayment(payerAccountId, merchantAccountId, new BigDecimal("1000.00"));

        mockMvc.perform(post("/api/payments/{paymentId}/process", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value(paymentId.toString()))
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        verify(paymentEventPublisher).publishPaymentSucceeded(any(PaymentSucceededEvent.class));

        List<LedgerEntry> entries = ledgerEntryRepository.findByPaymentId(paymentId);

        assertThat(entries).hasSize(2);
        assertThat(entries)
                .extracting(LedgerEntry::getEntryType)
                .containsExactlyInAnyOrder(LedgerEntryType.DEBIT, LedgerEntryType.CREDIT);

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

        assertThat(debitAmount).isEqualByComparingTo("1000.00");
        assertThat(debitAmount).isEqualByComparingTo(creditAmount);
    }

    @Test
    void processingAlreadySuccessfulPaymentFailsAndDoesNotCreateDuplicateEntries() throws Exception {
        UUID payerAccountId = createAccount("Customer", AccountType.CUSTOMER);
        UUID merchantAccountId = createAccount("Merchant", AccountType.MERCHANT);
        UUID paymentId = createPayment(payerAccountId, merchantAccountId, new BigDecimal("500.00"));

        mockMvc.perform(post("/api/payments/{paymentId}/process", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        mockMvc.perform(post("/api/payments/{paymentId}/process", paymentId))
                .andExpect(status().isBadRequest());

        assertThat(ledgerEntryRepository.findByPaymentId(paymentId)).hasSize(2);
    }

    @Test
    void processingMissingPaymentReturnsNotFound() throws Exception {
        mockMvc.perform(post("/api/payments/{paymentId}/process", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    private UUID createAccount(String ownerName, AccountType accountType) throws Exception {
        String responseBody = mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AccountCreateRequest(ownerName, accountType))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode response = objectMapper.readTree(responseBody);
        return UUID.fromString(response.get("id").asText());
    }

    private UUID createPayment(UUID payerAccountId, UUID merchantAccountId, BigDecimal amount) throws Exception {
        PaymentRequest request = new PaymentRequest(payerAccountId, merchantAccountId, amount);
        String responseBody = mockMvc.perform(post("/api/payments")
                        .header("Idempotency-Key", "process-payment-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode response = objectMapper.readTree(responseBody);
        return UUID.fromString(response.get("paymentId").asText());
    }
}
