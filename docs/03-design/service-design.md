# Software Design Document (SDD)

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **Liên quan** | [SAD](../02-architecture/architecture.md) · [Database](../04-data/database-design.md) · [API](../05-api/api-specification.md) · [Events](../06-events/event-catalog.md) |

---

## 1. Tổng quan

Tài liệu mô tả cách từng service xử lý nghiệp vụ: dữ liệu chính, luật, máy trạng thái và các luồng tuần tự. Trọng tâm nằm ở **wallet-service** (sổ cái) và **transaction-service** (điều phối giao dịch), vì đây là hai nơi quyết định tiền có đúng hay không.

---

## 2. Biểu diễn tiền

- Số tiền là **số nguyên** theo đơn vị nhỏ nhất (VND: 1 = 1 đồng), luôn đi kèm loại tiền: `{"amount": 150000, "currency": "VND"}`. Không dùng số thực ([ADR-0003](../07-adr/0003-double-entry-ledger.md)).
- Số tiền của một lệnh phải lớn hơn 0; phí có thể bằng 0. Chỉ **số dư** của một số tài khoản hệ thống được âm (§3.1).
- Phép cộng trừ bị tràn số phải báo lỗi, không được âm thầm ra kết quả sai.
- Không cộng trừ hai số tiền khác loại tiền.

---

## 3. wallet-service: Sổ cái

### 3.1 Dữ liệu chính

```mermaid
classDiagram
    class Account {
        id
        ownerId "trống nếu là tài khoản hệ thống"
        type
        currency
        status "ACTIVE / LOCKED"
        balance
    }
    class LedgerTransaction {
        id
        referenceId "id giao dịch bên transaction-service"
        postingType
        amount "chưa gồm phí"
        fee
        reversalOf
        description
        createdAt
    }
    class LedgerEntry {
        lineNo
        accountId
        accountSeq
        direction "DEBIT / CREDIT"
        amount
        balanceAfter
    }
    LedgerTransaction "1" --> "2..*" LedgerEntry
    LedgerEntry "*" --> "1" Account
```

| Loại tài khoản | Ý nghĩa | Được âm |
|---|---|---|
| `USER_WALLET` | Ví của người dùng | ❌ (BR-01) |
| `SYSTEM_TOPUP_SETTLEMENT` | Tiền nạp đang nằm ở cổng thanh toán | ✅ |
| `SYSTEM_PAYOUT_SETTLEMENT` | Tiền chi hộ đã chuyển cho cổng thanh toán | ✅ |
| `SYSTEM_WITHDRAW_SUSPENSE` | Tiền rút đang tạm giữ, chờ kết quả chi hộ | ❌ |
| `SYSTEM_FEE_REVENUE` | Doanh thu phí | ❌ |

Quyền được âm gắn với **loại** tài khoản, không khai riêng cho từng tài khoản. Bốn tài khoản hệ thống được tạo sẵn khi khởi tạo database.

**Quy ước dấu:** CREDIT làm **tăng** số dư, DEBIT làm **giảm** số dư, với mọi loại tài khoản. Vì vậy **tổng số dư của mọi tài khoản luôn bằng 0**, và đây là điều kiểm tra được.

### 3.2 Luật ghi sổ

| Loại lệnh | DEBIT | CREDIT | Do ai gọi |
|---|---|---|---|
| `TRANSFER` | Ví người gửi: `amount` | Ví người nhận: `amount` | transaction-service (REST) |
| `TOPUP_CREDIT` | `SYSTEM_TOPUP_SETTLEMENT`: `amount` | Ví user: `amount` | transaction-service (Kafka) |
| `WITHDRAW_HOLD` | Ví user: `amount + fee` | `SYSTEM_WITHDRAW_SUSPENSE`: `amount + fee` | transaction-service (REST) |
| `WITHDRAW_RELEASE` | `SYSTEM_WITHDRAW_SUSPENSE`: `amount + fee` | Ví user: `amount + fee` | transaction-service (Kafka), để hoàn tiền |
| `WITHDRAW_SETTLE` | `SYSTEM_WITHDRAW_SUSPENSE`: `amount + fee` | `SYSTEM_PAYOUT_SETTLEMENT`: `amount`<br/>`SYSTEM_FEE_REVENUE`: `fee` | transaction-service (Kafka) |
| `REVERSAL` | Đảo chiều toàn bộ bút toán của lệnh gốc | | transaction-service (REST, admin) |

