# Database Design

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **DBMS** | PostgreSQL (mỗi service một database logic, có user riêng) |
| **Migration** | Flyway: `src/main/resources/db/migration/V{n}__{mô_tả}.sql` |

---

## 1. Quy ước

| Hạng mục | Quy ước |
|---|---|
| Tên bảng / cột | `snake_case`, bảng dạng số nhiều (`accounts`, `ledger_entries`) |
| Khóa chính | `id UUID` (UUID v7, tăng dần theo thời gian nên chèn vào index hiệu quả) |
| Tiền | `BIGINT` (minor unit) + `currency VARCHAR(3)` (vì sao không `CHAR`: xem §2.1) |
| Thời gian | `TIMESTAMPTZ`, lưu UTC, tên cột `*_at` |
| Enum | `VARCHAR(n)` + `CHECK (col IN (...))`. Không dùng PostgreSQL ENUM vì khó migrate. |
| Audit | `created_at` (bắt buộc), `updated_at` (bảng có cập nhật) |
| Optimistic lock | `version BIGINT` cho bảng có nhiều nơi cùng cập nhật |
| Index | `idx_<bảng>_<cột>`, unique `uq_<bảng>_<cột>`, check `chk_<bảng>_<mô_tả>` |
| Xóa | **Không** xóa cứng dữ liệu tài chính. Dữ liệu khác xóa mềm nếu cần. |
| Quyền | Mỗi service một DB user, chỉ có quyền trên DB của mình. Khi hardening (M5) tách tiếp user chạy migration và user của ứng dụng |

---

## 2. wallet_db

### 2.1 Sơ đồ quan hệ

```mermaid
erDiagram
    accounts ||--o{ ledger_entries : has
    ledger_transactions ||--|{ ledger_entries : contains
    ledger_transactions |o--o| ledger_transactions : reverses

    accounts {
        uuid id PK
        uuid owner_id "null = system"
        varchar account_type
        varchar currency
        varchar status
        bigint balance
        bigint last_seq "số thứ tự bút toán gần nhất"
        timestamptz created_at
    }
    ledger_transactions {
        uuid id PK
        uuid reference_id
        varchar posting_type
        varchar currency
        bigint amount
        bigint fee
        uuid reversal_of FK
        varchar description
        timestamptz created_at
    }
    ledger_entries {
        uuid id PK
        uuid transaction_id FK
        integer line_no
        uuid account_id FK
        bigint account_seq
        varchar direction
        bigint amount
        bigint balance_after
    }
```

> Migration hiện tại chưa có `reversal_of`; cột này được thêm cùng chức năng đảo giao dịch.

**Quyết định thiết kế**

