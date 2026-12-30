ALTER TABLE ledger_transactions
    ADD COLUMN fee BIGINT NOT NULL DEFAULT 0,
    DROP CONSTRAINT chk_ledger_transactions_type,
    ADD CONSTRAINT chk_ledger_transactions_type CHECK (posting_type IN (
        'TRANSFER', 'TOPUP_CREDIT', 'WITHDRAW_HOLD', 'WITHDRAW_RELEASE', 'WITHDRAW_SETTLE')),
    ADD CONSTRAINT chk_ledger_transactions_fee CHECK (
        fee = 0 OR (fee > 0 AND posting_type IN ('WITHDRAW_HOLD', 'WITHDRAW_RELEASE', 'WITHDRAW_SETTLE')));