Bên gọi chỉ gửi **lệnh nghiệp vụ**; wallet-service tự suy ra bút toán theo bảng trên. Phí bằng 0 thì không ghi dòng phí.

**Ví bị khóa (BR-08) chặn lệnh nào**

| Loại lệnh | Khi ví khóa | Lý do |
|---|---|---|
| `TRANSFER` | ❌ Chặn cả gửi lẫn nhận | Người dùng tự làm |
| `WITHDRAW_HOLD` | ❌ Chặn | Người dùng tự bắt đầu rút |
| `TOPUP_CREDIT` | ✅ Vẫn ghi | Cổng thanh toán đã thu tiền (BR-10). Không cho **bắt đầu** nạp là việc của transaction-service |
| `WITHDRAW_RELEASE` | ✅ Vẫn ghi | Hoàn tiền không được thất bại, nếu không tiền kẹt ở tài khoản tạm giữ |
| `WITHDRAW_SETTLE` | ✅ Vẫn ghi | Chỉ đụng tài khoản hệ thống |
| `REVERSAL` | ✅ Vẫn ghi | Admin phải sửa được sổ của ví khóa |

**Kết thúc một lần rút:** `WITHDRAW_RELEASE` và `WITHDRAW_SETTLE` chỉ hợp lệ khi đã có `WITHDRAW_HOLD` cùng `referenceId`, cùng ví, cùng số tiền và phí, và lần rút đó chưa kết thúc theo hướng kia. Tài khoản tạm giữ là quỹ chung, nên thiếu kiểm tra này thì một lệnh hoàn tiền sai có thể lấy tiền đang giữ của người khác.

### 3.3 Bất biến (Invariants)

| ID | Bất biến | Bảo vệ bởi |
|---|---|---|
| INV-1 | Mỗi giao dịch sổ cái: Σ DEBIT = Σ CREDIT | Code ghi sổ, job kiểm tra |
| INV-2 | Mỗi bút toán: `amount > 0` | Code ghi sổ + ràng buộc DB |
| INV-3 | Ví người dùng, tài khoản tạm giữ và doanh thu phí không âm | Code ghi sổ + ràng buộc DB |
| INV-4 | Số dư = Σ CREDIT − Σ DEBIT của tài khoản đó | Job kiểm tra (FR-REC-02) |
| INV-5 | Tổng số dư mọi tài khoản = 0 | Job kiểm tra (FR-REC-02) |
| INV-6 | `(referenceId, postingType)` là duy nhất | Ràng buộc DB |
| INV-7 | Bút toán không bị sửa hay xóa | Không có API nào; trigger DB chặn |
| INV-8 | Mỗi lần rút có tối đa một `HOLD` và tối đa một lệnh kết thúc (`RELEASE` **hoặc** `SETTLE`), khớp ví, số tiền và phí | Code ghi sổ, kiểm sau khi khóa |

### 3.4 Các bước ghi sổ

Toàn bộ chạy trong **một** DB transaction:

1. Từ loại lệnh, xác định các tài khoản liên quan (§3.2).
2. **Khóa** các tài khoản đó, luôn theo thứ tự `id` tăng dần. Thiếu ví thì trả `WALLET_NOT_FOUND`.
3. Với `RELEASE` và `SETTLE`: kiểm INV-8. Khác ví, số tiền hay phí của `HOLD` thì `VALIDATION_ERROR`; chưa giữ tiền hoặc đã kết thúc theo hướng kia thì `INVALID_STATE_TRANSITION`.
4. Đọc lệnh đã ghi cùng `referenceId` và cùng loại.
   - Trùng cả nội dung: trả lại kết quả cũ, không ghi gì.
   - Khác nội dung: `IDEMPOTENCY_KEY_REUSED`. Khác mỗi `description` thì vẫn là cùng lệnh.
5. Kiểm ví bị khóa (`WALLET_LOCKED`) và số dư (`INSUFFICIENT_FUNDS`).
6. Ghi giao dịch, bút toán, và số dư mới.

**Vì sao theo thứ tự này**

