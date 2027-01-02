# API Specification

| | |
|---|---|
| **Phiên bản API** | v1 |
| **Phiên bản tài liệu** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **Base URL (local)** | `http://localhost:8080` (api-gateway) |
| **Đặc tả máy đọc được** | Mỗi service sinh OpenAPI 3 tại `/v3/api-docs`. Gateway gom lại tại `/swagger-ui.html` (M5) |

> Tài liệu này là **hợp đồng API ở mức thiết kế**. Khi code, đặc tả chính thức là file `api.yaml` của từng service; interface và DTO được sinh từ đó. Kế hoạch: CI kiểm tra breaking change bằng `openapi-diff`.

---

## 1. Quy ước chung

| Hạng mục | Quy ước |
|---|---|
| Định dạng | `application/json; charset=utf-8`, trường dạng `camelCase` |
| Xác thực | `Authorization: Bearer <access_token>` (JWT từ Keycloak) |
| Tiền | Số nguyên theo minor unit: `{"amount": 150000, "currency": "VND"}` |
| Thời gian | ISO-8601 UTC: `2026-12-22T08:30:00Z` |
| ID | UUID dạng chuỗi |
| Idempotency | `Idempotency-Key: <UUID>` **bắt buộc** với mọi `POST` tạo giao dịch |
| Tracing (M5) | Client có thể gửi `X-Request-Id`. Gateway sinh nếu thiếu, và response luôn trả lại header này |
| Phân trang | Cursor: `?limit=20&cursor=<opaque>` → `{ "items": [...], "nextCursor": "..." \| null }` |
| Rate limit (M5) | Response có `X-RateLimit-Remaining`. Vượt giới hạn trả `429` kèm `Retry-After` |

---

## 2. Endpoints

### 2.1 Users (`user-service`)

| Method | Path | Mô tả | Role | FR |
|---|---|---|---|---|
| POST | `/api/v1/users/me/onboarding` | Tạo hồ sơ từ JWT. `201` lần đầu, `200` nếu đã có | USER | FR-USR-01 |
| GET | `/api/v1/users/me` | Xem hồ sơ | USER | FR-USR-02 |
| PATCH | `/api/v1/users/me` | Cập nhật họ tên, ngày sinh | USER | FR-USR-02 |
| PUT | `/api/v1/users/me/pin` | Thiết lập / đổi PIN | USER | FR-USR-03 |
| POST | `/api/v1/users/me/kyc` | Nộp KYC | USER | FR-USR-04 |
| POST | `/api/v1/users/me/face-checks` | Xác thực khuôn mặt, nhận mã dùng một lần | USER | FR-USR-06 |
| GET | `/api/v1/users/lookup?phone=` | Tra người nhận (tên đã che) | USER | FR-USR-05 |

### 2.2 Wallets (`wallet-service`)

| Method | Path | Mô tả | Role | FR |
|---|---|---|---|---|
| GET | `/api/v1/wallets/me` | Số dư và trạng thái ví | USER | FR-WAL-01 |
| GET | `/api/v1/wallets/me/statement?from=&to=&limit=&cursor=` | Sao kê | USER | FR-WAL-02 |

`PATCH /api/v1/users/me` nhận `fullName` (không trống, tối đa 100 ký tự) và `dateOfBirth` (`YYYY-MM-DD`, trong quá khứ, từ năm 1900). Trường không gửi được giữ nguyên. Đã KYC thì gửi `fullName` trả `422 NAME_VERIFIED`. Gửi trường khác, kể cả `email` hay `phoneNumber`, trả `400`.

`PUT /api/v1/users/me/pin` nhận `pin` (6 chữ số) và `currentPin`, bắt buộc nếu đã có PIN; trả `204`. `POST /internal/users/{id}/pin/verify` nhận `pin` và `faceCheckToken` (không bắt buộc; có thì phải còn dùng được, và bị dùng mất nếu PIN đúng), trả `{ id, maskedName, email, kycStatus }`. Mỗi lần sai đều bị đếm, nên không tự gửi lại.

