CREATE TABLE kyc_submissions (
    id                  UUID         PRIMARY KEY,
    user_id             UUID         NOT NULL REFERENCES users (id),
    full_name           VARCHAR(100) NOT NULL,
    -- AES-256-GCM
    id_number_encrypted BYTEA        NOT NULL,
    -- HMAC-SHA256
    id_number_hash      VARCHAR(64)  NOT NULL,
    face_hash           VARCHAR(64)  NOT NULL,
    status              VARCHAR(10)  NOT NULL,
    reject_reason       VARCHAR(30),
    created_at          TIMESTAMPTZ  NOT NULL,
    reviewed_at         TIMESTAMPTZ,
    CONSTRAINT chk_kyc_submissions_status CHECK (status IN ('PENDING', 'VERIFIED', 'REJECTED')),
    CONSTRAINT chk_kyc_submissions_reason CHECK ((status = 'REJECTED') = (reject_reason IS NOT NULL)),
    CONSTRAINT chk_kyc_submissions_reviewed CHECK ((status = 'PENDING') = (reviewed_at IS NULL))
);

-- Mỗi số CCCD chỉ xác minh được cho một tài khoản.
CREATE UNIQUE INDEX uq_kyc_submissions_id_number ON kyc_submissions (id_number_hash) WHERE status = 'VERIFIED';

-- Mỗi user chỉ có một hồ sơ chờ duyệt.
CREATE UNIQUE INDEX uq_kyc_submissions_pending ON kyc_submissions (user_id) WHERE status = 'PENDING';