- **Khóa trước, đọc sau.** Hai lệnh giống nhau chạy cùng lúc thì lệnh sau chờ lệnh đầu xong, rồi mới đọc và thấy kết quả đã ghi. Đọc trước khi khóa thì `RELEASE` và `SETTLE` chạy song song có thể cùng được ghi: tiền vừa hoàn về ví, vừa ra ngân hàng. Số dư cũng chỉ được đọc bằng chính câu lệnh khóa.
- **Khóa theo `id`** để A chuyển cho B và B chuyển cho A cùng lúc không khóa chéo nhau ([ADR-0009](../07-adr/0009-pessimistic-locking-for-balances.md)).
- **Ràng buộc duy nhất ở DB** chặn trường hợp còn lại: hai lệnh khác nhau dùng chung `referenceId` trên các tài khoản khác nhau. Lệnh sau bị từ chối với `IDEMPOTENCY_KEY_REUSED`.

Chờ khóa quá lâu, bị deadlock hoặc mất kết nối database thì trả `503 DEPENDENCY_UNAVAILABLE`; bên gọi gửi lại đúng lệnh đó và không bị ghi hai lần. Lệnh bị từ chối vì lý do nghiệp vụ cũng không ghi bút toán nào.

### 3.5 Tạo ví

- Luồng: onboarding ở user-service → event `UserRegistered` → wallet-service tạo ví VND, `ACTIVE`, số dư 0.
- Mỗi user có đúng một ví cho mỗi loại tiền, bảo vệ bằng ràng buộc duy nhất ở DB. Nhận event trùng thì không tạo ví thứ hai.
- **Ghi sổ không bao giờ tự tạo ví.** Nếu không, tiền gửi nhầm id sẽ chui vào một ví không có chủ.
- Chưa gửi `WalletCreated` vì chưa ai nhận.
- Ví có sau tối đa 5 giây (FR-USR-01). Trong lúc chờ, xem ví trả `404 RESOURCE_NOT_FOUND`, còn ghi sổ trả `422 WALLET_NOT_FOUND`; bên gọi gửi lại sau vài giây.

### 3.6 Sao kê

- Mỗi bút toán có số thứ tự tăng dần **theo từng tài khoản** (`accountSeq`), cấp trong lúc đang giữ khóa. Sao kê sắp theo số này, mới nhất trước, nên thứ tự luôn đúng kể cả khi đồng hồ các instance lệch nhau.
- Phân trang bằng cursor dựng từ `accountSeq`, không dùng `OFFSET`: có giao dịch mới thì trang sau cũng không bị lặp hay sót dòng.

---

## 4. transaction-service: Điều phối giao dịch

### 4.1 Dữ liệu chính

```mermaid
classDiagram
    class Transaction {
        UUID id
        TransactionType type
        TransactionStatus status
        UUID userId
        UUID counterpartyUserId
        Money amount
        String description
        String idempotencyKey
        String requestHash
        String failureCode
        String senderName
        String counterpartyName
        String senderEmail
        String counterpartyEmail
        Instant createdAt
        Instant completedAt
    }
    class TransactionStatusHistory {
        UUID id
        TransactionStatus from
        TransactionStatus to
        String reason
        Instant at
    }
    class LimitUsage {
        UUID userId
        LocalDate date
        long usedAmount
    }
    class MonthlyLimitUsage {
        UUID userId
        LocalDate month
        long usedAmount
    }
    Transaction "1" --> "*" TransactionStatusHistory
```

Mọi lần đổi trạng thái đều được kiểm theo **bảng chuyển hợp lệ** ở §4.2; chuyển sai thì báo lỗi. Mỗi lần đổi ghi thêm một dòng lịch sử.

### 4.2 Máy trạng thái

**P2P TRANSFER**
```mermaid
stateDiagram-v2
    [*] --> PROCESSING: đã kiểm người nhận, PIN, KYC, hạn mức
    PROCESSING --> COMPLETED: posting OK
    PROCESSING --> FAILED: INSUFFICIENT_FUNDS / WALLET_LOCKED
    PROCESSING --> PROCESSING: timeout → retry / recovery job
    COMPLETED --> REVERSED: admin reversal
    COMPLETED --> [*]
    FAILED --> [*]
```