`POST /api/v1/users/me/kyc` nhận `fullName`, `idNumber` (tối đa 20 ký tự) và `faceSample` (chuỗi bất kỳ thay cho dữ liệu khuôn mặt, tối đa 1000 ký tự); trả `202` với `{ kycStatus }`. Số CCCD sai định dạng vẫn được nhận, rồi bị từ chối khi duyệt. Đang chờ duyệt hoặc đã duyệt thì `409 INVALID_STATE_TRANSITION`. Kết quả gửi qua email và nằm ở `kycStatus` của `GET /api/v1/users/me`.

`POST /api/v1/users/me/face-checks` nhận `faceSample`, đúng chuỗi đã nộp lúc KYC; trả `201` với `{ faceCheckToken, expiresAt }`. Mã hết hạn sau 5 phút, và mã mới thay cho mã cũ. Không khớp thì `422 FACE_NOT_MATCHED`, chưa KYC thì `422 KYC_REQUIRED`.

`GET /api/v1/users/lookup?phone=` (dấu `+` viết là `%2B`) trả `{ maskedName }`, không có ai thì `404`. `GET /internal/users?phone=` trả `{ id, maskedName, email, kycStatus }`. Tên đã che giữ từ đầu và từ cuối, che các từ giữa: `Nguyễn V*** A`; tên chỉ có hai từ thì che từ sau.

### 2.3 Transactions (`transaction-service`)

| Method | Path | Mô tả | Role | FR |
|---|---|---|---|---|
| POST | `/api/v1/transfers` | Chuyển P2P | USER | FR-TRF-01..04 |
| POST | `/api/v1/topups` | Tạo yêu cầu nạp | USER | FR-TOP-01 |
| POST | `/api/v1/withdrawals` | Tạo yêu cầu rút | USER | FR-WDR-01 |
| GET | `/api/v1/transactions?type=&status=&from=&to=&limit=&cursor=` | Danh sách giao dịch của tôi | USER | FR-TXN-01 |
| GET | `/api/v1/transactions/{id}` | Chi tiết và lịch sử trạng thái | USER | FR-TXN-02 |

`GET /api/v1/transactions` trả `{ items, nextCursor }`, mới nhất trước; `from`, `to` là ngày theo giờ Việt Nam, `limit` mặc định 20, tối đa 100. Gồm giao dịch mình gửi và giao dịch đã `COMPLETED` mà mình nhận, phân biệt bằng `direction` (`IN`/`OUT`). `GET /api/v1/transactions/{id}` thêm `failureCode` và `history`; không được xem thì trả `404`.

### 2.4 Payments (`payment-service`)

| Method | Path | Mô tả | Auth |
|---|---|---|---|
| POST | `/api/v1/payments/webhooks/{provider}` | Nhận webhook từ cổng thanh toán | **HMAC signature** (không dùng JWT) |

### 2.5 Admin

| Method | Path | Service | FR |
|---|---|---|---|
| GET | `/api/v1/admin/transactions?userId=&status=&type=&from=&to=` | transaction | FR-ADM-01 |
| POST | `/api/v1/admin/transactions/{id}/reversal` | transaction | FR-ADM-02 |
| PATCH | `/api/v1/admin/wallets/{walletId}/status` | wallet | FR-WAL-03 |
| GET | `/api/v1/admin/reconciliation-reports?date=` | payment | FR-REC-01 |

Tất cả yêu cầu role `ADMIN` và được ghi audit (FR-ADM-03).

### 2.6 Internal (gateway **không** expose, yêu cầu token service-account có role `INTERNAL_SERVICE`)

| Method | Path | Service | Gọi bởi |
|---|---|---|---|
| GET | `/internal/users?phone=` | user | transaction |
| POST | `/internal/users/{id}/pin/verify` | user | transaction |
| POST | `/internal/postings` | wallet | transaction |
| POST | `/internal/payments` | payment | transaction |

---

## 3. Xử lý lỗi

Theo **RFC 9457 Problem Details**, bổ sung trường `code` (mã nghiệp vụ ổn định, client dựa vào mã này để xử lý) và `traceId`.

