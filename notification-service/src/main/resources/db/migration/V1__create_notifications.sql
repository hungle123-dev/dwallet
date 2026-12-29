CREATE TABLE notifications (
    event_id   UUID         NOT NULL,
    recipient  VARCHAR(254) NOT NULL,
    template   VARCHAR(50)  NOT NULL,
    status     VARCHAR(10)  NOT NULL,
    attempts   INTEGER      NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    sent_at    TIMESTAMPTZ,

    -- Mỗi email chỉ gửi một lần, dù event tới nhiều lần.
    PRIMARY KEY (event_id, recipient, template),
    CONSTRAINT chk_notifications_status CHECK (status IN ('PENDING', 'SENT', 'FAILED'))
);

CREATE INDEX idx_notifications_created_at ON notifications (created_at);