**TOPUP**
```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AWAITING_PAYMENT: payment session tạo xong
    CREATED --> FAILED: payment-service lỗi
    AWAITING_PAYMENT --> PAYMENT_CONFIRMED: PaymentSucceeded
    AWAITING_PAYMENT --> FAILED: PaymentFailed
    AWAITING_PAYMENT --> EXPIRED: quá 15 phút
    EXPIRED --> PAYMENT_CONFIRMED: PaymentSucceeded đến muộn (BR-10)
    PAYMENT_CONFIRMED --> COMPLETED: WalletPostingCompleted
    COMPLETED --> [*]
```

**WITHDRAWAL**
```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> FAILED: validate lỗi
    CREATED --> FUNDS_HELD: WITHDRAW_HOLD OK
    FUNDS_HELD --> PAYOUT_PENDING: payout đã gửi
    PAYOUT_PENDING --> COMPLETED: PayoutSucceeded → WITHDRAW_SETTLE
    PAYOUT_PENDING --> REFUNDING: PayoutFailed
    FUNDS_HELD --> REFUNDING: gửi payout lỗi vĩnh viễn
    REFUNDING --> FAILED: WITHDRAW_RELEASE OK
    COMPLETED --> [*]
    FAILED --> [*]
```

### 4.3 Định nghĩa Saga

**Withdrawal saga** (ví dụ đầy đủ nhất)

| # | Bước | Service | Kiểu | Compensation |
|---|---|---|---|---|
| 1 | Validate (KYC, PIN, hạn mức, reserve `LimitUsage`) | user / transaction | REST sync | Trả lại hạn mức đã reserve |
| 2 | Giữ tiền `WITHDRAW_HOLD` (ref = `txId`) | wallet | REST sync | `WITHDRAW_RELEASE` (ref = `txId`) |
| 3 | Yêu cầu chi hộ `RequestPayout` | payment | Kafka command | (chi hộ không hoàn tác được, chỉ chờ kết quả) |
| 4a | `PayoutSucceeded` → `WITHDRAW_SETTLE` | wallet | Kafka command | (không có, đây là bước pivot) |
| 4b | `PayoutFailed` → compensation bước 2 và bước 1 | wallet | Kafka command | |

**Topup saga**

| # | Bước | Service | Kiểu |
|---|---|---|---|
| 1 | Tạo payment session → `checkoutUrl` | payment | REST sync |
| 2 | Chờ `PaymentSucceeded` / `PaymentFailed` | payment → transaction | Kafka event |
| 3 | `CreditWallet` (`TOPUP_CREDIT`, ref = `txId`) | wallet | Kafka command |
| 4 | Nhận `WalletPostingCompleted` → `COMPLETED` | wallet → transaction | Kafka event |

### 4.4 Idempotency ở API

```text
POST /api/v1/transfers   (Idempotency-Key: K, user U, body B)

hash = SHA-256(recipientPhone, amount, currency, description)    // không gồm PIN và mã xác thực khuôn mặt
tx = repo.findByUserIdAndIdempotencyKey(U, K)
if tx exists:
    if tx.requestHash != hash → 422 IDEMPOTENCY_KEY_REUSED
    else → trả theo trạng thái hiện tại của tx (200, 202 hoặc 422), KHÔNG xử lý lại
else:
    tra người nhận, kiểm PIN, mã, KYC               // sai thì chưa có giao dịch nào, gõ lại với cùng K được
    insert Transaction(status=PROCESSING, ...)     // unique (user_id, idempotency_key):
                                                   // request song song thua → đọc lại, xử lý như nhánh trên
    gọi wallet-service
```

Kiểm xong mới tạo giao dịch: PIN không được lưu, nên một giao dịch tạo trước khi kiểm PIN sẽ không bao giờ kiểm lại được. PIN không nằm trong `request_hash` vì chỉ có 1 triệu khả năng.

Key hết hạn sau 24 giờ (BR-09). Job chạy mỗi giờ xóa cột `idempotency_key` (set NULL) của giao dịch đã kết thúc và quá 24 giờ, nhưng **không** xóa giao dịch.

### 4.5 Hạn mức (chống race condition)

Hai request chuyển tiền song song có thể cùng vượt qua bước "kiểm tra hạn mức". Cách giải: kiểm và cộng trong **một câu lệnh**, nên request sau phải chờ request trước xong mới được xét.

