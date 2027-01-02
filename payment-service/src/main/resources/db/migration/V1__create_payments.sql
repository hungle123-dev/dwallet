CREATE TABLE payments (
    id                    UUID         PRIMARY KEY,
    transaction_id        UUID         NOT NULL,
    direction             VARCHAR(10)  NOT NULL,
    provider              VARCHAR(30)  NOT NULL,
    -- Mã phiên, mã tra soát và trang thanh toán do cổng thanh toán cấp, chưa gọi được cổng thì còn trống.
    session_id            VARCHAR(100),
    provider_ref          VARCHAR(100),
    checkout_url          VARCHAR(500),
    amount                BIGINT       NOT NULL,
    currency              VARCHAR(3)   NOT NULL,
    status                VARCHAR(20)  NOT NULL,
    -- Chữ của cổng thanh toán, không biết trước dài bao nhiêu.
    failure_reason        TEXT,
    -- Giờ cổng thanh toán ghi nhận, quyết định giao dịch nằm ở file đối soát của ngày nào.
    provider_completed_at TIMESTAMPTZ,
    opened_at             TIMESTAMPTZ,
    -- Lần tới hỏi cổng thanh toán. Trống là không hỏi nữa.
    next_check_at         TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,

    CONSTRAINT uq_payments_transaction UNIQUE (transaction_id),
    CONSTRAINT uq_payments_session UNIQUE (provider, session_id),
    CONSTRAINT uq_payments_provider_ref UNIQUE (provider, provider_ref),
    CONSTRAINT chk_payments_direction CHECK (direction IN ('PAYIN', 'PAYOUT')),
    CONSTRAINT chk_payments_amount CHECK (amount > 0),
    CONSTRAINT chk_payments_status CHECK (status IN ('CREATED', 'PENDING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT chk_payments_result CHECK ((status IN ('SUCCEEDED', 'FAILED')) = (provider_completed_at IS NOT NULL))
);

CREATE INDEX idx_payments_next_check ON payments (next_check_at) WHERE next_check_at IS NOT NULL;

CREATE TABLE webhook_events (
    id                UUID         PRIMARY KEY,
    provider          VARCHAR(30)  NOT NULL,
    provider_event_id VARCHAR(100) NOT NULL,
    raw_payload       JSONB        NOT NULL,
    received_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- Cổng thanh toán có thể gửi một webhook nhiều lần.
    CONSTRAINT uq_webhook_events_provider_event UNIQUE (provider, provider_event_id)
);
