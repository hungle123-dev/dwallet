# Software Requirements Specification (SRS)

| | |
|---|---|
| **Dự án** | dwallet: Digital Wallet Platform |
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **Chuẩn tham khảo** | ISO/IEC/IEEE 29148 (rút gọn) |

---

## 1. Giới thiệu

### 1.1 Mục đích
Tài liệu này mô tả yêu cầu chức năng, yêu cầu phi chức năng và quy tắc nghiệp vụ của nền tảng ví điện tử **dwallet**. Đây là nguồn tham chiếu cho thiết kế ([SAD](../02-architecture/architecture.md), [SDD](../03-design/service-design.md)) và kiểm thử ([Test Strategy](../09-testing/test-strategy.md)).

### 1.2 Phạm vi
dwallet cho phép người dùng cá nhân:
- mở ví VND,
- nạp tiền từ nguồn bên ngoài,
- chuyển tiền cho người dùng khác,
- rút tiền về tài khoản ngân hàng,
- tra cứu lịch sử giao dịch.

Quản trị viên có thể tra cứu, khóa ví, đảo giao dịch và xem báo cáo đối soát.

> ⚠️ Đây là **dự án học tập / portfolio**. Hệ thống **không xử lý tiền thật**. Cổng thanh toán và KYC đều là **giả lập**.

### 1.3 Định nghĩa
Xem [Glossary](../glossary.md).

### 1.4 Tài liệu tham chiếu
- [Software Architecture Document](../02-architecture/architecture.md)
- [API Specification](../05-api/api-specification.md)
- [Architecture Decision Records](../07-adr/README.md)

---

## 2. Mô tả tổng quan

### 2.1 Bối cảnh sản phẩm

```mermaid
flowchart LR
    U((End User)) -->|App / Web| DW[dwallet]
    A((Admin)) -->|Admin API| DW
    DW <-->|Thanh toán, chi hộ, webhook| PG[Payment Provider<br/>giả lập]
    DW -->|Email| MAIL[Mail server<br/>Mailpit]
    DW <-->|OIDC| IDP[Keycloak]
```

### 2.2 Tác nhân (Actors)

| Actor | Mô tả |
|---|---|
| **End User** | Cá nhân sở hữu ví, thực hiện giao dịch. |
| **Admin / Operator** | Nhân viên vận hành: tra cứu, khóa ví, đảo giao dịch, xem đối soát. |
| **Payment Provider** | Hệ thống bên ngoài (giả lập) xử lý thanh toán khi nạp tiền và chi hộ (payout) khi rút tiền. Gửi kết quả qua webhook. |
| **Identity Provider** | Keycloak: quản lý tài khoản đăng nhập, cấp token. |
| **Scheduler** | Tác nhân hệ thống chạy job định kỳ: hết hạn giao dịch, đối soát, khôi phục giao dịch treo. |

### 2.3 Giả định và ràng buộc

| ID | Nội dung |
|---|---|
| C-01 | Chỉ hỗ trợ một loại tiền: **VND**. Kiến trúc vẫn chừa trường `currency` để mở rộng. |
| C-02 | Số tiền là **số nguyên** (đồng). Không dùng kiểu số thực. |
| C-03 | Triển khai một region. Không yêu cầu multi-region. |
| C-04 | Payment provider và KYC là giả lập, nhưng luồng giao tiếp giống tích hợp thật. |
| C-05 | Backend dùng Java 25 (LTS) + Spring Boot 4.2. Mỗi service có database riêng. |
| C-06 | Múi giờ lưu trữ: UTC. Múi giờ hiển thị và tính hạn mức ngày, tháng: `Asia/Ho_Chi_Minh`. |

---

## 3. Yêu cầu chức năng

Độ ưu tiên theo MoSCoW: **M** = Must, **S** = Should, **C** = Could.

### 3.1 Xác thực và hồ sơ người dùng (AUTH / USR)