```sql
INSERT INTO limit_usage AS usage (user_id, usage_date, used_amount) VALUES (:user, :date, :amount)
ON CONFLICT (user_id, usage_date) DO UPDATE SET used_amount = usage.used_amount + :amount
WHERE usage.used_amount + :amount <= :limit             -- 0 dòng thì LIMIT_EXCEEDED
RETURNING used_amount                                   -- tổng mới trong ngày
```

Hạn mức tháng làm y như vậy trên `monthly_limit_usage`. Luôn trừ và trả theo thứ tự ngày trước, tháng sau, để hai giao dịch không khóa chéo nhau.

**Xác thực khuôn mặt (BR-14)** xét trên tổng mà chính câu lệnh trên trả về. Nếu đọc tổng trước rồi mới cộng, nhiều giao dịch nhỏ gửi cùng lúc sẽ cùng thấy tổng còn thấp và lách được ngưỡng.

Tất cả chạy cùng transaction với lúc tạo giao dịch: vượt hạn mức hoặc thiếu mã thì không có giao dịch nào và không hạn mức nào bị trừ. Giao dịch `FAILED` thì trả lại hạn mức của đúng ngày và tháng đã trừ (ngày tạo giao dịch, giờ Việt Nam). Giao dịch `PROCESSING` vẫn giữ hạn mức. Các mức khai ở `dwallet.limits` trong `application.yaml`.

### 4.6 Xử lý timeout và khôi phục (Recovery)
- Gọi REST tới wallet bị timeout thì **không biết** kết quả (có thể đã ghi sổ). Vì vậy:
  1. Gửi tối đa 3 lần với **cùng `referenceId`**, giãn cách ngẫu nhiên. wallet-service idempotent nên an toàn.
  2. Đã có một lần không rõ kết quả thì lời từ chối ở lần sau **chưa** kết luận được: lệnh cũ có thể vẫn đang chờ khóa và ghi sau đó.
  3. Vẫn chưa rõ thì giữ `PROCESSING`, trả `202 Accepted`.
  4. **RecoveryJob** (mỗi 1 phút; giao dịch vẫn chưa rõ thì xếp xuống cuối hàng) quét giao dịch `PROCESSING` quá 5 phút và **gửi lại đúng lệnh ghi sổ**. wallet-service trả kết quả cũ nếu lệnh đã ghi, nên không cần hỏi trước; lúc này lời từ chối là kết luận.
- Circuit breaker (mỗi service được gọi một cái): từ một nửa trong 20 lời gọi gần nhất (ít nhất 10 lời gọi) bị lỗi thì ngừng gọi 10 giây. Đang ngừng gọi wallet-service lúc nhận request thì trả `503 DEPENDENCY_UNAVAILABLE` và không tạo giao dịch.
- Lời gọi kiểm PIN không bao giờ gửi lại, vì mỗi lần sai đều bị đếm và mã xác thực khuôn mặt chỉ dùng được một lần.
- Chạy nhiều instance: hai job cùng xử lý một giao dịch không sao, vì sổ cái chống ghi trùng và đổi trạng thái có khóa dòng.
- Topup ở `AWAITING_PAYMENT` quá `expiresAt` thì `EXPIRED` (ExpiryJob, M4).

### 4.7 Reversal (Admin)
1. Kiểm tra: tx là `TRANSFER`, `COMPLETED`, ≤ 30 ngày (BR-12), có `reason`.
2. Gọi wallet `POST /internal/postings` với `postingType=REVERSAL`, `referenceId=txId`, `reversalOf=<ledgerTxId gốc>`.
3. Người nhận không đủ số dư → `422 INSUFFICIENT_FUNDS`, admin phải xử lý thủ công.
4. Thành công → tx `REVERSED`, ghi `admin_audit_log`, outbox `TransactionReversed`.

---

## 5. user-service

