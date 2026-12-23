# Roadmap & Backlog

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-24 |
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
    M1 Skeleton & hạ tầng          :         m1, after m0, 10d
    section Lõi tiền tệ
    M2 Ledger, ví & P2P transfer   :         m2, after m1, 21d
    M3 Thông báo & event giao dịch :         m3, after m2, 7d
    section Tích hợp
    M4 Nạp/Rút, Saga & đối soát    :         m4, after m3, 14d
    section Hoàn thiện
    M5 Observability, hardening    :         m5, after m4, 10d
    M6 K8s, load test, demo        :         m6, after m5, 10d
```

| Milestone | Mục tiêu | Deliverables | Exit criteria |
|---|---|---|---|
| **M0: Thiết kế** | Có bộ tài liệu đủ để bắt tay vào code | `docs/` (SRS, SAD, SDD, DB, API, Events, ADR, Security, Test, Ops) | Đã self-review tài liệu, ADR ở trạng thái Accepted |
| **M1: Skeleton** | Khung chạy được end-to-end | Maven multi-module, 6 service "hello", `libs/common-*`, Docker Compose (infra), Keycloak realm, gateway route + JWT, CI build/test | `docker compose up` xong gọi được `GET /api/v1/users/me` với token thật |
| **M2: Ledger, ví & P2P** | Lõi tiền tệ đúng đắn, ví tạo đúng luồng thật | user-service (onboarding, PIN, lookup), wallet-service (ledger, posting, sao kê), Outbox/Inbox lib + DLT, `UserRegistered` → tạo ví, transaction-service (P2P, idempotency, hạn mức) | TC-LED-01..07, 09..11, TC-CON-01..03, 05, TC-TRX-01..04, TC-SEC-01..03, TC-MSG-01..04 pass. Ví `ACTIVE` ≤ 5 giây sau onboarding. Coverage domain ≥ 80% |
| **M3: Thông báo** | Event giao dịch và thông báo | Event `TransactionCompleted`/`Failed`, notification-service + Mailpit, retry topic, replay DLT | Email gửi đúng, không trùng. E2E onboarding → chuyển tiền → 2 email |
| **M4: Nạp/Rút** | Saga với hệ thống ngoài | payment-simulator, payment-service (webhook HMAC, payout), saga topup/withdraw, expiry, recovery job, reconciliation, admin reversal | TC-TRX-05..08, E2E #1–3 pass |
| **M5: Hardening** | Sẵn sàng để demo | OTel tracing, dashboards, alerts, rate limit, masking log, security tests, OWASP checklist | Dashboard hiển thị được một giao dịch từ đầu tới cuối. TC-SEC-* pass |
| **M6: Showcase** | Gây ấn tượng khi review | Helm chart + kind, k6 report, chaos demo, README có GIF demo, sơ đồ cập nhật | NFR-PERF-01 đạt. README hoàn chỉnh |

---

## 2. Backlog (Epics → User stories)

Từng story được chia thành task nhỏ (một task là một PR) trong [Task Backlog](backlog.md). Làm theo thứ tự và phụ thuộc ở đó.

Định dạng: **Là** <vai trò>, **tôi muốn** <mục tiêu>, **để** <giá trị>.

### EPIC-01: Platform foundation (M1)
| ID | Story | Ước lượng |
|---|---|---|
| DW-101 | Là dev, tôi muốn có parent POM và multi-module để quản lý version tập trung | S |
| DW-102 | Là dev, tôi muốn có `docker-compose.yml` chạy Postgres, Kafka, Redis, Keycloak, Mailpit bằng một lệnh | M |
| DW-103 | Là dev, tôi muốn có realm Keycloak import sẵn (client, role, user mẫu) | M |
| DW-104 | Là user, tôi muốn gateway định tuyến và kiểm JWT để API được bảo vệ | M |
| DW-105 | Là dev, tôi muốn CI chạy build và test cho mọi PR | S |
| DW-106 | Là dev, tôi muốn `libs/common-core` có `Money`, Problem Details handler và error codes | M |

### EPIC-02: User & Ledger (M2)
| ID | Story | FR |
|---|---|---|
| DW-201 | Là user, tôi muốn onboarding sau khi đăng nhập lần đầu để có hồ sơ | FR-USR-01 |
| DW-202 | Là user, tôi muốn thiết lập PIN để bảo vệ giao dịch | FR-USR-03 |
| DW-203 | Là user, tôi muốn tra người nhận theo SĐT để chắc chắn chuyển đúng người | FR-USR-05 |
| DW-204 | Là hệ thống, tôi muốn có ledger kép với posting idempotent để tiền luôn đúng | ADR-0003 |
| DW-205 | Là user, tôi muốn xem số dư và sao kê | FR-WAL-01, 02 |
| DW-206 | Là user, tôi muốn chuyển tiền P2P an toàn, không bị trừ hai lần | FR-TRF-01..04 |
| DW-207 | Là hệ thống, tôi muốn áp hạn mức ngày, không bị race condition | BR-03, BR-04 |
| DW-208 | Là dev, tôi muốn có bộ test đồng thời để chứng minh ledger đúng | TC-CON-* |

### EPIC-03: Event-driven (M2 + M3)

DW-301, DW-302 và phần DLT của DW-304 làm ở **M2** (M2-50..M2-56), vì ví phải được tạo ngay sau onboarding thì chuyển tiền P2P mới đúng nghiệp vụ. Phần còn lại làm ở M3.

| ID | Story | FR |
|---|---|---|
| DW-301 | Là dev, tôi muốn có thư viện Outbox/Inbox dùng chung | ADR-0005 |
| DW-302 | Là user, tôi muốn ví được tạo tự động sau khi đăng ký | FR-USR-01 |
| DW-303 | Là user, tôi muốn nhận email khi giao dịch hoàn tất | FR-TRF-05 |
| DW-304 | Là operator, tôi muốn message lỗi vào DLT và replay được | Ops RB-03 |

### EPIC-04: Payments & Saga (M4)
| ID | Story | FR |
|---|---|---|
| DW-401 | Là dev, tôi muốn có payment-simulator với chaos flags | ADR-0010 |
| DW-402 | Là user, tôi muốn nạp tiền qua cổng thanh toán | FR-TOP-01..04 |
| DW-403 | Là user (đã KYC), tôi muốn rút tiền về ngân hàng | FR-WDR-01..04 |
| DW-404 | Là user, tôi muốn nộp KYC để tăng hạn mức | FR-USR-04 |
| DW-405 | Là hệ thống, tôi muốn có recovery job để không có giao dịch treo | FR-REC-03 |
| DW-406 | Là admin, tôi muốn đảo giao dịch sai, có audit | FR-ADM-02, 03 |
| DW-407 | Là operator, tôi muốn có báo cáo đối soát hằng ngày | FR-REC-01 |
| DW-408 | Là operator, tôi muốn job kiểm tra bất biến sổ cái | FR-REC-02 |

### EPIC-05: Hardening & Showcase (M5–M6)
| ID | Story |
|---|---|
| DW-501 | Distributed tracing xuyên REST và Kafka |
| DW-502 | Grafana dashboards và alert rules |
| DW-503 | Rate limiting ở gateway |
| DW-504 | Log masking và security test suite |
| DW-601 | Helm chart, deploy lên kind |
| DW-602 | k6 load test + báo cáo kết quả trong README |
| DW-603 | Chaos demo: kill wallet-service khi đang chạy load test, chứng minh không sai tiền |
| DW-604 | *(Could)* Web client tối giản (React/Next.js) |
| DW-605 | *(Could)* Debezium CDC thay polling outbox |

---

## 3. Definition of Done (cho mỗi story)

- [ ] Code đã merge vào `main` qua PR, CI xanh
- [ ] Unit test và integration test cho logic mới. Coverage domain không giảm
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