| ID | Yêu cầu | Ưu tiên | Tiêu chí chấp nhận |
|---|---|---|---|
| FR-AUTH-01 | Người dùng đăng ký tài khoản bằng email, số điện thoại và mật khẩu (qua Keycloak). | M | Đăng ký xong có thể đăng nhập và nhận access token (JWT). |
| FR-AUTH-02 | Người dùng đăng nhập theo OIDC Authorization Code + PKCE. | M | Token hợp lệ được gateway chấp nhận. Token hết hạn bị từ chối với `401`. |
| FR-AUTH-03 | Người dùng làm mới token và đăng xuất. | M | Sau khi logout, refresh token không còn dùng được. |
| FR-USR-01 | Sau lần đăng nhập đầu, client gọi *onboarding* để tạo hồ sơ. Hệ thống tự động tạo ví. | M | Có `UserRegistered`, sau đó ví ở trạng thái `ACTIVE` với số dư 0 trong ≤ 5 giây. Gọi lại onboarding không tạo thêm ví. |
| FR-USR-02 | Người dùng xem và cập nhật hồ sơ (họ tên, ngày sinh). | M | Không cho đổi email/SĐT qua API này. Đã KYC thì không đổi được tên. |
| FR-USR-03 | Người dùng thiết lập và đổi **PIN giao dịch** 6 số. | M | PIN được hash. Đổi PIN phải nhập PIN cũ. |
| FR-USR-04 | Người dùng nộp thông tin KYC (họ tên, số CCCD, dữ liệu khuôn mặt giả lập). | M | Trạng thái `PENDING` → `VERIFIED`/`REJECTED`. Bản giả lập tự duyệt sau 10 giây nếu số CCCD đủ 12 chữ số và chưa xác minh cho ai khác; còn lại thì từ chối, được nộp lại. Người dùng nhận email kết quả. |
| FR-USR-05 | Tra cứu người nhận theo số điện thoại, trả về tên **đã che**. | M | Ví dụ: `Nguyễn V*** A`. Có rate limit chống dò số. |
| FR-USR-06 | Người dùng đã KYC xác thực lại khuôn mặt (giả lập) để làm giao dịch lớn (BR-14). | M | Khớp dữ liệu lúc KYC thì nhận một mã dùng một lần, hạn 5 phút. Không khớp trả `FACE_NOT_MATCHED`. |

### 3.2 Ví (WAL)

| ID | Yêu cầu | Ưu tiên | Tiêu chí chấp nhận |
|---|---|---|---|
| FR-WAL-01 | Người dùng xem số dư ví. | M | Số dư khớp tổng bút toán của ví. |
| FR-WAL-02 | Người dùng xem **sao kê** (danh sách bút toán): thời gian, loại, số tiền, số dư sau giao dịch, mô tả. | M | Phân trang theo cursor, mặc định 20 dòng, tối đa 100. Lọc theo khoảng thời gian. |
| FR-WAL-03 | Admin khóa và mở khóa ví. | M | Ví bị khóa không chuyển, không nhận chuyển khoản, không bắt đầu nạp hay rút được (BR-08). |

### 3.3 Chuyển tiền P2P (TRF)

| ID | Yêu cầu | Ưu tiên | Tiêu chí chấp nhận |
|---|---|---|---|
| FR-TRF-01 | Người dùng chuyển tiền tới người dùng khác theo **số điện thoại**, kèm nội dung (≤ 140 ký tự). | M | Thành công thì người gửi bị trừ và người nhận được cộng **trong cùng một DB transaction**. |
| FR-TRF-02 | Mỗi giao dịch chuyển tiền phải xác nhận bằng PIN. | M | Sai PIN trả `INVALID_PIN`. Sai 5 lần liên tiếp trả `PIN_LOCKED` (BR-07). |
| FR-TRF-03 | API chuyển tiền phải **idempotent** theo `Idempotency-Key`. | M | Gửi lại cùng key và cùng payload thì nhận lại cùng kết quả, chỉ trừ tiền một lần. Cùng key mà khác payload trả `422 IDEMPOTENCY_KEY_REUSED`. |
| FR-TRF-04 | Kiểm tra KYC, xác thực khuôn mặt, hạn mức, số dư, trạng thái ví trước khi chuyển. | M | Lỗi trả mã rõ ràng: `KYC_REQUIRED`, `FACE_CHECK_REQUIRED`, `LIMIT_EXCEEDED`, `INSUFFICIENT_FUNDS`, `WALLET_LOCKED`... |
| FR-TRF-05 | Cả người gửi và người nhận nhận email thông báo khi giao dịch hoàn tất. | S | Email gửi trong ≤ 30 giây, không gửi trùng. |

