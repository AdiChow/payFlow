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
