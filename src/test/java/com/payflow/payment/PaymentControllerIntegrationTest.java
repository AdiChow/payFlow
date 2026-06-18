package com.payflow.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payflow.account.Account;
import com.payflow.account.AccountRepository;
import com.payflow.account.AccountStatus;
import com.payflow.account.AccountType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PaymentControllerIntegrationTest {

    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Test
    void postPaymentsReturnsCreatedPayment() throws Exception {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));
        PaymentRequest request = new PaymentRequest(payer.getId(), merchant.getId(), new BigDecimal("1000.00"));

        String responseBody = mockMvc.perform(post("/api/payments")
                        .header(IDEMPOTENCY_HEADER, "payment-create-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentId").exists())
                .andExpect(jsonPath("$.paymentReference").exists())
                .andExpect(jsonPath("$.payerAccountId").value(payer.getId().toString()))
                .andExpect(jsonPath("$.merchantAccountId").value(merchant.getId().toString()))
                .andExpect(jsonPath("$.amount").value(1000.00))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode response = objectMapper.readTree(responseBody);
        UUID paymentId = UUID.fromString(response.get("paymentId").asText());
        assertThat(paymentRepository.findById(paymentId)).isPresent();
    }

    @Test
    void postPaymentsRequiresIdempotencyKey() throws Exception {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));
        PaymentRequest request = new PaymentRequest(payer.getId(), merchant.getId(), new BigDecimal("1000.00"));

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Idempotency-Key header is required"));
    }

    @Test
    void repeatSamePaymentRequestWithSameIdempotencyKeyReturnsOriginalPayment() throws Exception {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));
        PaymentRequest request = new PaymentRequest(payer.getId(), merchant.getId(), new BigDecimal("1000.00"));

        String firstResponseBody = mockMvc.perform(post("/api/payments")
                        .header(IDEMPOTENCY_HEADER, "payment-create-replay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        long paymentCountAfterFirstRequest = paymentRepository.count();

        String secondResponseBody = mockMvc.perform(post("/api/payments")
                        .header(IDEMPOTENCY_HEADER, "payment-create-replay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode firstResponse = objectMapper.readTree(firstResponseBody);
        JsonNode secondResponse = objectMapper.readTree(secondResponseBody);

        assertThat(secondResponse.get("paymentId").asText()).isEqualTo(firstResponse.get("paymentId").asText());
        assertThat(secondResponse.get("paymentReference").asText())
                .isEqualTo(firstResponse.get("paymentReference").asText());
        assertThat(paymentRepository.count()).isEqualTo(paymentCountAfterFirstRequest);
    }

    @Test
    void repeatSameIdempotencyKeyWithChangedAmountReturnsConflict() throws Exception {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));
        PaymentRequest firstRequest = new PaymentRequest(payer.getId(), merchant.getId(), new BigDecimal("1000.00"));
        PaymentRequest changedRequest = new PaymentRequest(payer.getId(), merchant.getId(), new BigDecimal("2000.00"));

        mockMvc.perform(post("/api/payments")
                        .header(IDEMPOTENCY_HEADER, "payment-create-conflict")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstRequest)))
                .andExpect(status().isCreated());

        long paymentCountAfterFirstRequest = paymentRepository.count();

        mockMvc.perform(post("/api/payments")
                        .header(IDEMPOTENCY_HEADER, "payment-create-conflict")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changedRequest)))
                .andExpect(status().isConflict());

        assertThat(paymentRepository.count()).isEqualTo(paymentCountAfterFirstRequest);
    }

    @Test
    void getPaymentReturnsPersistedPayment() throws Exception {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));
        Payment payment = paymentRepository.saveAndFlush(new Payment(
                "PAY-GET-001",
                payer,
                merchant,
                new BigDecimal("750.00"),
                "INR",
                PaymentStatus.INITIATED
        ));

        mockMvc.perform(get("/api/payments/{id}", payment.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value(payment.getId().toString()))
                .andExpect(jsonPath("$.paymentReference").value("PAY-GET-001"))
                .andExpect(jsonPath("$.payerAccountId").value(payer.getId().toString()))
                .andExpect(jsonPath("$.merchantAccountId").value(merchant.getId().toString()))
                .andExpect(jsonPath("$.amount").value(750.00))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.status").value("INITIATED"));
    }

    @Test
    void postPaymentsRejectsInvalidAmount() throws Exception {
        Account payer = accountRepository.save(new Account("Payer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        Account merchant = accountRepository.save(new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));

        mockMvc.perform(post("/api/payments")
                        .header(IDEMPOTENCY_HEADER, "payment-create-invalid-amount")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "payerAccountId", payer.getId(),
                                "merchantAccountId", merchant.getId(),
                                "amount", BigDecimal.ZERO
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"));
    }
}