```json
HTTP/1.1 422 Unprocessable Content
Content-Type: application/problem+json

{
  "type": "https://docs.dwallet.local/errors/insufficient-funds",
  "title": "Insufficient funds",
  "status": 422,
  "code": "INSUFFICIENT_FUNDS",
  "detail": "Số dư không đủ để thực hiện giao dịch.",
  "instance": "/api/v1/transfers",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "errors": null
}
```

Hiện các service chưa trả `type`, `traceId` và `errors`.

### 3.1 Bảng mã HTTP

| HTTP | Khi nào |
|---|---|
| 200 | Thành công (đọc dữ liệu, hoặc giao dịch hoàn tất đồng bộ) |
| 201 | Tạo tài nguyên mới (topup tạo xong) |
| 202 | Đã tiếp nhận, đang xử lý (withdrawal, P2P bị timeout nội bộ) |
| 400 | Request sai định dạng, thiếu `Idempotency-Key` |
| 401 | Thiếu hoặc sai token, sai chữ ký webhook |
| 403 | Không đủ quyền |
| 404 | Không tìm thấy, **hoặc** tài nguyên không thuộc về user (không tiết lộ là tài nguyên có tồn tại) |
| 409 | Xung đột trạng thái (ví dụ đảo giao dịch đã đảo) hoặc dữ liệu đã thuộc về người khác (SĐT đã đăng ký) |
| 422 | Vi phạm quy tắc nghiệp vụ |
| 423 | PIN bị khóa |
| 429 | Vượt rate limit |
| 503 | Service phụ thuộc không sẵn sàng (circuit open) |

### 3.2 Mã lỗi nghiệp vụ

| `code` | HTTP | Ý nghĩa |
|---|---|---|
| `UNAUTHENTICATED` | 401 | Thiếu token, token sai hay hết hạn, hoặc chữ ký webhook sai |
| `ACCESS_DENIED` | 403 | Token đúng nhưng không có role cần thiết |
| `VALIDATION_ERROR` | 400 | Dữ liệu không hợp lệ (chi tiết nằm trong `detail`) |
| `IDEMPOTENCY_KEY_MISSING` | 400 | Thiếu header `Idempotency-Key` |
| `IDEMPOTENCY_KEY_REUSED` | 422 | Cùng key nhưng payload khác |
| `AMOUNT_TOO_SMALL` | 422 | Dưới 1.000 ₫ (BR-02) |
| `LIMIT_EXCEEDED` | 422 | Vượt hạn mức mỗi giao dịch, mỗi ngày hoặc mỗi tháng (BR-03, BR-04) |
| `INSUFFICIENT_FUNDS` | 422 | Không đủ số dư |
| `SELF_TRANSFER_NOT_ALLOWED` | 422 | Tự chuyển cho mình (BR-06) |
| `RECIPIENT_NOT_FOUND` | 422 | Không có người dùng nào với SĐT này (transaction-service tra qua user-service) |
| `WALLET_NOT_FOUND` | 422 | Ghi sổ tới user chưa có ví. Tạm thời, gửi lại sau vài giây (§4.5) |
| `WALLET_LOCKED` | 422 | Ví gửi hoặc nhận bị khóa (BR-08) |
| `KYC_REQUIRED` | 422 | Phải KYC trước khi chuyển tiền hoặc xác thực khuôn mặt (BR-13) |
| `FACE_CHECK_REQUIRED` | 422 | Giao dịch vượt ngưỡng (BR-14). Lấy mã ở `POST /api/v1/users/me/face-checks` rồi gửi lại kèm `faceCheckToken` |
| `FACE_NOT_MATCHED` | 422 | Khuôn mặt không khớp lúc KYC |
| `INVALID_FACE_CHECK` | 422 | Mã xác thực khuôn mặt sai, hết hạn hoặc đã dùng. Lấy mã mới, gửi lại với **cùng** `Idempotency-Key`: lần trước có thể đã chuyển xong |
| `PIN_NOT_SET` | 422 | Chưa thiết lập PIN |
| `INVALID_PIN` | 422 | Sai PIN. Response có thêm `remainingAttempts` |
| `PIN_LOCKED` | 423 | PIN đang bị khóa. Response có thêm `lockedUntil` |
| `WEAK_PIN` | 422 | PIN quá dễ đoán: lặp số, tuần tự (`123456`) hoặc nằm trong danh sách PIN phổ biến |
| `NAME_VERIFIED` | 422 | Tên đã được xác minh qua KYC, không đổi được nữa |
| `NOT_ONBOARDED` | 404 | Đã đăng nhập nhưng chưa tạo hồ sơ. Client gọi `POST /api/v1/users/me/onboarding` trước |
| `PHONE_NUMBER_TAKEN` | 409 | SĐT đã được tài khoản khác đăng ký |
| `EMAIL_TAKEN` | 409 | Email đã được tài khoản khác đăng ký |
| `INVALID_STATE_TRANSITION` | 409 | Ví dụ nộp KYC khi đang chờ duyệt hoặc đã duyệt; đảo giao dịch không ở trạng thái `COMPLETED`; hoàn tiền hoặc quyết toán một lệnh rút chưa được giữ tiền, hoặc đã kết thúc theo hướng kia |
| `REVERSAL_WINDOW_EXPIRED` | 422 | Quá 30 ngày (BR-12) |
| `DEPENDENCY_UNAVAILABLE` | 503 | Database hoặc service phụ thuộc không sẵn sàng, hoặc ví đang bị lệnh khác khóa quá lâu. Gửi lại đúng request đó |
| `RESOURCE_NOT_FOUND` | 404 | Không có endpoint / tài nguyên, hoặc tài nguyên không thuộc về user |
| `REQUEST_NOT_SUPPORTED` | 405, 406, 415 | Sai method, sai `Accept` / `Content-Type` |
| `INTERNAL_ERROR` | 500 | Lỗi không mong đợi (chi tiết chỉ có trong log, tra theo `traceId`) |

