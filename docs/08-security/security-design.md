# Security Design

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **Tham chiếu** | OWASP API Security Top 10 (2023), STRIDE |

---

## 1. Tài sản cần bảo vệ

| Tài sản | Mức độ | Lý do |
|---|---|---|
| Số dư và sổ cái | 🔴 Critical | Sai lệch đồng nghĩa với mất tiền |
| Access/refresh token | 🔴 Critical | Chiếm được token là chiếm được tài khoản |
| PIN giao dịch | 🔴 Critical | Lớp xác nhận cuối cùng trước khi chuyển tiền |
| Webhook secret, client secret | 🔴 Critical | Có secret là giả mạo được "thanh toán thành công" |
| Số CCCD, thông tin ngân hàng | 🟠 High | Dữ liệu cá nhân (PII) |
| Email, SĐT, lịch sử giao dịch | 🟡 Medium | Quyền riêng tư |

## 2. Ranh giới tin cậy (Trust boundaries)

```mermaid
flowchart LR
    subgraph internet [Untrusted: Internet]
        C[Client]
        P[Payment provider]
    end
    subgraph dmz [Edge]
        GW[api-gateway]
    end
    subgraph internal [Trusted network]
        S[Services]
        DB[(DBs)]
        K{{Kafka}}
    end
    C -- "TLS + JWT" --> GW
    P -- "TLS + HMAC" --> GW
    GW -- "JWT forwarded" --> S
    S -- "Client-credentials JWT" --> S
    S --> DB & K
```

Nguyên tắc **Zero-trust nhẹ**: service **không tin** gateway một cách mù quáng. Mỗi service tự kiểm tra JWT.

## 3. Authentication và Authorization

| Kịch bản | Cơ chế |
|---|---|
| User → API | OIDC Authorization Code + PKCE. Access token 5 phút, refresh token 30 phút (rotation bật) |
| Service → Service | OAuth2 Client Credentials. Service account có realm role `INTERNAL_SERVICE`. Token được cache tới khi gần hết hạn |
| Payment provider → Webhook | HMAC-SHA256 + timestamp (chống replay 5 phút) + dedupe `provider_event_id` |
| Admin | Role `ADMIN`. Nên bật MFA (OTP) trong Keycloak |

**Quy tắc authorization (chống BOLA, API1:2023):**
- `userId` **luôn** lấy từ token (claim `sub`), **không bao giờ** từ path hay body ở API của user.
- Truy vấn tài nguyên luôn kèm điều kiện sở hữu của user đang đăng nhập.
- Không tìm thấy, hoặc không thuộc về user, đều trả `404` để không tiết lộ là tài nguyên có tồn tại.
- `/internal/**`: gateway trả `404`, service yêu cầu `ROLE_INTERNAL_SERVICE`.
- `/api/v1/admin/**`: yêu cầu `ROLE_ADMIN`.

**Quyền mặc định của mọi service**

| Đường dẫn | Ai được gọi |
|---|---|
| `/actuator/health`, `/actuator/prometheus` | Không cần token |
| Tài liệu API (Swagger) | Không cần token. Không liệt kê `/internal/**` |
| `/api/v1/payments/webhooks/**` | Không cần token, kiểm bằng chữ ký HMAC |
| `/internal/**` | `INTERNAL_SERVICE` |
| `/api/v1/admin/**` | `ADMIN` |
| `/api/**` | `USER` |
| Mọi đường dẫn khác | Chặn |

Service kiểm cả `aud` của token, để token cấp cho ứng dụng khác trong cùng realm không dùng được ở đây. Người dùng đăng nhập bằng Authorization Code + PKCE; cách lấy token bằng mật khẩu chỉ bật ở môi trường dev.

## 4. Bảo vệ dữ liệu

| Dữ liệu | Biện pháp |
|---|---|
| Mật khẩu | Do Keycloak quản lý (PBKDF2/Argon2) |
| PIN | BCrypt cost 10: PIN chỉ có 1 triệu khả năng nên cost cao hơn không cứu được, thứ bảo vệ là khóa. Sai 5 lần khóa 30 phút. So sánh constant-time (do BCrypt đảm bảo) |
| Số CCCD | AES-256-GCM + HMAC-SHA256 để tra trùng, hai khóa riêng lấy từ biến môi trường. Phải băm có khóa: chỉ có 12 chữ số nên băm thường dò ra được. Chưa có cách xoay khóa: đổi khóa mã hóa thì hồ sơ đang chờ không duyệt được, đổi khóa băm thì không phát hiện được số trùng với hồ sơ cũ, và user đã KYC không xác thực khuôn mặt được nữa |
| Dữ liệu khuôn mặt (chuỗi giả lập) | Chỉ lưu HMAC-SHA256 |
| Mã xác thực khuôn mặt | Ngẫu nhiên 256 bit, chỉ lưu HMAC-SHA256, hạn 5 phút, dùng một lần. Gắn với user và chỉ có tác dụng khi kèm PIN đúng |
| Số tài khoản ngân hàng | Database chỉ lưu dạng đã che (`******6789`). Số đầy đủ chỉ đi trong lệnh `RequestPayout`, mã hóa AES-256-GCM (kể cả trong outbox và Kafka); payment-service giải mã lúc gọi cổng thanh toán |
| Email | Ngoài `user_db` còn có bản sao trong `transactions` (giữ vĩnh viễn), `notifications` (90 ngày), `outbox` (7 ngày) và Kafka (7 ngày, DLT 30 ngày) để gửi thông báo. Không có trong API công khai và log. Yêu cầu xóa dữ liệu phải xử lý cả các nơi này |
| Truyền tải | TLS ở edge. Mạng nội bộ chạy plain trong local, mTLS là hướng mở rộng (service mesh) |
| Log | **Masking filter** (Logback): `pin`, `password`, `token`, `authorization`, `idNumber`, `accountNumber` → `***` |