| Chức năng | Thiết kế |
|---|---|
| Onboarding | `POST /api/v1/users/me/onboarding` tạo hồ sơ từ thông tin trong token (`sub`, `email`, `phone_number`), rồi phát `UserRegistered`. Gọi lại không tạo thêm. |
| PIN | Chỉ lưu mã băm chậm (BCrypt). Đếm số lần sai và khóa 30 phút sau 5 lần (BR-07). Bộ đếm được cập nhật khi đang khóa dòng, và lần nhập sai vẫn được lưu dù request trả lỗi. |
| KYC (giả lập) | Nộp họ tên, số CCCD và một chuỗi thay cho dữ liệu khuôn mặt → `PENDING`. Job duyệt sau 10 giây: `VERIFIED` nếu số CCCD đủ 12 chữ số và chưa xác minh cho ai khác, còn lại `REJECTED` (được nộp lại), rồi phát `KycStatusChanged`. Tên trên hồ sơ KYC thành tên của người dùng và không đổi được nữa, để người đã xác minh không đổi tên giả làm người khác. Số CCCD được mã hóa, kèm một mã băm để tra trùng; chuỗi khuôn mặt chỉ lưu mã băm. |
| Xác thực khuôn mặt (giả lập) | User đã KYC gửi lại đúng chuỗi khuôn mặt lúc KYC → nhận mã ngẫu nhiên 256 bit, hạn 5 phút. Mỗi user có một mã, xin mã mới thì mã cũ hết hiệu lực. Mã được kiểm và xóa trong một câu `DELETE`, cùng transaction với kiểm PIN, nên không dùng được hai lần. Sai PIN thì mã còn nguyên. Chỉ lưu HMAC của mã. |
| Tra cứu SĐT | `GET /api/v1/users/lookup?phone=` trả tên đã che. Giới hạn 10 lần/phút/user (M5). |

---

## 6. payment-service

### 6.1 Tích hợp cổng thanh toán

payment-service cần bốn thao tác từ cổng thanh toán: tạo phiên thanh toán (nạp), gửi lệnh chi hộ (rút), kiểm chữ ký webhook, và lấy file đối soát theo ngày. Hiện đã có phần nạp: tạo phiên và nhận webhook. Bản đầu tiên làm việc với payment-simulator ([ADR-0010](../07-adr/0010-payment-simulator.md)).

**Tạo phiên.** Lưu khoản thu (`CREATED`) trước, gọi cổng thanh toán ngoài transaction với mã là `transactionId`, rồi lưu mã phiên và chuyển `PENDING`. Cổng không trả lời thì giữ `CREATED` và trả `503`; gửi lại cùng giao dịch thì nhận đúng phiên đó. payment-service không tự gọi lại, vì bên gọi đã gửi lại. Lời gọi có thời gian chờ 2 giây và circuit breaker như ở §4.

