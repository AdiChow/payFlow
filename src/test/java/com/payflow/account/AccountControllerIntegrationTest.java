package com.payflow.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccountControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void postAccountReturnsCreatedAccount() throws Exception {
        AccountCreateRequest request = new AccountCreateRequest("Local Customer", AccountType.CUSTOMER);

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.ownerName").value("Local Customer"))
                .andExpect(jsonPath("$.accountType").value("CUSTOMER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.updatedAt").exists());
    }

    @Test
    void getAccountByIdReturnsPersistedAccount() throws Exception {
        Account account = accountRepository.saveAndFlush(
                new Account("Local Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE)
        );

        mockMvc.perform(get("/api/accounts/{id}", account.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(account.getId().toString()))
                .andExpect(jsonPath("$.ownerName").value("Local Merchant"))
                .andExpect(jsonPath("$.accountType").value("MERCHANT"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void getAllAccountsReturnsPersistedAccounts() throws Exception {
        accountRepository.save(new Account("Local Customer", AccountType.CUSTOMER, AccountStatus.ACTIVE));
        accountRepository.saveAndFlush(new Account("Local Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE));

        mockMvc.perform(get("/api/accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").exists())
                .andExpect(jsonPath("$[1].id").exists());
    }

    @Test
    void getAccountByIdReturnsNotFoundWhenMissing() throws Exception {
        mockMvc.perform(get("/api/accounts/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void postAccountRejectsInvalidAccountType() throws Exception {
        String responseBody = """
                {
                  "ownerName": "Local Customer",
                  "accountType": "UNKNOWN"
                }
                """;

        mockMvc.perform(post("/api/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(responseBody))
                .andExpect(status().isBadRequest());
    }
}