| Quyết định | Lý do |
|---|---|
| Tiền là `BIGINT` (đồng) | Không dùng số thực (ADR-0003) |
| `currency VARCHAR(3)`, không dùng `CHAR(3)` | `CHAR` tự thêm khoảng trắng và không khớp kiểu `String` khi Hibernate validate schema |
| `ledger_transactions.currency` | Mọi bút toán của một posting cùng loại tiền; đọc lại posting không cần join `accounts` |
| `ledger_transactions.amount`, `fee` | Dòng bút toán của `WITHDRAW_HOLD` chỉ có tổng `amount + fee`. Không lưu riêng thì không kiểm được lệnh kết thúc lần rút có đúng số tiền và phí (INV-8): một `SETTLE` cùng tổng nhưng chia khác sẽ chuyển nhầm phí sang `PAYOUT_SETTLEMENT`. Sao kê cũng cần hiển thị phí riêng. |
| `ledger_entries.line_no` + unique `(transaction_id, line_no)` | Thứ tự dòng ổn định khi đọc lại (so sánh posting idempotent). Index unique này cũng phục vụ truy vấn theo `transaction_id` nên không cần index riêng |
| `ledger_entries.account_seq` + unique `(account_id, account_seq)` | Số thứ tự theo từng tài khoản, để sao kê luôn đúng thứ tự ghi (SDD §3.6) |
| Unique `(reference_id, posting_type)` (INV-6) | Một bước nghiệp vụ chỉ được ghi sổ một lần (idempotency). Cùng reference khác `posting_type` thì được, ví dụ `WITHDRAW_HOLD` rồi `WITHDRAW_SETTLE` |
| Unique partial index `uq_accounts_wallet` | Mỗi user một ví cho mỗi loại tiền. Là "trọng tài" cho `INSERT ... ON CONFLICT` khi mở ví |
| `CHECK (account_type IN ('SYSTEM_TOPUP_SETTLEMENT', 'SYSTEM_PAYOUT_SETTLEMENT') OR balance >= 0)` (INV-3) | Lớp phòng thủ cuối sau kiểm tra trong code (BR-01). Chỉ tài khoản settlement của hệ thống được âm. Viết thẳng theo loại, không có cột `allow_negative`: quyền được âm gắn với loại tài khoản, có cột thì một dòng có thể khai sai |
| Unique partial index `uq_accounts_system` trên `(account_type, currency) WHERE owner_id IS NULL` | Mỗi loại tài khoản hệ thống chỉ có một tài khoản cho mỗi loại tiền (ví dụ không thể có hai `SYSTEM_WITHDRAW_SUSPENSE`) |
| `CHECK ((posting_type = 'REVERSAL') = (reversal_of IS NOT NULL))` + unique partial index `uq_ledger_tx_reversal_of` | REVERSAL luôn trỏ tới posting gốc, loại khác không bao giờ trỏ, và một posting chỉ bị đảo một lần |
| `CHECK` phí: không âm, và chỉ `WITHDRAW_*` được khác 0 | Chuyển và nạp tiền không có phí. Bút toán của chúng không có dòng phí, nên phí khác 0 là sai |
| CHECK giá trị enum (`chk_*_type`, `chk_*_status`, `chk_*_currency`, `chk_ledger_entries_direction`) | Giá trị lạ không vào được DB, kể cả khi ghi bằng SQL tay |
| `CHECK ((account_type = 'USER_WALLET') = (owner_id IS NOT NULL))` | Ví user luôn có chủ, tài khoản hệ thống không có chủ |
| UUID tài khoản hệ thống cố định (`00000000-0000-7000-8000-00000000000{1..4}`) | Code và cấu hình tham chiếu được mà không cần tra cứu |
| `accounts` **được** `UPDATE` | Số dư là cache, được cập nhật dưới khoá dòng khi ghi sổ. INV-4 đối chiếu nó với tổng bút toán |

### 2.2 Append-only (INV-7, BR-11)

Trigger ở DB từ chối mọi `UPDATE`, `DELETE`, `TRUNCATE` trên `ledger_transactions` và `ledger_entries`. Sửa sai bằng lệnh `REVERSAL`, không sửa dòng cũ.

**Giới hạn:** user sở hữu bảng vẫn có thể cố ý gỡ trigger. Ở bước hardening (M5), ứng dụng dùng một user chỉ có quyền `SELECT`/`INSERT` trên hai bảng này.

### 2.3 Truy vấn kiểm tra bất biến (dùng trong job FR-REC-02)

```sql
-- INV-1: mọi ledger transaction phải cân bằng
SELECT transaction_id
FROM ledger_entries
GROUP BY transaction_id
HAVING SUM(CASE direction WHEN 'DEBIT' THEN amount ELSE 0 END)
    <> SUM(CASE direction WHEN 'CREDIT' THEN amount ELSE 0 END);

-- INV-4: số dư cache phải khớp tổng bút toán
SELECT a.id, a.balance,
       COALESCE(SUM(CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END), 0) AS computed
FROM accounts a LEFT JOIN ledger_entries e ON e.account_id = a.id
GROUP BY a.id, a.balance
HAVING a.balance <> COALESCE(SUM(CASE e.direction WHEN 'CREDIT' THEN e.amount ELSE -e.amount END), 0);

-- INV-5: tổng toàn hệ thống bằng 0
SELECT SUM(balance) FROM accounts;   -- phải = 0
```

---

## 3. transaction_db

