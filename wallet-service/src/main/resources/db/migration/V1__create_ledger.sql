CREATE TABLE accounts (
    id           UUID        PRIMARY KEY,
    owner_id     UUID,
    account_type VARCHAR(30) NOT NULL,
    currency     VARCHAR(3)  NOT NULL,
    status       VARCHAR(10) NOT NULL,
    balance      BIGINT      NOT NULL DEFAULT 0,
    last_seq     BIGINT      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_accounts_type CHECK (account_type IN (
        'USER_WALLET', 'SYSTEM_TOPUP_SETTLEMENT', 'SYSTEM_PAYOUT_SETTLEMENT',
        'SYSTEM_WITHDRAW_SUSPENSE', 'SYSTEM_FEE_REVENUE')),
    CONSTRAINT chk_accounts_currency CHECK (currency = 'VND'),
    CONSTRAINT chk_accounts_status CHECK (status IN ('ACTIVE', 'LOCKED')),
    CONSTRAINT chk_accounts_owner CHECK ((account_type = 'USER_WALLET') = (owner_id IS NOT NULL)),
    CONSTRAINT chk_accounts_non_negative CHECK (
        account_type IN ('SYSTEM_TOPUP_SETTLEMENT', 'SYSTEM_PAYOUT_SETTLEMENT') OR balance >= 0)
);

CREATE UNIQUE INDEX uq_accounts_wallet ON accounts (owner_id, currency) WHERE owner_id IS NOT NULL;
CREATE UNIQUE INDEX uq_accounts_system ON accounts (account_type, currency) WHERE owner_id IS NULL;

CREATE TABLE ledger_transactions (
    id           UUID         PRIMARY KEY,
    reference_id UUID         NOT NULL,
    posting_type VARCHAR(20)  NOT NULL,
    currency     VARCHAR(3)   NOT NULL,
    amount       BIGINT       NOT NULL,
    description  VARCHAR(255),
    created_at   TIMESTAMPTZ  NOT NULL,

    CONSTRAINT uq_ledger_transactions_reference UNIQUE (reference_id, posting_type),
    CONSTRAINT chk_ledger_transactions_type CHECK (posting_type IN ('TRANSFER', 'TOPUP_CREDIT')),
    CONSTRAINT chk_ledger_transactions_amount CHECK (amount > 0)
);

CREATE TABLE ledger_entries (
    id             UUID       PRIMARY KEY,
    transaction_id UUID       NOT NULL REFERENCES ledger_transactions (id),
    line_no        INTEGER    NOT NULL,
    account_id     UUID       NOT NULL REFERENCES accounts (id),
    account_seq    BIGINT     NOT NULL,
    direction      VARCHAR(6) NOT NULL,
    amount         BIGINT     NOT NULL,
    balance_after  BIGINT     NOT NULL,

    CONSTRAINT uq_ledger_entries_line UNIQUE (transaction_id, line_no),
    CONSTRAINT uq_ledger_entries_account_seq UNIQUE (account_id, account_seq),
    CONSTRAINT chk_ledger_entries_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT chk_ledger_entries_amount CHECK (amount > 0)
);

-- Bút toán chỉ được thêm, không được sửa hay xóa.
CREATE FUNCTION forbid_ledger_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Table % is append-only', TG_TABLE_NAME USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER ledger_transactions_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON ledger_transactions
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_ledger_change();

CREATE TRIGGER ledger_entries_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON ledger_entries
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_ledger_change();
