# Database Design

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-24 |
| **DBMS** | PostgreSQL (mỗi service một database logic, có user riêng) |
| **Migration** | Flyway: `src/main/resources/db/migration/V{n}__{mô_tả}.sql` |

---

## 1. Quy ước

| Hạng mục | Quy ước |
|---|---|
| Tên bảng / cột | `snake_case`, bảng dạng số nhiều (`accounts`, `ledger_entries`) |
| Khóa chính | `id UUID` (UUID v7, sinh ở ứng dụng bằng `IdGenerator` trong `common-core`). Id mới luôn chèn vào cuối B-tree index. Thứ tự tăng: theo ms, và trong cùng ms nhờ bộ đếm 12 bit (RFC 9562 §6.2 Method 1). Chỉ tăng tuyệt đối trong một instance; giữa các instance chỉ tăng theo ms, nên câu truy vấn cần thứ tự thì sắp theo `(created_at, id)`. `created_at` cũng do instance ghi, nên đồng hồ lệch nhau thì thứ tự này vẫn có thể sai: SDD §3.6 |
| Tiền | `BIGINT` (minor unit) + `currency VARCHAR(3)` (vì sao không `CHAR`: xem §2.1) |
| Thời gian | `TIMESTAMPTZ`, lưu UTC, tên cột `*_at` |
| Enum | `VARCHAR(n)` + `CHECK (col IN (...))`. Không dùng PostgreSQL ENUM vì khó migrate. |
| Audit | `created_at` (bắt buộc), `updated_at` (bảng có cập nhật) |
| Optimistic lock | `version BIGINT` cho aggregate được cập nhật (`@Version`). Câu UPDATE viết tay phải tăng `version` (SDD §3.4) |
| Index | `idx_<bảng>_<cột>`, unique `uq_<bảng>_<cột>`, check `chk_<bảng>_<mô_tả>` |
| Xóa | **Không** xóa cứng dữ liệu tài chính. Dữ liệu khác xóa mềm nếu cần. |
| Quyền | Mỗi service một DB user, chỉ có quyền trên DB của mình (`infra/postgres/init`). **Từ đầu tới M5-13:** service và Flyway dùng chung user đó, và user này sở hữu schema. **Từ M5-13:** user ứng dụng không có quyền DDL, Flyway dùng user migration riêng. Giới hạn của giai đoạn đầu: xem §2.2 |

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
        bigint version
        timestamptz created_at
        timestamptz updated_at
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
        smallint line_no
        uuid account_id FK
        varchar direction
        bigint amount
        bigint balance_after
        timestamptz created_at
    }
