-- Job khôi phục chỉ tìm trong những giao dịch chưa xong.
CREATE INDEX idx_transactions_processing ON transactions (updated_at) WHERE status = 'PROCESSING';
