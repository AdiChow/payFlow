CREATE TABLE idempotency_keys (
    id UUID PRIMARY KEY,
    idempotency_key VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    payment_id UUID NOT NULL REFERENCES payments(id),
    created_at TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX idx_idempotency_keys_key ON idempotency_keys(idempotency_key);
CREATE INDEX idx_idempotency_keys_payment_id ON idempotency_keys(payment_id);
CREATE INDEX idx_idempotency_keys_created_at ON idempotency_keys(created_at);