## 5. Bảo vệ API

| Biện pháp | Chi tiết |
|---|---|
| Rate limiting | Gateway, Redis token bucket: 20 req/s mỗi user. Giao dịch: 10/phút mỗi user. Lookup SĐT: 10/phút. Webhook: theo IP |
| Input validation | Jakarta Bean Validation trên DTO. Giới hạn kích thước body 64KB |
| Mass assignment (API3) | DTO tách biệt entity. Chỉ map trường được phép |
| Idempotency | Chống replay request do client gửi lại |
| CORS | Whitelist origin của web client |
| Security headers | `X-Content-Type-Options`, `Strict-Transport-Security`, `Cache-Control: no-store` cho response tài chính |
| Lỗi | Không trả stack trace. Chỉ trả Problem Details kèm `traceId` |

## 6. STRIDE Threat Model

| Threat | Ví dụ | Giảm thiểu |
|---|---|---|
| **S**poofing | Giả webhook "thanh toán thành công" | HMAC + timestamp + dedupe. Đối soát hằng ngày |
| **S**poofing | Gọi trực tiếp `/internal/postings` | Gateway chặn. Service yêu cầu role `INTERNAL_SERVICE`. Network policy |
| **T**ampering | Sửa số tiền trong request đã gửi lại với cùng key | `request_hash`, khác hash thì trả `IDEMPOTENCY_KEY_REUSED` |
| **T**ampering | Sửa bút toán trong DB | Trigger append-only, quyền DB tối thiểu, job kiểm bất biến |
| **R**epudiation | User chối đã chuyển tiền | Chỉ tạo giao dịch khi PIN đúng, lưu lịch sử trạng thái. Sổ cái bất biến |
| **R**epudiation | Admin đảo giao dịch không rõ lý do | `admin_audit_log` bắt buộc có `reason` |
| **I**nformation disclosure | Dò SĐT để lấy tên người dùng | Tên đã che + rate limit |
| **I**nformation disclosure | Xem giao dịch của người khác (BOLA) | Kiểm tra sở hữu, trả 404 |
| **D**enial of service | Spam API chuyển tiền | Rate limit (M5), circuit breaker |
| **D**enial of service | Brute-force PIN | Khóa sau 5 lần |
| **E**levation of privilege | User gọi API admin | RBAC tại gateway **và** service |

## 7. OWASP API Security Top 10 (2023): Checklist

| # | Rủi ro | Biện pháp trong dwallet | ✅ |
|---|---|---|---|
| API1 | Broken Object Level Authorization | `userId` từ token, query kèm owner | ☐ |
| API2 | Broken Authentication | Keycloak, token ngắn hạn, PKCE | ☐ |
| API3 | Broken Object Property Level Authorization | DTO riêng, không trả trường nhạy cảm | ☐ |
| API4 | Unrestricted Resource Consumption | Rate limit, giới hạn `limit` ≤ 100, body ≤ 64KB | ☐ |
| API5 | Broken Function Level Authorization | RBAC `ADMIN`, role `INTERNAL_SERVICE` | ☐ |
| API6 | Unrestricted Access to Sensitive Business Flows | Hạn mức, PIN, rate limit giao dịch | ☐ |
| API7 | SSRF | Không nhận URL từ user. Webhook URL cấu hình tĩnh | ☐ |
| API8 | Security Misconfiguration | Actuator chỉ expose `health`, `prometheus`. Không dùng secret mặc định | ☐ |
| API9 | Improper Inventory Management | OpenAPI sinh tự động, versioning `/v1` | ☐ |
| API10 | Unsafe Consumption of APIs | Verify webhook, validate response của provider, timeout | ☐ |

## 8. Quản lý secret và supply chain

- Secret qua biến môi trường. File `.env` nằm trong `.gitignore`, repo có `.env.example`.
- K8s: `Secret` (hướng mở rộng: External Secrets / Vault).
- CI: **Dependabot**, **OWASP Dependency-Check** hoặc **Trivy** (scan dependency và image), **gitleaks** (chống commit secret).
- Image: base `eclipse-temurin:25-jre-alpine` hoặc distroless, chạy user non-root.