---

## 4. Ví dụ chi tiết

### 4.1 `POST /api/v1/transfers`

**Request**
```http
POST /api/v1/transfers
Authorization: Bearer eyJhbGciOi...
Idempotency-Key: 0193f2a4-7c1e-7b3a-9d2f-5e8a1b2c3d4e
Content-Type: application/json

{
  "recipientPhone": "+84901234567",
  "amount": { "amount": 150000, "currency": "VND" },
  "description": "Tra tien com trua",
  "pin": "123456"
}
```

**Validation**
| Trường | Quy tắc |
|---|---|
| `recipientPhone` | Bắt buộc, E.164, regex `^\+84\d{9}$` |
| `amount.amount` | Bắt buộc, số nguyên > 0. Dưới 1.000 ₫ trả `AMOUNT_TOO_SMALL` |
| `amount.currency` | `VND` |
| `description` | Tùy chọn, ≤ 140 ký tự |
| `pin` | Bắt buộc, 6 chữ số. **Không bao giờ được log** |
| `faceCheckToken` | Bắt buộc khi trên 10.000.000 ₫, hoặc tổng trong ngày vượt 20.000.000 ₫ (BR-14). Đã gửi kèm PIN đúng thì mã bị dùng mất, kể cả khi giao dịch bị từ chối |

**Response `200 OK`** (hoàn tất đồng bộ)
```json
{
  "transactionId": "0193f2a4-8d00-7f11-a1b2-c3d4e5f60718",
  "type": "TRANSFER",
  "direction": "OUT",
  "status": "COMPLETED",
  "amount": { "amount": 150000, "currency": "VND" },
  "fee": { "amount": 0, "currency": "VND" },
  "counterparty": { "userId": "0193...", "maskedName": "Nguyễn V*** A" },
  "description": "Tra tien com trua",
  "createdAt": "2026-12-22T08:30:00Z",
  "completedAt": "2026-12-22T08:30:00Z"
}
```

**Response `202 Accepted`**: chưa biết sổ cái đã ghi hay chưa. Body giống `200`, với `status: PROCESSING` và chưa có `completedAt`. Gửi lại cùng `Idempotency-Key` để hỏi trạng thái.

