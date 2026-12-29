# Roadmap

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **Phương pháp** | Iterative, mỗi milestone khoảng 1–2 tuần (part-time) |

---

## 1. Milestones

```mermaid
gantt
    title dwallet roadmap (ước lượng)
    dateFormat YYYY-MM-DD
    axisFormat %d/%m
    section Nền tảng
    M0 Thiết kế & tài liệu         :done,    m0, 2026-12-22, 7d
    M1 Skeleton & hạ tầng          :done,    m1, after m0, 10d
    section Lõi tiền tệ
    M2 Ledger, ví & P2P transfer   :done,    m2, after m1, 21d
    M3 Thông báo & event giao dịch :done,    m3, after m2, 7d
    section Tích hợp
    M4 Nạp/Rút, Saga & đối soát    :         m4, after m3, 14d
    section Hoàn thiện
    M5 Observability, hardening    :         m5, after m4, 10d
    M6 K8s, load test, demo        :         m6, after m5, 10d
    section Mở rộng
    M7 Gần với ví thật             :         m7, after m6, 21d
```

| Milestone | Mục tiêu | Deliverables | Exit criteria |
|---|---|---|---|
| **M0: Thiết kế** | Có bộ tài liệu đủ để bắt tay vào code | `docs/` (SRS, SAD, SDD, DB, API, Events, ADR, Security, Test, Ops) | Đã self-review tài liệu, ADR ở trạng thái Accepted |
| **M1: Skeleton** | Khung chạy được end-to-end | CI, Docker Compose với PostgreSQL và Keycloak, module `common`, user-service (tạo và xem hồ sơ), api-gateway | `docker compose up` xong gọi được `GET /api/v1/users/me` qua gateway với token thật |
| **M2: Ledger, ví & P2P** | Lõi tiền tệ đúng đắn, ví tạo đúng luồng thật | user-service (onboarding, PIN, lookup), wallet-service (ledger, posting, sao kê), Outbox/Inbox + DLT, `UserRegistered` → tạo ví, transaction-service (P2P, idempotency, hạn mức) | TC-LED-01..07, 11, TC-CON-01..03, TC-TRX-01..04, 09, TC-SEC-01..03, TC-MSG-01..04 pass. Ví `ACTIVE` ≤ 5 giây sau onboarding. Coverage logic nghiệp vụ ≥ 80% |
| **M3: Thông báo** | Event giao dịch và thông báo | Event `TransactionCompleted`/`Failed`, notification-service + Mailpit, retry topic, replay DLT | Email gửi đúng, không trùng. E2E onboarding → chuyển tiền → 2 email |
| **M4: Nạp/Rút** | Saga với hệ thống ngoài | payment-simulator, payment-service (webhook HMAC, payout), saga topup/withdraw, expiry, recovery job, reconciliation, KYC (chưa KYC thì không chuyển được tiền), hạn mức tháng, xác thực thêm khi vượt ngưỡng, chức năng admin | TC-LED-08..10, TC-CON-05, TC-TRX-05..08, TC-SEC-04, E2E #1–3 pass |
| **M5: Hardening** | Sẵn sàng để demo | OTel tracing, dashboards, alerts, rate limit, masking log, security tests, OWASP checklist | Dashboard hiển thị được một giao dịch từ đầu tới cuối. TC-SEC-*, TC-CON-04 pass |
| **M6: Showcase** | Gây ấn tượng khi review | Helm chart + kind, k6 report, chaos demo, README có GIF demo, sơ đồ cập nhật | NFR-PERF-01 đạt. README hoàn chỉnh |
| **M7: Gần với ví thật** | Dùng được như một ví điện tử phổ thông | Liên kết ngân hàng (giả lập), OTP và gắn thiết bị, mã người nhận có chữ ký, QR nhận tiền, giao diện web | Chuyển tiền bằng QR từ giao diện web, trên thiết bị đã xác minh |

---

## 2. Yêu cầu theo milestone

| Milestone | Yêu cầu trong SRS |
|---|---|
| M1 | FR-AUTH-01..03; phần tạo và xem hồ sơ của FR-USR-01, 02 |
| M2 | FR-USR-01, 02, 03, 05; FR-WAL-01, 02; FR-TRF-01..04; FR-TXN-01, 02 |
| M3 | FR-TRF-05 |
| M4 | FR-USR-04; FR-WAL-03; FR-TOP-01..04; FR-WDR-01..04; FR-ADM-01..03; FR-REC-01..03 |

M4 còn thêm ba luật theo quy định về ví điện tử ([SRS §4](../01-requirements/SRS.md#khác-với-quy-định-ví-điện-tử-việt-nam)); khi bắt đầu M4 sẽ sửa BR-03, BR-04 và thêm yêu cầu, test case tương ứng. M5 và M6 không thêm chức năng. M7 làm sau cùng, yêu cầu chi tiết cũng thêm vào SRS khi bắt đầu.

---

## 3. Definition of Done (cho mỗi tính năng)

- [ ] Code đã merge vào `main` qua PR, CI xanh
- [ ] Unit test và integration test cho logic mới. Coverage không giảm
- [ ] API mới có trong OpenAPI, ví dụ request/response cập nhật trong [API Spec](../05-api/api-specification.md)
- [ ] Event mới có trong [Event Catalog](../06-events/event-catalog.md)
- [ ] Migration Flyway (nếu đổi DB) và cập nhật [Database Design](../04-data/database-design.md)
- [ ] Không log dữ liệu nhạy cảm
- [ ] Có metric và log cho luồng mới
- [ ] Quyết định kiến trúc mới (nếu có) đã ghi thành ADR

## 4. Rủi ro dự án

| Rủi ro | Xác suất | Giảm thiểu |
|---|---|---|
| Ôm đồm quá nhiều, không xong | Cao | Làm theo milestone. Mỗi milestone đều demo được. Cắt các mục *Could* trước |
| Máy local không đủ RAM (Keycloak, Kafka, Grafana stack) | Trung bình | Docker Compose profiles: chỉ bật observability khi cần |
| Sa đà vào hạ tầng, xao nhãng lõi nghiệp vụ | Trung bình | M2 (ledger) là ưu tiên số 1, hạ tầng nâng cao để M5–M6 |
