CREATE TABLE transaction_pins (
    user_id         UUID         PRIMARY KEY REFERENCES users (id),
    pin_hash        VARCHAR(100) NOT NULL,
    failed_attempts INTEGER      NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