### 6.2 Webhook
1. Nhận raw body (không deserialize trước), kiểm header `X-Signature` (HMAC-SHA256 trên thời điểm gửi và body, [API §4.6](../05-api/api-specification.md#46-webhook-post-apiv1paymentswebhookssimulator)). Lệch quá 5 phút thì từ chối, để chống gửi lại.
2. Lưu `webhook_events(provider_event_id UNIQUE, raw_payload)`. Event trùng thì trả `200` ngay.
3. Khóa khoản thu, cập nhật `payments.status` và outbox `PaymentSucceeded` / `PaymentFailed`, **trong cùng một transaction** với bước 2.
4. Trả `200` nhanh (< 1s). Xử lý nặng làm sau bất đồng bộ.

| Trường hợp | Xử lý |
|---|---|
| Chưa biết mã phiên | `404` và rollback cả `webhook_events`. Webhook có thể tới trước khi lưu xong mã phiên; giữ dòng đó lại thì lần gửi sau bị coi là trùng và mất khoản tiền |
| Sai số tiền | Lưu webhook, trả `200`, khoản thu giữ `PENDING`, log `ERROR` để người xử lý. Không phát event. Job vẫn hỏi cổng theo lịch dưới đây và báo lại nếu còn sai |
| Đã có kết quả | Giữ kết quả đầu tiên. Kết quả mới trái ngược thì log `ERROR` |

**Webhook bị mất.** Cổng chỉ gửi lại trong khoảng 8 phút. Job mỗi phút hỏi trạng thái của khoản thu chờ quá 5 phút, rồi giãn dần: 10, 20, 40 phút... và lần cuối 24 giờ sau khi mở phiên. Cổng không trả lời thì 5 phút sau hỏi lại, không giới hạn số lần, vì chưa biết người dùng đã trả tiền hay chưa. Ngừng hỏi rồi mà webhook tới thì vẫn ghi nhận. Mất cả webhook thì đối soát phát hiện.

### 6.3 Đối soát (FR-REC-01)
`ReconciliationJob` (01:00 VN) tải file settlement của simulator, so khớp theo `provider_ref` với `payments`, sinh `reconciliation_reports` + `reconciliation_items(MATCHED | MISSING_INTERNAL | MISSING_PROVIDER | AMOUNT_MISMATCH | STATUS_MISMATCH)`.

### 6.4 payment-simulator

Đóng vai hệ thống **bên ngoài**: không dùng module `common`, không có database, không biết gì về ví. Dữ liệu nằm trong bộ nhớ nên khởi động lại là mất, kể cả webhook chưa gửi được.

- API ([API §4.7](../05-api/api-specification.md#47-api-của-payment-simulator)): tạo phiên thanh toán, chi hộ, hỏi trạng thái, file đối soát. Phải có khóa `X-Api-Key`.
- `reference` do bên gọi đặt. Gửi lại cùng mã thì nhận kết quả cũ, không thu hay chi lần hai. Cùng mã mà khác số tiền thì `409`. Không so tài khoản nhận tiền, vì không lưu nó.
- `GET /checkout/{sessionId}`: trang HTML có nút **Thanh toán** và **Thanh toán thất bại**. Bấm nhiều lần hay bấm cả hai thì chỉ lần đầu có tác dụng.
- Kết quả thanh toán gửi qua webhook. Bên nhận không trả `200` thì gửi lại cùng `eventId` sau 1, 2, 4... giây, tối đa cách 1 phút, 14 lần trong khoảng 8 phút, mỗi lần ký lại. Chi hộ có kết quả ngay trong câu trả lời, không có webhook.

| Lỗi cố ý | Tác dụng |
|---|---|
| `SIMULATOR_FAILURE_RATE=0.3` | 30% lệnh chi hộ thất bại với `BANK_ACCOUNT_INVALID` |
| `SIMULATOR_WEBHOOK_DELAY_MS=60000` | Webhook tới trễ 1 phút |
| `SIMULATOR_DUPLICATE_WEBHOOK=true` | Mỗi webhook gửi hai lần, cùng `eventId` |
| `SIMULATOR_SETTLEMENT_MISMATCH=true` | Dòng đầu của file đối soát lệch 1.000 ₫ |

---

## 7. notification-service
- Consume `TransactionCompleted` (email cho cả hai bên), `TransactionFailed` (chỉ người gửi) và `KycStatusChanged` (người nộp hồ sơ).
- Template bằng Thymeleaf: `transfer-sent.html`, `transfer-received.html`, `transfer-failed.html`, `kyc-verified.html`, `kyc-rejected.html`.
- Chống gửi trùng: khóa chính `notifications(event_id, recipient, template)`. Dòng đã `SENT` thì bỏ qua; người gửi lỗi được gửi lại, người đã nhận thì không. Dòng bị khóa trong lúc gửi, nên hai instance không gửi cùng một email. Chỉ gửi trùng khi máy chủ email đã nhận mà service không kịp biết (chờ quá 20 giây) hoặc không kịp ghi `SENT` (service hay database chết); SMTP không cho tránh.
- Lỗi thì gửi lại qua retry topic sau 1, 5 và 25 phút, cuối cùng vào DLT và ghi `FAILED`. Database chết đúng lúc đó thì không ghi được `FAILED`, nên muốn biết còn sót gì thì xem DLT. Gửi lại message từ DLT thì chỉ những email chưa gửi được mới được gửi.
- Email gửi lại có thể tới sau email mới hơn, ví dụ "bị từ chối" tới sau "đã xác minh". Vì vậy email KYC ghi giờ xét hồ sơ.
- Thông tin email người nhận: lấy từ payload event (đã có `email`) để tránh gọi đồng bộ sang user-service.

---

## 8. Sequence Diagrams

### 8.1 Chuyển tiền P2P (happy path)

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant GW as api-gateway
    participant TS as transaction-service
    participant US as user-service
    participant WS as wallet-service
    participant K as Kafka
    participant NS as notification-service

    U->>GW: POST /api/v1/transfers (JWT, Idempotency-Key)
    GW->>TS: forward (+traceparent)
    TS->>TS: idempotency check
    TS->>US: GET /internal/users?phone=... (resolve recipient)
    TS->>US: POST /internal/users/{id}/pin/verify
    US-->>TS: 200 OK, kycStatus
    TS->>TS: insert tx PROCESSING, trừ hạn mức ngày, tháng (upsert)
    TS->>WS: POST /internal/postings {TRANSFER, ref=txId}
    WS->>WS: lock accounts (ordered), apply, insert entries
    WS-->>TS: 201 posting đã ghi (API §4.5)
    TS->>TS: tx → COMPLETED, outbox TransactionCompleted
    TS-->>GW: 200 {transactionId, status: COMPLETED}
    GW-->>U: 200
    TS--)K: (outbox relay) TransactionCompleted
    K--)NS: TransactionCompleted
    NS->>NS: gửi email cho người gửi và người nhận
```

### 8.2 Nạp tiền

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant TS as transaction-service
    participant PS as payment-service
    participant SIM as payment-simulator
    participant K as Kafka
    participant WS as wallet-service

    U->>TS: POST /api/v1/topups {amount}
    TS->>PS: POST /internal/payments {txId, amount}
    PS->>SIM: create checkout
    SIM-->>PS: sessionId, checkoutUrl
    PS-->>TS: checkoutUrl
    TS-->>U: 201 {status: AWAITING_PAYMENT, checkoutUrl}
    U->>SIM: mở checkoutUrl, bấm Pay
    SIM->>PS: POST /api/v1/payments/webhooks/simulator (HMAC)
    PS->>PS: verify, dedupe, payment SUCCEEDED, outbox
    PS--)K: PaymentSucceeded
    K--)TS: PaymentSucceeded
    TS->>TS: tx → PAYMENT_CONFIRMED, outbox CreditWallet
    TS--)K: CreditWallet (wallet.commands.v1)
    K--)WS: CreditWallet
    WS->>WS: posting TOPUP_CREDIT (idempotent theo ref)
    WS--)K: WalletPostingCompleted
    K--)TS: WalletPostingCompleted
    TS->>TS: tx → COMPLETED, outbox TransactionCompleted
```

### 8.3 Rút tiền thất bại, có compensation

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant TS as transaction-service
    participant WS as wallet-service
    participant K as Kafka
    participant PS as payment-service

    U->>TS: POST /api/v1/withdrawals
    TS->>TS: validate KYC + PIN + limit
    TS->>WS: POST /internal/postings {WITHDRAW_HOLD}
    WS-->>TS: 201
    TS->>TS: tx → FUNDS_HELD, outbox RequestPayout
    TS-->>U: 202 {status: FUNDS_HELD}
    TS--)K: RequestPayout
    TS->>TS: tx → PAYOUT_PENDING
    K--)PS: RequestPayout
    PS->>PS: gọi simulator payout
    PS--)K: PayoutFailed {reason: BANK_ACCOUNT_INVALID}
    K--)TS: PayoutFailed
    TS->>TS: tx → REFUNDING, outbox ReleaseFunds
    TS--)K: ReleaseFunds
    K--)WS: ReleaseFunds
    WS->>WS: posting WITHDRAW_RELEASE
    WS--)K: WalletPostingCompleted
    K--)TS: WalletPostingCompleted
    TS->>TS: tx → FAILED, releaseLimit, outbox TransactionFailed
