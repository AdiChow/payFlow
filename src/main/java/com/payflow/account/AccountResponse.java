package com.payflow.account;

import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        String ownerName,
        AccountType accountType,
        AccountStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