**Lỗi**
| Trường hợp | Trả về |
|---|---|
| Chưa tới lúc tạo giao dịch (sai PIN, người nhận không tồn tại, chưa KYC, vượt hạn mức, thiếu mã xác thực khuôn mặt...) | Mã tương ứng ở §3.2, chưa có giao dịch nào; sửa rồi gửi lại với cùng key được |
| `INVALID_FACE_CHECK` | Như trên, nhưng phải giữ nguyên key: một request trùng có thể vừa dùng mã này và đang chuyển tiền |
| Sổ cái từ chối (không đủ số dư, ví khóa, ví chưa mở) | `422` kèm `transactionId`. Gửi lại cùng key vẫn nhận đúng lỗi này; muốn thử lại thì dùng key mới |
| user-service chưa trả lời được | `503`, chưa có giao dịch nào |

### 4.2 `POST /api/v1/topups`

```json
// Request
{ "amount": { "amount": 500000, "currency": "VND" } }

// 201 Created
{
  "transactionId": "0193...",
  "status": "AWAITING_PAYMENT",
  "checkoutUrl": "http://localhost:8090/checkout/sess_9f8e7d",
  "expiresAt": "2026-12-22T08:45:00Z"
}
```

### 4.3 `POST /api/v1/withdrawals`

```json
// Request
{
  "amount": { "amount": 1000000, "currency": "VND" },
  "bankAccount": { "bankCode": "VCB", "accountNumber": "0123456789", "accountName": "NGUYEN VAN A" },
  "pin": "123456"
}

// 202 Accepted
{
  "transactionId": "0193...",
  "status": "FUNDS_HELD",
  "amount": { "amount": 1000000, "currency": "VND" },
  "fee":    { "amount": 3300,    "currency": "VND" },
  "bankAccount": { "bankCode": "VCB", "accountNumberMasked": "******6789" }
}
```

### 4.4 `GET /api/v1/wallets/me/statement?limit=2`

| Tham số | Quy tắc |
|---|---|
| `from`, `to` | Không bắt buộc. Ngày `YYYY-MM-DD` theo giờ Việt Nam, tính cả hai đầu |
| `limit` | Mặc định 20, từ 1 tới 100 |
| `cursor` | `nextCursor` của trang trước; không gửi nghĩa là trang đầu |

Mới nhất trước. `nextCursor` là `null` ở trang cuối. Chưa có ví thì `404 RESOURCE_NOT_FOUND`.

```json
{
  "items": [
    {
      "entryId": "0193...",
      "transactionReferenceId": "0193...",
      "postingType": "TRANSFER",
      "direction": "DEBIT",
      "amount": { "amount": 150000, "currency": "VND" },
      "balanceAfter": { "amount": 350000, "currency": "VND" },
      "description": "Tra tien com trua",
      "createdAt": "2026-12-22T08:30:00Z"
    }
  ],
  "nextCursor": "MTI4"
}
```

### 4.5 `POST /internal/postings` (nội bộ)

