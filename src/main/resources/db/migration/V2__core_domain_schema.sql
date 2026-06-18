CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    owner_name VARCHAR(255) NOT NULL,
    account_type VARCHAR(50) NOT NULL,
    status VARCHAR(50) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_accounts_account_type CHECK (account_type IN ('CUSTOMER', 'MERCHANT', 'PLATFORM')),
    CONSTRAINT chk_accounts_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'BLOCKED'))
);

CREATE TABLE payments (
    id UUID PRIMARY KEY,
    payment_reference VARCHAR(100) NOT NULL,
    payer_account_id UUID NOT NULL,
    merchant_account_id UUID NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(50) NOT NULL,
    failure_reason VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_payments_payment_reference UNIQUE (payment_reference),
    CONSTRAINT fk_payments_payer_account FOREIGN KEY (payer_account_id) REFERENCES accounts(id),
    CONSTRAINT fk_payments_merchant_account FOREIGN KEY (merchant_account_id) REFERENCES accounts(id),
    CONSTRAINT chk_payments_status CHECK (status IN ('INITIATED', 'PROCESSING', 'SUCCESS', 'FAILED')),
    CONSTRAINT chk_payments_amount_positive CHECK (amount > 0)
);

CREATE TABLE ledger_entries (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL,
    account_id UUID NOT NULL,
    entry_type VARCHAR(50) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_ledger_entries_payment FOREIGN KEY (payment_id) REFERENCES payments(id),
    CONSTRAINT fk_ledger_entries_account FOREIGN KEY (account_id) REFERENCES accounts(id),
    CONSTRAINT chk_ledger_entries_entry_type CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    CONSTRAINT chk_ledger_entries_amount_positive CHECK (amount > 0)
);

CREATE INDEX idx_payments_payment_reference ON payments(payment_reference);
CREATE INDEX idx_payments_payer_account_id ON payments(payer_account_id);
CREATE INDEX idx_payments_merchant_account_id ON payments(merchant_account_id);
CREATE INDEX idx_payments_status ON payments(status);
CREATE INDEX idx_ledger_entries_payment_id ON ledger_entries(payment_id);
CREATE INDEX idx_ledger_entries_account_id ON ledger_entries(account_id);
CREATE INDEX idx_accounts_account_type ON accounts(account_type);
CREATE INDEX idx_accounts_status ON accounts(status);