```

DDL nằm trong các migration, **là nguồn sự thật duy nhất** (không chép lại ở đây để tránh lệch):

| Migration | Nội dung |
|---|---|
| [`V1__create_ledger.sql`](../../services/wallet-service/src/main/resources/db/migration/V1__create_ledger.sql) | `accounts`, `ledger_transactions`, `ledger_entries`, index |
| [`V2__seed_system_accounts.sql`](../../services/wallet-service/src/main/resources/db/migration/V2__seed_system_accounts.sql) | 4 tài khoản hệ thống với UUID cố định |
| [`V3__ledger_append_only.sql`](../../services/wallet-service/src/main/resources/db/migration/V3__ledger_append_only.sql) | Trigger chặn `UPDATE`/`DELETE`/`TRUNCATE` trên bảng ledger |
| [`V4__ledger_transaction_amount_fee.sql`](../../services/wallet-service/src/main/resources/db/migration/V4__ledger_transaction_amount_fee.sql) | `ledger_transactions.amount` (`> 0`) và `fee` (`>= 0`), `NOT NULL` |

**Quyết định thiết kế**

| Quyết định | Lý do |
|---|---|
| Tiền là `BIGINT` (đồng) | Không dùng số thực (ADR-0003) |
| `currency VARCHAR(3)`, không dùng `CHAR(3)` | `CHAR` tự thêm khoảng trắng và không khớp kiểu `String` khi Hibernate validate schema |
| `ledger_transactions.currency` | Mọi bút toán của một posting cùng loại tiền; đọc lại posting không cần join `accounts` |
| `ledger_transactions.amount`, `fee` | Dòng bút toán của `WITHDRAW_HOLD` chỉ có tổng `amount + fee`. Không lưu riêng thì không kiểm được lệnh kết thúc lần rút có đúng số tiền và phí (INV-8): một `SETTLE` cùng tổng nhưng chia khác sẽ chuyển nhầm phí sang `PAYOUT_SETTLEMENT`. Sao kê cũng cần hiển thị phí riêng. `NOT NULL` không `DEFAULT`: lúc thêm chưa có posting nào, và bảng append-only nên không thể điền sau |
| `ledger_entries.line_no` + unique `(transaction_id, line_no)` | Thứ tự dòng ổn định khi đọc lại (so sánh posting idempotent). Index unique này cũng phục vụ truy vấn theo `transaction_id` nên không cần index riêng |
| Unique `(reference_id, posting_type)` (INV-6) | Một bước nghiệp vụ chỉ được ghi sổ một lần (idempotency). Cùng reference khác `posting_type` thì được, ví dụ `WITHDRAW_HOLD` rồi `WITHDRAW_SETTLE` |
| Unique partial index `uq_accounts_user_wallet` | Mỗi user một ví cho mỗi loại tiền. Là "trọng tài" cho `INSERT ... ON CONFLICT` khi mở ví |
| `CHECK (account_type IN ('SYSTEM_TOPUP_SETTLEMENT', 'SYSTEM_PAYOUT_SETTLEMENT') OR balance >= 0)` (INV-3) | Lớp phòng thủ cuối sau kiểm tra trong domain (BR-01). Chỉ tài khoản settlement của hệ thống được âm. Viết thẳng theo loại, không có cột `allow_negative`: quyền được âm gắn với loại tài khoản, có cột thì một dòng có thể khai sai |
| Unique partial index `uq_accounts_system_account` trên `(account_type, currency) WHERE owner_id IS NULL` | Mỗi loại tài khoản hệ thống chỉ có một tài khoản cho mỗi loại tiền (ví dụ không thể có hai `SYSTEM_WITHDRAW_SUSPENSE`) |
| `CHECK ((posting_type = 'REVERSAL') = (reversal_of IS NOT NULL))` + unique partial index `uq_ledger_tx_reversal_of` | REVERSAL luôn trỏ tới posting gốc, loại khác không bao giờ trỏ, và một posting chỉ bị đảo một lần |
| CHECK giá trị enum (`chk_*_type`, `chk_*_status`, `chk_*_currency`, `chk_ledger_entries_direction`) | Giá trị lạ không vào được DB, kể cả khi ghi bằng SQL tay |
| `CHECK ((account_type = 'USER_WALLET') = (owner_id IS NOT NULL))` | Ví user luôn có chủ, tài khoản hệ thống không có chủ |
| UUID tài khoản hệ thống cố định (`00000000-0000-7000-8000-00000000000{1..4}`) | Code và cấu hình tham chiếu được mà không cần tra cứu |
| `accounts` **được** `UPDATE` | Số dư là cache, được cập nhật dưới khoá dòng khi ghi sổ. INV-4 đối chiếu nó với tổng bút toán |

### 2.2 Append-only (INV-7, BR-11)

Trigger `forbid_ledger_mutation` từ chối mọi `UPDATE`, `DELETE`, `TRUNCATE` trên `ledger_transactions` và `ledger_entries` với SQLSTATE `42501` (`insufficient_privilege`). Sửa sai bằng posting `REVERSAL`, không sửa dòng cũ. Kiểm chứng bởi TC-LED-07 (`LedgerSchemaIT`): mỗi trường hợp kiểm SQLSTATE `42501` và tên bảng trong thông báo lỗi, vì `TRUNCATE ... CASCADE` chạm cả hai bảng.

**Giới hạn:** trigger áp dụng cho mọi role, kể cả superuser, nên chặn được bug và SQL gõ nhầm. Nhưng role sở hữu bảng có thể cố ý `DROP TRIGGER`. Tới M5-13, service và Flyway dùng chung role `wallet_svc` (chủ sở hữu). Hướng nâng cấp (M5, hardening): tách role `wallet_migrator` (sở hữu schema, chỉ Flyway dùng) và `wallet_app` (chỉ có `SELECT`/`INSERT` trên bảng ledger, `SELECT`/`INSERT`/`UPDATE` trên `accounts`).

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
    type                  VARCHAR(20) NOT NULL CHECK (type IN ('TRANSFER','TOPUP','WITHDRAWAL')),
    status                VARCHAR(20) NOT NULL,
    user_id               UUID        NOT NULL,      -- người khởi tạo
    counterparty_user_id  UUID,                      -- người nhận (TRANSFER)
    amount                BIGINT      NOT NULL CHECK (amount > 0),
    fee                   BIGINT      NOT NULL DEFAULT 0 CHECK (fee >= 0),
    currency              VARCHAR(3)  NOT NULL DEFAULT 'VND',
    description           VARCHAR(140),
    idempotency_key       VARCHAR(64),
    request_hash          CHAR(64),
    failure_code          VARCHAR(50),
    failure_message       VARCHAR(255),
    payment_ref           VARCHAR(100),              -- topup/withdrawal
    bank_account_masked   VARCHAR(30),               -- withdrawal
    expires_at            TIMESTAMPTZ,
    completed_at          TIMESTAMPTZ,
    version               BIGINT      NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_transactions_idempotency ON transactions (user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX idx_transactions_user_created ON transactions (user_id, created_at DESC, id DESC);
CREATE INDEX idx_transactions_counterparty_created ON transactions (counterparty_user_id, created_at DESC)
    WHERE counterparty_user_id IS NOT NULL;
-- Recovery/expiry job: chỉ index giao dịch đang dang dở
CREATE INDEX idx_transactions_in_flight ON transactions (status, updated_at)
    WHERE status NOT IN ('COMPLETED','FAILED','EXPIRED','REVERSED');

CREATE TABLE transaction_status_history (
    id              UUID PRIMARY KEY,
    transaction_id  UUID        NOT NULL REFERENCES transactions(id),
    from_status     VARCHAR(20),
    to_status       VARCHAR(20) NOT NULL,
    reason          VARCHAR(255),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_tx_history_tx ON transaction_status_history (transaction_id, created_at);

CREATE TABLE limit_usage (
    user_id      UUID   NOT NULL,
    usage_date   DATE   NOT NULL,          -- theo Asia/Ho_Chi_Minh
    used_amount  BIGINT NOT NULL DEFAULT 0 CHECK (used_amount >= 0),
    PRIMARY KEY (user_id, usage_date)
);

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

---

## 4. user_db

```sql
CREATE TABLE users (
    id            UUID PRIMARY KEY,                -- = Keycloak sub
    email         VARCHAR(254) NOT NULL UNIQUE,
    phone_number  VARCHAR(15)  NOT NULL UNIQUE,    -- E.164: +84xxxxxxxxx
    full_name     VARCHAR(100),
    date_of_birth DATE,
    kyc_status    VARCHAR(20)  NOT NULL DEFAULT 'NONE'
        CHECK (kyc_status IN ('NONE','PENDING','VERIFIED','REJECTED')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version       BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE kyc_submissions (
    id                  UUID PRIMARY KEY,
    user_id             UUID        NOT NULL REFERENCES users(id),
    id_number_encrypted BYTEA       NOT NULL,      -- AES-GCM
    id_number_hash      CHAR(64)    NOT NULL,      -- HMAC-SHA256, dùng tra trùng
    status              VARCHAR(20) NOT NULL,
    reviewed_at         TIMESTAMPTZ,
    reject_reason       VARCHAR(255),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_kyc_id_number_verified ON kyc_submissions (id_number_hash) WHERE status = 'VERIFIED';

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
    id               UUID PRIMARY KEY,
    transaction_id   UUID         NOT NULL UNIQUE,   -- 1 tx ↔ 1 payment
    direction        VARCHAR(10)  NOT NULL CHECK (direction IN ('PAYIN','PAYOUT')),
    provider         VARCHAR(30)  NOT NULL,
    provider_ref     VARCHAR(100) UNIQUE,
    amount           BIGINT       NOT NULL CHECK (amount > 0),
    currency         VARCHAR(3)   NOT NULL,
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('CREATED','PENDING','SUCCEEDED','FAILED')),
    failure_reason   VARCHAR(255),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version          BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE webhook_events (
    id                 UUID PRIMARY KEY,
    provider           VARCHAR(30)  NOT NULL,
    provider_event_id  VARCHAR(100) NOT NULL,
    raw_payload        JSONB        NOT NULL,
    received_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_webhook_provider_event UNIQUE (provider, provider_event_id)
);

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
    id          UUID PRIMARY KEY,
    event_id    UUID         NOT NULL,
    recipient   VARCHAR(254) NOT NULL,
    channel     VARCHAR(10)  NOT NULL DEFAULT 'EMAIL',
    template    VARCHAR(50)  NOT NULL,
    status      VARCHAR(10)  NOT NULL CHECK (status IN ('PENDING','SENT','FAILED')),
    attempts    INT          NOT NULL DEFAULT 0,
    sent_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_notifications_dedupe UNIQUE (event_id, recipient, template)
);
```

---

## 7. Bảng dùng chung (có trong mọi service publish/consume event)

```sql
CREATE TABLE outbox (
    id            UUID PRIMARY KEY,           -- = eventId
    aggregate_type VARCHAR(50)  NOT NULL,
    aggregate_id  UUID          NOT NULL,     -- = Kafka key
    topic         VARCHAR(100)  NOT NULL,
    event_type    VARCHAR(100)  NOT NULL,
    payload       JSONB         NOT NULL,
    headers       JSONB         NOT NULL DEFAULT '{}',   -- traceparent...
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    published_at  TIMESTAMPTZ
);
CREATE INDEX idx_outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;

CREATE TABLE processed_events (
    event_id      UUID         NOT NULL,
    consumer      VARCHAR(100) NOT NULL,
    processed_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (event_id, consumer)
);

-- ShedLock cho scheduled job khi chạy nhiều instance
CREATE TABLE shedlock (
    name       VARCHAR(64)  PRIMARY KEY,
    lock_until TIMESTAMPTZ  NOT NULL,
    locked_at  TIMESTAMPTZ  NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);
```

---

## 8. Lưu trữ và sao lưu

| Dữ liệu | Thời gian giữ | Ghi chú |
|---|---|---|
| `ledger_*`, `transactions`, `admin_audit_log` | Vĩnh viễn (thực tế: ≥ 10 năm) | Không xóa |
| `outbox` đã publish | 7 ngày | Job dọn dẹp |
| `processed_events` | 30 ngày | Lâu hơn retention của Kafka topic |
| `webhook_events` | 1 năm | Phục vụ tranh chấp và đối soát |
| `notifications` | 90 ngày | |

- Backup: `pg_dump` hằng ngày (local). Production nên dùng PITR (WAL archiving).
- Hướng mở rộng khi dữ liệu lớn: **partition** `ledger_entries` theo tháng (`PARTITION BY RANGE (created_at)`).
