CREATE TABLE transactions (
    id                   UUID         PRIMARY KEY,
    type                 VARCHAR(20)  NOT NULL,
    status               VARCHAR(20)  NOT NULL,
    user_id              UUID         NOT NULL,
    counterparty_user_id UUID         NOT NULL,
    sender_name          VARCHAR(100) NOT NULL,
    counterparty_name    VARCHAR(100) NOT NULL,
    amount               BIGINT       NOT NULL,
    currency             VARCHAR(3)   NOT NULL,
    description          VARCHAR(140),
    idempotency_key      VARCHAR(64),
    request_hash         VARCHAR(64)  NOT NULL,
    failure_code         VARCHAR(50),
    created_at           TIMESTAMPTZ  NOT NULL,
    updated_at           TIMESTAMPTZ  NOT NULL,
    completed_at         TIMESTAMPTZ,

    CONSTRAINT chk_transactions_type CHECK (type IN ('TRANSFER')),
    CONSTRAINT chk_transactions_status CHECK (status IN ('PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_transactions_amount CHECK (amount > 0),
    CONSTRAINT chk_transactions_currency CHECK (currency = 'VND')
);

CREATE UNIQUE INDEX uq_transactions_idempotency ON transactions (user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE TABLE transaction_status_history (
    id             UUID        PRIMARY KEY,
    transaction_id UUID        NOT NULL REFERENCES transactions (id),
    from_status    VARCHAR(20),
    to_status      VARCHAR(20) NOT NULL,
    reason         VARCHAR(255),
    created_at     TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_transaction_status_history ON transaction_status_history (transaction_id, created_at);
