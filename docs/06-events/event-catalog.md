# Event Catalog

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **Broker** | Apache Kafka (KRaft) |
| **Đặc tả máy đọc được** | (Có thể bổ sung) AsyncAPI 3.0 tại `docs/06-events/asyncapi.yaml` |

---

## 1. Quy ước

| Hạng mục | Quy ước |
|---|---|
| Tên topic | `<domain>.<events\|commands>.v<major>`, ví dụ `wallet.events.v1` |
| Event | Thì quá khứ, mô tả điều **đã xảy ra**: `WalletCreated`, `PaymentSucceeded` |
| Command | Thể mệnh lệnh, yêu cầu **một** service cụ thể làm gì đó: `CreditWallet`, `RequestPayout` |
| Định dạng | JSON (UTF-8). Có thể nâng lên Avro + Schema Registry |
| Message key | `aggregateId` (ví dụ `transactionId`, `userId`), đảm bảo **thứ tự** theo aggregate |
| Delivery | **At-least-once**. Consumer **bắt buộc idempotent** theo `eventId` |
| Producer config | `acks=all`, `enable.idempotence=true`, `max.in.flight.requests.per.connection=5` |
| Consumer config | `enable.auto.commit=false`, commit sau khi xử lý xong |
| Retry / DLT | Database chưa sẵn sàng thì thử lại tới khi được. Lỗi khác thử lại 3 lần, cách nhau 1 giây, rồi vào `<topic>.<service>.dlt`; message sai khuôn vào thẳng DLT. Mỗi service có DLT riêng, vì một topic có thể có nhiều bên đọc và message chỉ hỏng ở một bên. notification-service dùng retry topic để không chặn các event sau: thử lại sau 1, 5 và 25 phút qua `<topic>.retry-0..2`, rồi vào DLT, kể cả khi lỗi là do database |
| Headers | `traceparent` khi có tracing (M5). Loại và phiên bản event đọc từ envelope |

---

## 2. Envelope chuẩn

```json
{
  "eventId": "0193f2b0-1111-7aaa-8bbb-ccccdddd0001",
  "eventType": "TransactionCompleted",
  "eventVersion": 1,
  "occurredAt": "2026-12-22T08:30:00.123Z",
  "producer": "transaction-service",
  "aggregateType": "Transaction",
  "aggregateId": "0193f2a4-8d00-7f11-a1b2-c3d4e5f60718",
  "correlationId": "0193f2a4-8d00-7f11-a1b2-c3d4e5f60718",
  "causationId": "0193f2b0-0000-7aaa-8bbb-ccccdddd0000",
  "payload": { }
}
```

- `correlationId`: ID của saga (= `transactionId`), giúp gom mọi message của cùng một giao dịch.
- `causationId`: `eventId` của message đã gây ra message này, dùng để dựng chuỗi nhân quả khi debug.

```java
public record EventEnvelope<T>(
    UUID eventId, String eventType, int eventVersion, Instant occurredAt,
    String producer, String aggregateType, UUID aggregateId,
    UUID correlationId, UUID causationId, T payload) {}
```

---

## 3. Danh sách topic

> Hiện mới có `user.events.v1` và `transaction.events.v1` (`TransactionCompleted`, `TransactionFailed`), cùng các topic `.retry-*` và `.dlt` của chúng; `payment.events.v1` (`PaymentSucceeded`, `PaymentFailed`) và `wallet.events.v1` (`WalletPostingCompleted`, `WalletPostingRejected`) đã được gửi nhưng chưa có bên nhận; `wallet.commands.v1` đã có bên nhận nhưng chưa có bên gửi. Các topic và event còn lại là thiết kế cho milestone sau.

| Topic | Producer | Consumers | Key | Partitions | Retention |
|---|---|---|---|---|---|
| `user.events.v1` | user-service | wallet-service, notification-service | `userId` | 3 | 7 ngày |
| `wallet.events.v1` | wallet-service | transaction-service | `referenceId` / `accountId` | 6 | 7 ngày |
| `wallet.commands.v1` | transaction-service | wallet-service | `transactionId` | 6 | 7 ngày |
| `transaction.events.v1` | transaction-service | notification-service | `transactionId` | 6 | 7 ngày |
| `payment.commands.v1` | transaction-service | payment-service | `transactionId` | 3 | 7 ngày |
| `payment.events.v1` | payment-service | transaction-service | `transactionId` | 3 | 7 ngày |
| `transaction.events.v1.retry-0`, `-1`, `-2`; `user.events.v1.retry-0`, `-1`, `-2` | notification-service | notification-service | giữ nguyên | 1 | 7 ngày |
| `<topic>.<service>.dlt` | Spring Kafka | người vận hành; notification-service đọc DLT của mình để ghi `FAILED` | giữ nguyên | 1 | 30 ngày |

---

## 4. Chi tiết message

### 4.1 `user.events.v1`

| eventType | Khi nào | Payload |
|---|---|---|
| `UserRegistered` | Onboarding thành công | `{ userId }` |
| `KycStatusChanged` | KYC được duyệt hoặc từ chối | `{ userId, email, oldStatus, newStatus, reason }`. `reason` chỉ có khi bị từ chối: `INVALID_ID_NUMBER`, `ID_NUMBER_TAKEN` |

### 4.2 `wallet.events.v1`