### 3.4 Nạp tiền (TOP)

| ID | Yêu cầu | Ưu tiên | Tiêu chí chấp nhận |
|---|---|---|---|
| FR-TOP-01 | Người dùng tạo yêu cầu nạp tiền và nhận `checkoutUrl` của cổng thanh toán. | M | Giao dịch ở trạng thái `AWAITING_PAYMENT`. Chưa KYC thì trả `KYC_REQUIRED`. |
| FR-TOP-02 | Hệ thống nhận kết quả từ cổng thanh toán qua **webhook** có chữ ký. | M | Webhook sai chữ ký bị từ chối `401`. Webhook trùng không cộng tiền hai lần. |
| FR-TOP-03 | Khi thanh toán thành công, ví được cộng tiền và giao dịch chuyển `COMPLETED`. | M | Ledger: DEBIT `SYSTEM_TOPUP_SETTLEMENT`, CREDIT ví user. |
| FR-TOP-04 | Yêu cầu nạp không được thanh toán trong 15 phút thì chuyển `EXPIRED`. | M | Nếu webhook thành công đến muộn sau khi đã `EXPIRED`, hệ thống **vẫn cộng tiền** (BR-10). |

### 3.5 Rút tiền (WDR)

| ID | Yêu cầu | Ưu tiên | Tiêu chí chấp nhận |
|---|---|---|---|
| FR-WDR-01 | Người dùng đã KYC `VERIFIED` rút tiền về tài khoản ngân hàng (thông tin giả lập), xác nhận bằng PIN. | M | Chưa KYC thì trả `KYC_REQUIRED`. |
| FR-WDR-02 | Khi tạo yêu cầu rút, hệ thống **tạm giữ** (hold) số tiền rút cộng phí. | M | Số dư ví giảm ngay, tiền chuyển vào `SYSTEM_WITHDRAW_SUSPENSE`. |
| FR-WDR-03 | Chi hộ thành công thì giao dịch `COMPLETED`, phí ghi vào `SYSTEM_FEE_REVENUE`. | M | Ledger cân bằng. |
| FR-WDR-04 | Chi hộ thất bại thì **hoàn tiền** (compensation) về ví, giao dịch `FAILED`. | M | Số dư ví trở về như trước khi rút. Người dùng nhận email thông báo. |

### 3.6 Lịch sử giao dịch (TXN)

| ID | Yêu cầu | Ưu tiên | Tiêu chí chấp nhận |
|---|---|---|---|
| FR-TXN-01 | Người dùng xem danh sách giao dịch của mình, lọc theo loại, trạng thái, thời gian. | M | Chỉ thấy giao dịch của chính mình (chống BOLA). |
| FR-TXN-02 | Người dùng xem chi tiết một giao dịch và lịch sử trạng thái của nó. | M | Trả về danh sách chuyển trạng thái kèm thời điểm. |

### 3.7 Quản trị và đối soát (ADM / REC)

| ID | Yêu cầu | Ưu tiên | Tiêu chí chấp nhận |
|---|---|---|---|
| FR-ADM-01 | Admin tìm kiếm giao dịch theo ID, user, trạng thái, khoảng thời gian. | M | Chỉ role `ADMIN` truy cập được. |
| FR-ADM-02 | Admin **đảo** một giao dịch P2P đã `COMPLETED`, kèm lý do bắt buộc. | S | Tạo posting ngược chiều, giao dịch gốc chuyển `REVERSED`. Không cho đảo nếu người nhận không đủ số dư. |
| FR-ADM-03 | Mọi thao tác admin đều được ghi audit log (ai, lúc nào, làm gì, lý do). | M | Audit log không sửa và không xóa được qua API. |
| FR-REC-01 | Job đối soát hằng ngày (01:00 giờ VN) so sánh giao dịch nạp/rút với báo cáo của payment provider. | S | Sinh báo cáo: số khớp, số lệch, danh sách lệch. Có lệch thì phát cảnh báo. |
| FR-REC-02 | Job kiểm tra **bất biến sổ cái** (tổng DEBIT = tổng CREDIT, số dư = tổng bút toán). | M | Có vi phạm thì log mức `ERROR` và metric `ledger_invariant_violations` > 0. |
| FR-REC-03 | Job khôi phục giao dịch treo: giao dịch ở trạng thái trung gian quá 5 phút được kiểm tra lại với service liên quan. | M | Không có giao dịch nào treo vô thời hạn. |

