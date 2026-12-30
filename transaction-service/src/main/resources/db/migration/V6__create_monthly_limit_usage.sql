CREATE TABLE monthly_limit_usage (
    user_id     UUID   NOT NULL,
    -- Ngày đầu tháng.
    usage_month DATE   NOT NULL,
    used_amount BIGINT NOT NULL,
    PRIMARY KEY (user_id, usage_month),
    CONSTRAINT chk_monthly_limit_usage_month CHECK (extract(DAY FROM usage_month) = 1),
    CONSTRAINT chk_monthly_limit_usage_amount CHECK (used_amount >= 0)
);

-- Số đã dùng từ trước cũng phải tính, và được trả lại nếu giao dịch đang xử lý thất bại.
INSERT INTO monthly_limit_usage (user_id, usage_month, used_amount)
SELECT user_id, date_trunc('month', usage_date)::DATE, sum(used_amount) FROM limit_usage GROUP BY 1, 2;
