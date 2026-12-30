-- Mỗi user chỉ có một mã còn hiệu lực. Dùng xong thì xóa.
CREATE TABLE face_checks (
    user_id    UUID        PRIMARY KEY REFERENCES users (id),
    -- HMAC-SHA256
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

-- Mỗi user chỉ có một hồ sơ đã duyệt; cũng dùng để tìm khuôn mặt của user.
CREATE UNIQUE INDEX uq_kyc_submissions_verified ON kyc_submissions (user_id) WHERE status = 'VERIFIED';