---

## 4. Quy tắc nghiệp vụ (Business Rules)

| ID | Quy tắc |
|---|---|
| BR-01 | Ví người dùng **không bao giờ có số dư âm**. |
| BR-02 | Số tiền tối thiểu mỗi giao dịch: **1.000 ₫**. |
| BR-03 | Hạn mức chuyển và rút mỗi giao dịch: **20.000.000 ₫**. |
| BR-04 | Hạn mức chuyển và rút (theo giờ VN): **50.000.000 ₫** mỗi ngày, **100.000.000 ₫** mỗi tháng. Nạp tiền không tính vào hai hạn mức này. |
| BR-05 | Chuyển P2P miễn phí. Rút tiền mất phí cố định **3.300 ₫** mỗi giao dịch. |
| BR-06 | Không được chuyển tiền cho chính mình. |
| BR-07 | Nhập sai PIN 5 lần liên tiếp thì khóa PIN **30 phút**. Nhập đúng thì bộ đếm reset. |
| BR-08 | Ví bị khóa (`LOCKED`) không chuyển tiền, không nhận chuyển khoản P2P, không bắt đầu nạp hay rút được, nhưng vẫn xem được số dư. Những khoản hệ thống **buộc phải ghi** vẫn được ghi vào ví khóa: hoàn tiền của lệnh rút thất bại, tiền nạp mà cổng thanh toán đã thu (BR-10), và đảo giao dịch của admin. |
| BR-09 | `Idempotency-Key` có hiệu lực **24 giờ** cho mỗi user. |
| BR-10 | Tiền đã thực nhận từ cổng thanh toán **luôn phải được ghi có** cho người dùng, kể cả khi yêu cầu nạp đã hết hạn. |
| BR-11 | Bút toán sổ cái **không bao giờ bị sửa hay xóa**. Mọi điều chỉnh đều thực hiện bằng posting đảo. |
| BR-12 | Giao dịch chỉ được đảo trong vòng **30 ngày** kể từ khi hoàn tất. |
| BR-13 | Chưa KYC thì không nạp, chuyển hay rút được (`KYC_REQUIRED`). Vẫn mở ví, xem ví và nhận chuyển khoản được. |
| BR-14 | Chuyển hoặc rút trên **10.000.000 ₫**, hoặc làm tổng trong ngày vượt **20.000.000 ₫**, thì phải kèm xác thực khuôn mặt (giả lập). Mỗi lần xác thực dùng cho một giao dịch, trong vòng **5 phút**. |

### Khác với quy định ví điện tử Việt Nam