```sql
CREATE TABLE transactions (
    id                    UUID PRIMARY KEY,
    type                  VARCHAR(20)  NOT NULL CHECK (type IN ('TRANSFER')),
    status                VARCHAR(20)  NOT NULL CHECK (status IN ('PROCESSING','COMPLETED','FAILED')),
    user_id               UUID         NOT NULL,      -- người khởi tạo
    counterparty_user_id  UUID         NOT NULL,      -- người nhận
    sender_name           VARCHAR(100) NOT NULL,      -- tên đã che, ghi lại lúc tạo
    counterparty_name     VARCHAR(100) NOT NULL,
    amount                BIGINT       NOT NULL CHECK (amount > 0),
    currency              VARCHAR(3)   NOT NULL CHECK (currency = 'VND'),
    description           VARCHAR(140),
    idempotency_key       VARCHAR(64),
    request_hash          VARCHAR(64)  NOT NULL,
    failure_code          VARCHAR(50),
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    completed_at          TIMESTAMPTZ,
    sender_email          VARCHAR(254),               -- để gửi thông báo, trống ở giao dịch cũ
    counterparty_email    VARCHAR(254)
);
-- Nạp và rút (M4) thêm loại, trạng thái, phí và các cột của cổng thanh toán.
CREATE UNIQUE INDEX uq_transactions_idempotency ON transactions (user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX idx_transactions_user_created ON transactions (user_id, created_at DESC, id DESC);
CREATE INDEX idx_transactions_counterparty_created ON transactions (counterparty_user_id, created_at DESC)
    WHERE counterparty_user_id IS NOT NULL;
-- Job khôi phục: chỉ index giao dịch chưa xong
CREATE INDEX idx_transactions_processing ON transactions (updated_at) WHERE status = 'PROCESSING';

CREATE TABLE transaction_status_history (
    id              UUID PRIMARY KEY,
    transaction_id  UUID        NOT NULL REFERENCES transactions(id),
    from_status     VARCHAR(20),
    to_status       VARCHAR(20) NOT NULL,
    reason          VARCHAR(255),
    created_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_transaction_status_history ON transaction_status_history (transaction_id, created_at);

CREATE TABLE limit_usage (
    user_id      UUID   NOT NULL,
    usage_date   DATE   NOT NULL,          -- theo Asia/Ho_Chi_Minh
    used_amount  BIGINT NOT NULL CHECK (used_amount >= 0),
    PRIMARY KEY (user_id, usage_date)
);

CREATE TABLE monthly_limit_usage (
    user_id      UUID   NOT NULL,
    usage_month  DATE   NOT NULL CHECK (extract(DAY FROM usage_month) = 1),   -- ngày đầu tháng
    used_amount  BIGINT NOT NULL CHECK (used_amount >= 0),
    PRIMARY KEY (user_id, usage_month)
);

-- M4
CREATE TABLE admin_audit_log (
    id          UUID PRIMARY KEY,
    admin_id    UUID         NOT NULL,
    action      VARCHAR(50)  NOT NULL,
    target_type VARCHAR(30)  NOT NULL,
    target_id   UUID         NOT NULL,
    reason      VARCHAR(500) NOT NULL,
    details     JSONB,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
```

wallet_db cũng có bảng `admin_audit_log` cùng cấu trúc, ghi thao tác khóa và mở ví (FR-ADM-03).

---

## 4. user_db

```sql
CREATE TABLE users (
    id            UUID PRIMARY KEY,                -- = Keycloak sub
    email         VARCHAR(254) NOT NULL UNIQUE,
    phone_number  VARCHAR(15)  NOT NULL UNIQUE,    -- E.164: +84xxxxxxxxx
    full_name     VARCHAR(100),
    date_of_birth DATE,
    kyc_status    VARCHAR(10)  NOT NULL DEFAULT 'NONE'
        CHECK (kyc_status IN ('NONE','PENDING','VERIFIED','REJECTED')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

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

-- Và chỉ có một hồ sơ đã duyệt; cũng dùng để tìm khuôn mặt của user
CREATE UNIQUE INDEX uq_kyc_submissions_verified ON kyc_submissions (user_id) WHERE status = 'VERIFIED';

-- Mã xác thực khuôn mặt còn hiệu lực. Dùng xong thì xóa
CREATE TABLE face_checks (
    user_id     UUID        PRIMARY KEY REFERENCES users (id),
    token_hash  VARCHAR(64) NOT NULL,            -- HMAC-SHA256
    expires_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE transaction_pins (
    user_id         UUID PRIMARY KEY REFERENCES users(id),
    pin_hash        VARCHAR(100) NOT NULL,         -- BCrypt
    failed_attempts INT          NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
```

---

## 5. payment_db