```

---

## 9. Gửi và nhận event

**Gửi (outbox).** Service ghi event vào bảng `outbox` trong cùng transaction với dữ liệu nghiệp vụ. Một job chạy mỗi 500 ms đọc các event chưa gửi theo thứ tự ghi, gửi lên Kafka, chờ Kafka xác nhận rồi mới đánh dấu đã gửi. Nhiều instance thì mỗi lúc chỉ một instance gửi (advisory lock), để event của cùng một aggregate không bị đảo thứ tự. Gửi lỗi thì dừng lại, lần sau gửi tiếp từ đó. Event đã gửi được xóa sau 7 ngày.

**Nhận (inbox).** Service xử lý event và ghi `eventId` vào bảng `processed_events` trong cùng một transaction. Gặp lại `eventId` đã có thì bỏ qua. Xử lý lỗi vì database chưa sẵn sàng thì thử lại tới khi được, vì message không có lỗi; lỗi khác thử lại 3 lần rồi đưa vào DLT. Message sai khuôn vào thẳng DLT. notification-service làm khác, xem [§7](#7-notification-service).

Job có thể gửi xong rồi crash trước khi đánh dấu, nên event có thể bị gửi hai lần. Bên nhận đã chống trùng nên không sao ([ADR-0005](../07-adr/0005-transactional-outbox.md)).
