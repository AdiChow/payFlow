package com.payflow.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AccountCreateRequest(
        @NotBlank String ownerName,
        @NotNull AccountType accountType
) {
}
