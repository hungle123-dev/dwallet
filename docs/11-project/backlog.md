# Backlog

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |

Danh sách việc theo thứ tự làm, mỗi dòng là một Pull Request. Mục tiêu và điều kiện hoàn thành của từng milestone nằm ở [Roadmap](roadmap.md). Xong việc nào thì đánh dấu việc đó trong cùng Pull Request.

**Việc tiếp theo:** M4, chuẩn bị transaction-service cho giao dịch nạp và rút.

---

## M1: Skeleton

- [x] CI: build và test mỗi Pull Request, quét secret
- [x] Docker Compose: PostgreSQL (mỗi service một database và user) và Keycloak; kèm `.env.example`
- [x] Keycloak realm import sẵn: client, role `USER`, `ADMIN`, `INTERNAL_SERVICE`, user mẫu (FR-AUTH-01..03)
- [x] Chạy wallet-service với token Keycloak thật
- [x] Module `common`: chuyển phần xử lý lỗi và kiểm token từ wallet-service sang
- [x] user-service: tạo hồ sơ (onboarding) và xem hồ sơ `GET /api/v1/users/me` (FR-USR-01, FR-USR-02)
- [x] api-gateway: định tuyến, kiểm token, chặn `/internal/**`
- [x] Chạy cả hệ thống trong Docker Compose, có smoke test

## M2: Ledger, ví và chuyển tiền

**wallet-service**

- [x] Sổ cái: ghi `TRANSFER`, chống ghi trùng, khóa ví, bút toán không sửa được (FR-TRF-04)
- [x] Xem số dư ví (FR-WAL-01)
- [x] Sao kê, phân trang theo cursor (FR-WAL-02)

**Gửi và nhận event**

- [x] Thêm Kafka vào Docker Compose
- [x] Outbox trong `common`, user-service gửi `UserRegistered`
- [x] Inbox và DLT, wallet-service nhận `UserRegistered` và tự mở ví (FR-USR-01)

**user-service**

- [x] Cập nhật họ tên, ngày sinh (FR-USR-02)
- [x] Đặt, đổi và kiểm PIN, khóa sau 5 lần sai (FR-USR-03)
- [x] Tra người nhận theo số điện thoại, tên đã che (FR-USR-05; giới hạn tần suất làm ở M5)

**transaction-service**

- [x] Khung service: bảng giao dịch, máy trạng thái, lịch sử trạng thái
- [x] Chuyển tiền: tra người nhận, kiểm PIN, gọi wallet-service (FR-TRF-01, FR-TRF-02)
- [x] `Idempotency-Key` (FR-TRF-03)
- [x] Hạn mức mỗi giao dịch và mỗi ngày (FR-TRF-04)
- [x] Timeout, gọi lại và circuit breaker khi gọi service khác, job khôi phục giao dịch treo
- [x] Danh sách và chi tiết giao dịch (FR-TXN-01, FR-TXN-02)

## M3: Thông báo

- [x] transaction-service gửi `TransactionCompleted`, `TransactionFailed`
- [x] Thêm Mailpit vào Docker Compose
- [x] notification-service gửi email, không gửi trùng (FR-TRF-05)
- [x] Retry topic và script gửi lại message từ DLT

## M4: Nạp, rút và đối soát

- [x] Sổ cái: ghi `TOPUP_CREDIT`
- [x] Sổ cái: giữ tiền, hoàn tiền, quyết toán lần rút và phí
- [x] payment-simulator
- [x] payment-service: tạo phiên thanh toán, nhận webhook có chữ ký (FR-TOP-02)
- [x] Sổ cái: nhận lệnh cộng tiền, quyết toán và hoàn tiền qua Kafka
- [ ] transaction-service: chuẩn bị cho giao dịch nạp và rút (loại, trạng thái, inbox)
- [ ] Luồng nạp tiền, gồm cả hết hạn và thanh toán đến muộn (FR-TOP-01, FR-TOP-03, FR-TOP-04)
- [x] KYC giả lập (FR-USR-04), gửi email kết quả; mỗi service có DLT riêng
- [x] Chưa KYC thì không chuyển được tiền; thêm hạn mức tháng (BR-04, BR-13)
- [x] Bỏ xác thực khuôn mặt giả lập: làm rối luồng chuyển tiền mà không phục vụ mục tiêu học tập
- [ ] payment-service: chi hộ, gửi lại khi cổng thanh toán không trả lời
- [ ] Luồng rút tiền, hoàn tiền khi chi hộ thất bại; khôi phục giao dịch nạp và rút bị treo (FR-WDR-01..04, FR-REC-03)
- [ ] Job kiểm bất biến sổ cái (FR-REC-02)
- [ ] Đối soát hằng ngày (FR-REC-01)
- [ ] Admin: khóa ví, audit log (FR-WAL-03, FR-ADM-03)
- [ ] Admin: tìm và đảo giao dịch (FR-ADM-01, FR-ADM-02)

## M5: Hardening

- [ ] Tracing xuyên REST và Kafka
- [ ] Metric, dashboard và cảnh báo
- [ ] Gateway: giới hạn tần suất (thêm Redis; gồm tra số điện thoại và chuyển tiền, FR-USR-05), giới hạn body 64 KB, `X-Request-Id`, CORS, gom Swagger
- [ ] Che dữ liệu nhạy cảm trong log
- [ ] Tách user database chạy migration và user của ứng dụng
- [ ] Bộ test bảo mật, chạy 2 instance wallet-service

## M6: Showcase

- [ ] Helm chart, chạy trên kind
- [ ] Load test bằng k6, ghi kết quả vào README
- [ ] Demo tắt wallet-service giữa lúc load test, chứng minh không sai tiền
- [ ] README hoàn chỉnh, có GIF demo

## M7: Gần với ví thật

- [ ] Liên kết tài khoản ngân hàng (giả lập)
- [ ] Xác minh số điện thoại bằng OTP, gắn thiết bị
- [ ] Tra người nhận trả về mã có chữ ký, chuyển tiền dùng mã này để không phải tra số điện thoại lần nữa
- [ ] Mã QR nhận tiền
- [ ] Giao diện web