Caller gửi **lệnh nghiệp vụ**, không gửi bút toán. wallet-service tự suy ra tài khoản nào bị trừ, tài khoản nào được cộng theo [SDD §3.2](../03-design/service-design.md#32-luật-ghi-sổ). Nếu caller được gửi thẳng bút toán, một bug hay một service bị chiếm quyền có thể gửi "trừ tài khoản hệ thống, cộng ví tôi", tức là tự in tiền.

> REST nhận `TRANSFER`, `TOPUP_CREDIT` và `WITHDRAW_HOLD`. `WITHDRAW_RELEASE` và `WITHDRAW_SETTLE` chỉ đi qua Kafka, làm cùng luồng rút tiền. `REVERSAL` là thiết kế, làm cùng chức năng đảo giao dịch.

```json
{
  "referenceId": "0193f2a4-8d00-7f11-a1b2-c3d4e5f60718",
  "postingType": "TRANSFER",
  "ownerId": "<userId người gửi>",
  "counterpartyOwnerId": "<userId người nhận>",
  "amount": { "amount": 150000, "currency": "VND" },
  "description": "Tra tien com trua"
}
```

| Trường | Quy tắc |
|---|---|
| `referenceId` | Id giao dịch bên transaction-service. Cùng `(referenceId, postingType)` chỉ được ghi một lần |
| `ownerId` | User của lệnh: người gửi (`TRANSFER`), người được cộng tiền nạp (`TOPUP_CREDIT`), người rút (`WITHDRAW_HOLD` bị giữ tiền, `WITHDRAW_RELEASE` được trả lại, `WITHDRAW_SETTLE` là chủ lần giữ tiền được kết thúc) |
| `counterpartyOwnerId` | Bắt buộc với `TRANSFER`, cấm với các loại khác. Khác `ownerId` (BR-06) |
| `fee` | Cùng kiểu với `amount`. Không bắt buộc, không gửi nghĩa là 0. Chỉ `WITHDRAW_*` được có phí khác 0. `WITHDRAW_RELEASE`/`WITHDRAW_SETTLE` phải gửi đúng `amount` và `fee` như lúc `WITHDRAW_HOLD` |
| `postingType` | `TRANSFER`, `TOPUP_CREDIT`, `WITHDRAW_HOLD`, `WITHDRAW_RELEASE`, `WITHDRAW_SETTLE`. `REVERSAL` dùng cho admin đảo giao dịch, kèm `reversalOf` |
| `amount.amount` | Số nguyên từ 1 tới 1.000.000.000.000.000 |
| `description` | Tối đa 255 ký tự, không chứa ký tự NUL |

- `201 Created`: lần đầu ghi sổ thành công. `200 OK`: đã ghi trước đó (idempotent replay), body giống hệt. Gửi lại với `description` khác vẫn là cùng lệnh.

  ```json
  {
    "ledgerTransactionId": "0193f2a4-9e10-7a01-8c2d-1b3e5f708192",
    "referenceId": "0193f2a4-8d00-7f11-a1b2-c3d4e5f60718",
    "postingType": "TRANSFER",
    "amount": { "amount": 150000, "currency": "VND" },
    "fee": { "amount": 0, "currency": "VND" },
    "createdAt": "2026-12-23T08:30:00.123456Z",
    "entries": [
      { "lineNo": 1, "accountId": "<ví người gửi>", "direction": "DEBIT", "amount": { "amount": 150000, "currency": "VND" }, "balanceAfter": 350000 },
      { "lineNo": 2, "accountId": "<ví người nhận>", "direction": "CREDIT", "amount": { "amount": 150000, "currency": "VND" }, "balanceAfter": 170000 }
    ]
  }
  ```

  Body là posting đã ghi, không có `description`: đó là chữ của caller, caller đã có. Muốn biết một lệnh đã ghi chưa thì gửi lại đúng lệnh đó.
- `400`: `VALIDATION_ERROR`, lệnh sai cấu trúc (kể cả `amount + fee` quá lớn), hoặc `WITHDRAW_RELEASE`/`WITHDRAW_SETTLE` khác ví, số tiền hay phí của `WITHDRAW_HOLD`.
- `422`: `INSUFFICIENT_FUNDS`, `WALLET_LOCKED`, `SELF_TRANSFER_NOT_ALLOWED`, `IDEMPOTENCY_KEY_REUSED`. Không ghi bút toán nào, đừng gửi lại.
- `422 WALLET_NOT_FOUND`: user có nhưng ví chưa được tạo xong (tạo bất đồng bộ, ≤ 5 giây, SDD §3.5). Không ghi gì. Khác các mã 422 ở trên, đây là trạng thái tạm thời: gửi lại **đúng** lệnh này sau vài giây. Với `TOPUP_CREDIT` thì bắt buộc gửi lại (BR-10).
- `409`: `INVALID_STATE_TRANSITION`, kết thúc một lần rút chưa giữ tiền hoặc đã kết thúc theo hướng kia.
- `503 DEPENDENCY_UNAVAILABLE` (ví đang bị khóa quá lâu, database không sẵn sàng), `500` hoặc hết giờ chờ: chưa chắc lệnh đã được ghi hay chưa. Gửi lại **đúng** lệnh này, hệ thống không ghi hai lần.

### 4.6 Webhook `POST /api/v1/payments/webhooks/simulator`

```http
X-Signature: t=1797928200,v1=3154b4714185af07b8049dffb065662dba58b1445b129c0ee0680e2d6ef75811
Content-Type: application/json

{"eventId":"evt_123","type":"payment.succeeded","sessionId":"sess_9f8e7d","providerRef":"SIM-20261222-1b9c04f7a2e5","amount":500000,"currency":"VND","completedAt":"2026-12-22T08:29:58Z"}
```
`v1 = HMAC-SHA256(webhookSecret, "{t}.{rawBody}")`, viết dạng hex; ví dụ trên ký bằng khóa `example-webhook-secret`. Từ chối nếu `|now − t| > 300s`. `type` là `payment.succeeded` hoặc `payment.failed`; thất bại thì có thêm `failureReason`. `completedAt` là giờ cổng thanh toán ghi nhận, quyết định giao dịch nằm ở file đối soát của ngày nào. Webhook có thể tới muộn hơn giờ này nhiều.

| Trả về | Khi nào |
|---|---|
| `200` | Đã ghi nhận, kể cả webhook trùng và webhook sai số tiền (chờ người xử lý) |
| `400` | Chữ ký đúng nhưng nội dung không đọc được |
| `401` | Thiếu hoặc sai chữ ký, hoặc chữ ký quá cũ |
| `404` | Chưa biết `sessionId`. Gửi lại sau |
| `503` | Database chưa sẵn sàng. Gửi lại sau |

`POST /internal/payments` nhận `{ transactionId, amount }`, tối đa 1.000.000.000.000 ₫ như cổng thanh toán, trả `200` với `{ paymentId, checkoutUrl }`. Gửi lại cùng giao dịch thì nhận cùng phiên; khác số tiền thì `422 IDEMPOTENCY_KEY_REUSED`; cổng thanh toán không trả lời thì `503`, gửi lại đúng request đó.

### 4.7 API của payment-simulator

Cổng 8090, header `X-Api-Key` bắt buộc. payment-service gọi; người dùng chỉ mở `checkoutUrl`.

| Method | Path | Mô tả |
|---|---|---|
| POST | `/api/v1/checkout-sessions` | `{ reference, amount }` → phiên thanh toán `PENDING`, có `checkoutUrl` |
| POST | `/api/v1/payouts` | `{ reference, amount, bankAccount: { bankCode, accountNumber, accountName } }` → `SUCCEEDED` hoặc `FAILED` ngay |
| GET | `/api/v1/payments/{reference}` | Trạng thái của phiên thanh toán hoặc lệnh chi hộ |
| GET | `/api/v1/settlements/{date}` | File CSV các giao dịch có kết quả trong ngày đó, giờ Việt Nam |

`reference` dài tối đa 64 ký tự, gồm chữ, số và `-`. Ba đường đầu trả cùng một dạng:

```json
{
  "id": "sess_9f8e7d",
  "reference": "0193f2a4-8d00-7f11-a1b2-c3d4e5f60718",
  "providerRef": "SIM-20261222-1b9c04f7a2e5",
  "direction": "PAYIN",
  "amount": { "amount": 500000, "currency": "VND" },
  "status": "PENDING",
  "checkoutUrl": "http://localhost:8090/checkout/sess_9f8e7d",
  "createdAt": "2026-12-22T08:30:00Z"
}
```

Có kết quả thì thêm `completedAt`, thất bại thì thêm `failureReason`. File đối soát:

```csv
provider_ref,reference,direction,amount,currency,status,completed_at
SIM-20261222-1b9c04f7a2e5,0193f2a4-8d00-7f11-a1b2-c3d4e5f60718,PAYIN,500000,VND,SUCCEEDED,2026-12-22T08:31:00Z
```

---

## 5. Versioning và tương thích

- Thay đổi **không phá vỡ** (thêm trường optional, thêm endpoint) thì giữ `v1`.
- Thay đổi **phá vỡ** (đổi tên/xóa trường, đổi nghĩa) thì tạo `v2`, chạy song song `v1` ít nhất một release.
- Client phải **bỏ qua trường lạ** (tolerant reader).
