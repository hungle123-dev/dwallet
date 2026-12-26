CREATE TABLE limit_usage (
    user_id     UUID   NOT NULL,
    usage_date  DATE   NOT NULL,
    used_amount BIGINT NOT NULL,

    PRIMARY KEY (user_id, usage_date),
    CONSTRAINT chk_limit_usage_amount CHECK (used_amount >= 0)
);