[Hạn mức tháng](https://thuvienphapluat.vn/phap-luat-doanh-nghiep/bai-viet/han-muc-giao-dich-qua-vi-dien-tu-trong-trung-gian-thanh-toan-toi-da-len-den-100-trieu-tu-ngay-17-7-2024-8787.html) ở BR-04, luật KYC ở BR-13 và ngưỡng ở BR-14 lấy theo quy định. Các con số còn lại ở BR-02..BR-05 và BR-07 là dự án tự đặt. So với quy định hiện hành (tra tháng 12/2026 qua các bài tóm tắt, chưa đối chiếu văn bản gốc), hệ thống còn khác những điểm sau:

| Quy định | dwallet hiện nay | Sẽ làm |
|---|---|---|
| Chỉ được giao dịch sau khi đối chiếu giấy tờ và sinh trắc học, [từ 1/1/2025](https://thuvienphapluat.vn/chinh-sach-phap-luat-moi/vn/ho-tro-phap-luat/chinh-sach-moi/67521/tu-01-01-2025-chi-duoc-chuyen-tien-trong-vi-dien-tu-khi-da-xac-thuc-sinh-trac-hoc). Mở ví cũng cần sinh trắc học, [từ 1/1/2026](https://vietstock.vn/2025/11/tu-1-1-2026-muon-mo-vi-dien-tu-phai-xac-minh-thong-tin-sinh-trac-hoc-757-1370740.htm) | Chưa KYC thì không chuyển được tiền, nhưng ví vẫn mở ngay khi onboarding và nhận được tiền. KYC là giả lập: không đối chiếu giấy tờ thật | Không |
| Giao dịch trên 10 triệu ₫, hoặc cộng dồn trên 20 triệu ₫ một ngày, phải [xác thực sinh trắc học](https://sbv.gov.vn/en/w/sbv624798) | Có bước xác thực thêm đúng ngưỡng này, nhưng chỉ so một chuỗi thay cho dữ liệu khuôn mặt | Không |
| Ví phải [liên kết với tài khoản ngân hàng](https://thuvienphapluat.vn/chinh-sach-phap-luat-moi/vn/ho-tro-phap-luat/chinh-sach-moi/67503/quy-dinh-ve-lien-ket-vi-dien-tu-voi-tai-khoan-ngan-hang-tu-ngay-17-7-2024) của chính chủ | Không có liên kết | M7: liên kết ngân hàng giả lập |

---

## 5. Yêu cầu phi chức năng (NFR)

| ID | Nhóm | Yêu cầu | Cách đo |
|---|---|---|---|
| NFR-PERF-01 | Hiệu năng | API chuyển tiền P2P: p95 ≤ **300 ms**, p99 ≤ **800 ms** ở tải **100 TPS** trên môi trường local/CI chuẩn. | k6 load test |
| NFR-PERF-02 | Hiệu năng | API đọc (số dư, sao kê): p95 ≤ **100 ms**. | k6 |
| NFR-CONS-01 | Nhất quán | Trong mọi kịch bản, kể cả lỗi mạng, crash service hay message trùng, **tổng tiền toàn hệ thống được bảo toàn** và không ví nào âm. | Test đồng thời, chaos test, job FR-REC-02 |
| NFR-CONS-02 | Nhất quán | Dữ liệu giữa các service đạt nhất quán (eventual consistency) trong ≤ **5 giây** ở điều kiện bình thường. | Integration test |
| NFR-AVAIL-01 | Sẵn sàng | Một service phụ (notification, payment) bị lỗi không làm hỏng chuyển tiền P2P. | Chaos test: tắt service |
| NFR-REL-01 | Tin cậy | Không mất event: mọi event nghiệp vụ được ghi qua outbox, giao at-least-once. | Test: kill service giữa chừng |
| NFR-SEC-01 | Bảo mật | Mọi API public đều yêu cầu JWT hợp lệ, trừ webhook (dùng chữ ký HMAC). | Security test |
| NFR-SEC-02 | Bảo mật | Không log dữ liệu nhạy cảm (PIN, token, số CCCD đầy đủ). | Review + test log |
| NFR-SEC-03 | Bảo mật | Đáp ứng checklist **OWASP API Security Top 10**. | Xem [Security Design](../08-security/security-design.md) |
| NFR-OBS-01 | Quan sát | Mọi request có `traceId`, truy vết xuyên suốt qua REST và Kafka. | Grafana Tempo |
| NFR-OBS-02 | Quan sát | Có dashboard nghiệp vụ (số giao dịch theo loại/trạng thái, độ trễ saga) và dashboard kỹ thuật. | Grafana |
| NFR-MAINT-01 | Bảo trì | Logic nghiệp vụ có coverage ≥ **80%**. | JaCoCo, CI |
| NFR-MAINT-02 | Bảo trì | Mỗi service build, test và deploy độc lập. | CI pipeline |
| NFR-SCAL-01 | Mở rộng | Service stateless, scale ngang được (≥ 2 instance) mà không sai dữ liệu. | Test chạy 2 instance |
| NFR-PORT-01 | Di động | Toàn bộ hệ thống khởi động bằng **một lệnh** `docker compose up`. | README |

---

## 6. Use case chi tiết

### UC-01: Chuyển tiền P2P

| | |
|---|---|
| **Actor** | End User |
| **Tiền điều kiện** | Đã đăng nhập, đã KYC, ví `ACTIVE`, đã thiết lập PIN |
| **Hậu điều kiện (thành công)** | Ví người gửi giảm X, ví người nhận tăng X, giao dịch `COMPLETED`, hai bên nhận email |
| **Yêu cầu liên quan** | FR-TRF-01..05, FR-USR-06, BR-01..04, BR-06..09, BR-13, BR-14 |

**Luồng chính**
1. User nhập SĐT người nhận. Hệ thống hiển thị tên đã che (FR-USR-05).
2. User nhập số tiền, nội dung, PIN. Client sinh `Idempotency-Key` (UUID).
3. Hệ thống kiểm tra: không tự chuyển cho mình, số tiền hợp lệ, PIN đúng, đã KYC, hạn mức còn, có mã xác thực khuôn mặt nếu cần (BR-14), ví hai bên `ACTIVE`, đủ số dư.
4. Hệ thống ghi sổ: DEBIT ví gửi, CREDIT ví nhận (atomic).
5. Hệ thống trả kết quả `COMPLETED` kèm `transactionId`.
6. Hệ thống gửi email cho cả hai bên (bất đồng bộ).

**Luồng thay thế**
- 3a. Gửi lại cùng `Idempotency-Key` → trả kết quả của lần đầu, không xử lý lại.

**Luồng ngoại lệ**
- 3b. Sai PIN → `INVALID_PIN` (còn N lần thử). Lần thứ 5 → `PIN_LOCKED`.
- 3c. Vượt hạn mức → `LIMIT_EXCEEDED`.
- 3d. Không đủ số dư → `INSUFFICIENT_FUNDS`. Giao dịch được ghi nhận `FAILED`.
- 3e. Chưa KYC → `KYC_REQUIRED`.
- 3f. Vượt ngưỡng BR-14 mà không kèm mã → `FACE_CHECK_REQUIRED`. Client cho user xác thực khuôn mặt (FR-USR-06), rồi gửi lại kèm mã, cùng `Idempotency-Key`.
- 3g. Mã sai, hết hạn hoặc đã dùng → `INVALID_FACE_CHECK`. Làm lại như 3f.
- 4a. wallet-service không phản hồi (timeout) → giao dịch giữ `PROCESSING`, hệ thống retry với cùng reference. Client nhận `202 Accepted` và tra cứu trạng thái sau (FR-REC-03).

### UC-02: Nạp tiền
1. User (đã KYC) nhập số tiền → hệ thống tạo giao dịch `AWAITING_PAYMENT` và trả `checkoutUrl`.
2. User thanh toán trên trang của payment simulator.
3. Simulator gọi webhook → payment-service xác thực chữ ký → phát `PaymentSucceeded`.
4. transaction-service ra lệnh ghi có ví → wallet-service ghi sổ → giao dịch `COMPLETED`.
- Ngoại lệ: quá 15 phút chưa thanh toán → `EXPIRED`. Thanh toán thất bại → `FAILED`.

### UC-03: Rút tiền
1. User (đã KYC) nhập số tiền, tài khoản ngân hàng, PIN.
2. Hệ thống kiểm tra và **giữ tiền** (amount + fee) → trạng thái `FUNDS_HELD`.
3. payment-service gửi lệnh chi hộ → `PAYOUT_PENDING`.
4. Kết quả thành công → quyết toán, `COMPLETED`. Thất bại → hoàn tiền, `FAILED`.

---

## 7. Ngoài phạm vi (Out of scope)

- Xác minh số điện thoại bằng OTP (dự kiến ở M7). Hiện hệ thống tin số người dùng tự khai khi đăng ký; ai khai trước thì giữ số đó.
- Tiền thật, giấy phép trung gian thanh toán, tích hợp ngân hàng thật
- Đa tiền tệ, quy đổi ngoại tệ
- Thanh toán cho merchant, hóa đơn, nạp điện thoại
- Ứng dụng mobile native (giao diện web dự kiến ở M7)
- Hệ thống chống gian lận bằng ML (chỉ có rule-based limit)

---

## 8. Truy vết yêu cầu

Ma trận truy vết từ yêu cầu tới test case nằm tại [Test Strategy, mục 8](../09-testing/test-strategy.md#8-ma-trận-truy-vết-traceability-matrix).