```sql
CREATE TABLE payments (
    id                    UUID PRIMARY KEY,
    transaction_id        UUID         NOT NULL UNIQUE,   -- 1 tx ↔ 1 payment, cũng là mã gửi cho cổng thanh toán
    direction             VARCHAR(10)  NOT NULL CHECK (direction IN ('PAYIN','PAYOUT')),
    provider              VARCHAR(30)  NOT NULL,
    session_id            VARCHAR(100),                   -- webhook chỉ mang mã này
    provider_ref          VARCHAR(100),                   -- mã trong file đối soát, lưu ngay lúc mở phiên
    checkout_url          VARCHAR(500),
    amount                BIGINT       NOT NULL CHECK (amount > 0),
    currency              VARCHAR(3)   NOT NULL,
    status                VARCHAR(20)  NOT NULL CHECK (status IN ('CREATED','PENDING','SUCCEEDED','FAILED')),
    failure_reason        TEXT,
    provider_completed_at TIMESTAMPTZ,                    -- giờ của cổng, có khi và chỉ khi đã có kết quả
    opened_at             TIMESTAMPTZ,                    -- lúc mở được phiên
    next_check_at         TIMESTAMPTZ,                    -- lần tới hỏi cổng, trống là không hỏi nữa
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    UNIQUE (provider, session_id),
    UNIQUE (provider, provider_ref)
);
CREATE INDEX idx_payments_next_check ON payments (next_check_at) WHERE next_check_at IS NOT NULL;

CREATE TABLE webhook_events (
    id                 UUID PRIMARY KEY,
    provider           VARCHAR(30)  NOT NULL,
    provider_event_id  VARCHAR(100) NOT NULL,
    raw_payload        JSONB        NOT NULL,
    received_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_webhook_events_provider_event UNIQUE (provider, provider_event_id)
);

-- Hai bảng dưới là thiết kế, làm cùng đối soát (M4).
CREATE TABLE reconciliation_reports (
    id               UUID PRIMARY KEY,
    report_date      DATE        NOT NULL UNIQUE,
    matched_count    INT         NOT NULL,
    mismatched_count INT         NOT NULL,
    status           VARCHAR(20) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE reconciliation_items (
    id               UUID PRIMARY KEY,
    report_id        UUID        NOT NULL REFERENCES reconciliation_reports(id),
    provider_ref     VARCHAR(100),
    payment_id       UUID,
    result           VARCHAR(30) NOT NULL
        CHECK (result IN ('MATCHED','MISSING_INTERNAL','MISSING_PROVIDER','AMOUNT_MISMATCH','STATUS_MISMATCH')),
    internal_amount  BIGINT,
    provider_amount  BIGINT
);
```

---

## 6. notification_db

```sql
CREATE TABLE notifications (
    event_id    UUID         NOT NULL,
    recipient   VARCHAR(254) NOT NULL,
    template    VARCHAR(50)  NOT NULL,
    status      VARCHAR(10)  NOT NULL CHECK (status IN ('PENDING','SENT','FAILED')),
    attempts    INTEGER      NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    sent_at     TIMESTAMPTZ,
    PRIMARY KEY (event_id, recipient, template)   -- mỗi email chỉ gửi một lần
);
CREATE INDEX idx_notifications_created_at ON notifications (created_at);
```

---

## 7. Bảng cho event

Service gửi event có `outbox` (hiện là user-service, transaction-service và payment-service), service nhận có `processed_events` (hiện là wallet-service). notification-service chống trùng bằng bảng `notifications` nên không cần.

```sql
CREATE TABLE outbox (
    id             UUID         PRIMARY KEY,   -- = eventId
    seq            BIGINT       GENERATED ALWAYS AS IDENTITY,  -- thứ tự gửi
    aggregate_type VARCHAR(50)  NOT NULL,
    aggregate_id   UUID         NOT NULL,      -- = Kafka key
    topic          VARCHAR(100) NOT NULL,
    event_type     VARCHAR(100) NOT NULL,
    payload        JSONB        NOT NULL,      -- cả envelope (Event Catalog §2)
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at   TIMESTAMPTZ
);
CREATE INDEX idx_outbox_unpublished ON outbox (seq) WHERE published_at IS NULL;

CREATE TABLE processed_events (
    event_id      UUID         NOT NULL,
    consumer      VARCHAR(100) NOT NULL,
    processed_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (event_id, consumer)
);
```

---

## 8. Lưu trữ và sao lưu

| Dữ liệu | Thời gian giữ | Ghi chú |
|---|---|---|
| `ledger_*`, `transactions`, `admin_audit_log` | Vĩnh viễn (thực tế: ≥ 10 năm) | Không xóa |
| `outbox` đã publish | 7 ngày | Job dọn dẹp |
| `processed_events` | 30 ngày | Lâu hơn retention của Kafka topic |
| `webhook_events` | 1 năm | Phục vụ tranh chấp và đối soát. Chưa có job dọn dẹp |
| `notifications` | 90 ngày | |

- Backup: `pg_dump` hằng ngày (local). Production nên dùng PITR (WAL archiving).
