-- Danh sách giao dịch của người gửi và của người nhận.
CREATE INDEX idx_transactions_user_created ON transactions (user_id, created_at DESC, id DESC);
CREATE INDEX idx_transactions_counterparty_created ON transactions (counterparty_user_id, created_at DESC)
    WHERE counterparty_user_id IS NOT NULL;