| eventType | Khi nào | Payload |
|---|---|---|
| `WalletCreated` | Tạo ví | `{ walletId, ownerId, currency }` |
| `WalletPostingCompleted` | Lệnh ghi sổ nhận qua Kafka đã được ghi, lần này hoặc từ trước | `{ ledgerTransactionId, referenceId, postingType }` |
| `WalletPostingRejected` | Lệnh ghi sổ nhận qua Kafka bị từ chối. Lệnh này không ghi thêm gì, nhưng mã đó có thể đã có bút toán từ trước, ví dụ `IDEMPOTENCY_KEY_REUSED` | `{ referenceId, postingType, code }`, `code` theo từng command ở §4.3 |
| `WalletStatusChanged` | Admin khóa/mở ví | `{ walletId, oldStatus, newStatus, reason }` |

### 4.3 `wallet.commands.v1`

| commandType | Ý nghĩa | Payload |
|---|---|---|
| `CreditWallet` | Ghi có khi nạp tiền (`TOPUP_CREDIT`) | `{ referenceId, ownerId, amount, currency }` |
| `SettleWithdrawal` | Quyết toán rút tiền (`WITHDRAW_SETTLE`) | `{ referenceId, ownerId, amount, fee, currency }` |
| `ReleaseFunds` | Hoàn tiền giữ (`WITHDRAW_RELEASE`), dùng làm compensation | `{ referenceId, ownerId, amount, fee, currency }` |

Các trường mang cùng nghĩa với lệnh REST ([API §4.5](../05-api/api-specification.md#45-post-internalpostings-nội-bộ)); chỉ khác là tiền viết phẳng (`amount`, `fee`, `currency`) như mọi event trong catalog này.

**`code` của `WalletPostingRejected`** (SDD §3.2–§3.4). Ba command này không chặn ví khóa (BR-08, BR-10), và RELEASE/SETTLE chỉ lấy đúng số đang giữ, nên **không** bao giờ có `INSUFFICIENT_FUNDS` hay `WALLET_LOCKED`.

| Command | `code` có thể có |
|---|---|
| `CreditWallet` | `VALIDATION_ERROR`, `IDEMPOTENCY_KEY_REUSED`. Không có `WALLET_NOT_FOUND`: tiền nạp đã thu (BR-10) và ví có thể đang được tạo, nên lệnh được thử lại 3 lần rồi vào DLT. Ví có rồi thì gửi lại từ DLT |
| `SettleWithdrawal`, `ReleaseFunds` | `INVALID_STATE_TRANSITION` (chưa giữ tiền, hoặc đã kết thúc theo hướng kia), `VALIDATION_ERROR` (khác ví, số tiền hoặc phí của HOLD), `WALLET_NOT_FOUND` (đã giữ tiền thì chắc chắn có ví, nên đây là lệnh sai, không gửi lại) |

`SettleWithdrawal` và `ReleaseFunds` phải mang đúng `amount` và `fee` như lúc giữ tiền (`WITHDRAW_HOLD`): wallet-service đối chiếu với bản HOLD và từ chối nếu lệch hoặc nếu lần rút đã kết thúc (SDD §3.2, INV-8).

Phản hồi của command: `WalletPostingCompleted` hoặc `WalletPostingRejected` trên `wallet.events.v1`, cùng `correlationId`.

- Lệnh gọi bằng REST đã có câu trả lời ngay nên không phát hai event này.
- Nhận lại đúng message cũ (cùng `eventId`) thì bỏ qua. Phát lại lệnh bằng `eventId` mới thì không ghi sổ lần hai nhưng vẫn được trả lời, nên bên gửi bị mất câu trả lời chỉ cần phát lại.
- Lệnh lạ hoặc thiếu trường thì vào DLT và không có câu trả lời.

### 4.4 `transaction.events.v1`

| eventType | Payload |
|---|---|
| `TransactionCompleted` | `{ transactionId, type, userId, senderName, userEmail, counterpartyUserId, counterpartyName, counterpartyEmail, amount, currency, completedAt }` |
| `TransactionFailed` | `{ transactionId, type, userId, userEmail, counterpartyName, amount, currency, failureCode }` |
| `TransactionReversed` | `{ transactionId, reversedBy, reason, reversedAt }` |

> Payload mang sẵn `email` để notification-service không phải gọi ngược sang user-service. Đây là kiểu **Event-Carried State Transfer**. Tên trong payload là tên đã che. Email trống nếu giao dịch được tạo trước khi hệ thống lưu email. Trường `fee` thêm ở M4 cùng luồng rút tiền.

### 4.5 `payment.commands.v1` / `payment.events.v1`

| Type | Topic | Payload |
|---|---|---|
| `RequestPayout` | commands | `{ transactionId, amount, currency, bankAccount: {bankCode, accountNumberEncrypted, accountName} }`. Số tài khoản mã hóa AES-256-GCM |
| `PaymentSucceeded` | events | `{ transactionId, paymentId, providerRef, amount, currency }` |
| `PaymentFailed` | events | `{ transactionId, paymentId, reason }` |
| `PayoutSucceeded` | events | `{ transactionId, paymentId, providerRef, amount }` |
| `PayoutFailed` | events | `{ transactionId, paymentId, reason }` |

---

## 5. Tiến hóa schema (Schema evolution)

| Thay đổi | Được phép trong cùng version? |
|---|---|
| Thêm trường optional | ✅ (consumer bỏ qua trường lạ) |
| Xóa trường / đổi tên / đổi kiểu | ❌ Tạo `eventVersion` mới hoặc topic `.v2` |
| Đổi nghĩa trường | ❌ |

Khi chuyển `.v1` sang `.v2`: producer publish song song cả hai topic, consumer chuyển dần, sau đó mới tắt `.v1`.

---

## 6. Xử lý DLT

Làm theo runbook RB-03 trong [Deployment & Operations §7](../10-operations/deployment-and-operations.md#7-runbooks).
