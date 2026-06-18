package com.payflow.idempotency;

public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String idempotencyKey) {
        super("Idempotency-Key already exists for a different request payload: " + idempotencyKey);
    }
}
