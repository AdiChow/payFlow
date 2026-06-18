package com.payflow.account;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountServiceTest {

    private AccountRepository accountRepository;
    private AccountService accountService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        accountService = new AccountService(accountRepository);
    }

    @Test
    void createAccountDefaultsToActiveStatus() {
        AccountCreateRequest request = new AccountCreateRequest("Local Customer", AccountType.CUSTOMER);

        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> {
            Account account = invocation.getArgument(0);
            setPersistedFields(account, UUID.randomUUID());
            return account;
        });

        AccountResponse response = accountService.createAccount(request);

        assertThat(response.id()).isNotNull();
        assertThat(response.ownerName()).isEqualTo("Local Customer");
        assertThat(response.accountType()).isEqualTo(AccountType.CUSTOMER);
        assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(response.createdAt()).isNotNull();
        assertThat(response.updatedAt()).isNotNull();
    }

    @Test
    void invalidAccountTypeFailsValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        AccountCreateRequest request = new AccountCreateRequest("Local Customer", null);

        assertThat(validator.validate(request))
                .anySatisfy(violation -> assertThat(violation.getPropertyPath().toString()).isEqualTo("accountType"));
    }

    @Test
    void getAccountByIdReturnsAccount() {
        UUID accountId = UUID.randomUUID();
        Account account = new Account("Local Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE);
        setPersistedFields(account, accountId);

        when(accountRepository.findById(accountId)).thenReturn(Optional.of(account));

        AccountResponse response = accountService.getAccountById(accountId);

        assertThat(response.id()).isEqualTo(accountId);
        assertThat(response.ownerName()).isEqualTo("Local Merchant");
        assertThat(response.accountType()).isEqualTo(AccountType.MERCHANT);
    }

    @Test
    void getAccountByIdThrowsWhenAccountMissing() {
        UUID accountId = UUID.randomUUID();
        when(accountRepository.findById(accountId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.getAccountById(accountId))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessageContaining(accountId.toString());
    }

    @Test
    void getAllAccountsReturnsMappedAccounts() {
        Account customer = new Account("Customer", AccountType.CUSTOMER, AccountStatus.ACTIVE);
        Account merchant = new Account("Merchant", AccountType.MERCHANT, AccountStatus.ACTIVE);
        setPersistedFields(customer, UUID.randomUUID());
        setPersistedFields(merchant, UUID.randomUUID());
        when(accountRepository.findAll()).thenReturn(List.of(customer, merchant));

        List<AccountResponse> responses = accountService.getAllAccounts();

        assertThat(responses)
                .extracting(AccountResponse::accountType)
                .containsExactly(AccountType.CUSTOMER, AccountType.MERCHANT);
    }

    private void setPersistedFields(Account account, UUID id) {
        Instant now = Instant.now();
        ReflectionTestUtils.setField(account, "id", id);
        ReflectionTestUtils.setField(account, "createdAt", now);
        ReflectionTestUtils.setField(account, "updatedAt", now);
    }
}
