# Deployment & Operations

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |

---

## 1. Môi trường

| Môi trường | Mục đích | Hạ tầng |
|---|---|---|
| `local` | Phát triển, chạy service trong IDE, hạ tầng trong Docker | Docker Compose, không profile (container hạ tầng không gắn profile nào) |
| `docker` | Chạy toàn bộ hệ thống trong container | Docker Compose `--profile apps` |
| `ci` | Test tự động | GitHub Actions + Testcontainers |
| `k8s` *(Could)* | Demo triển khai thực tế | kind / minikube + Helm |

## 2. Thành phần Docker Compose

| Container | Image | Port (host) | Ghi chú |
|---|---|---|---|
| postgres | `postgres:17-alpine` | 5432 | Init script tạo 5 DB + 5 user |
| kafka | `apache/kafka` (KRaft) | 9092 | Từ M2. 1 broker cho local |
| redis | `redis:7-alpine` | 6379 | Từ M5 |
| keycloak | `quay.io/keycloak/keycloak` | 8180 | `--import-realm` |
| mailpit | `axllent/mailpit` | 8025 (UI), 1025 (SMTP) | Hộp thư giả, xem email ở `http://localhost:8025` |
| otel-collector | `otel/opentelemetry-collector-contrib` | 4317/4318 | Từ M5 |
| prometheus | `prom/prometheus` | 9090 | Từ M5 |
| tempo | `grafana/tempo` | 3200 | Từ M5 |
| loki | `grafana/loki` | 3100 | Từ M5 |
| grafana | `grafana/grafana` | 3000 | Từ M5. Provision sẵn datasource và dashboard |
| api-gateway … notification-service | build từ source | 8080 | profile `apps`. Trong nhóm này chỉ api-gateway mở cổng ra máy host |
| payment-simulator | build từ source | 8090 | profile `apps`. Mở cổng ra máy host để người dùng vào trang thanh toán |

> Ghi phiên bản image cụ thể (không dùng `latest`) trong `docker-compose.yml` để build lặp lại được.

## 3. Cấu hình

| Nguồn | Ví dụ |
|---|---|
| `common.yaml` trong module `common` | Cấu hình giống nhau ở mọi service: kiểm token, đọc JSON, không ghi dữ liệu của dòng bị lỗi vào log |
| `database.yaml` trong module `common` | Service có API dùng database: chờ kết nối và chờ khóa tối đa 1 giây, readiness. notification-service không dùng |
| `kafka.yaml` trong module `common` | Service gửi hoặc nhận event: địa chỉ Kafka, thời gian chờ khi Kafka chết, đọc từ đầu topic |
| `application.yaml` của từng service | Cấu hình riêng của service đó |
| Biến môi trường | Giá trị khác nhau theo môi trường, ví dụ: `WALLET_DB_URL`, `WALLET_DB_USER`, `WALLET_DB_PASSWORD`, `KEYCLOAK_ISSUER_URI`, `KEYCLOAK_JWKS_URI`, `KAFKA_BOOTSTRAP_SERVERS`, `USER_SERVICE_URL`, `WALLET_SERVICE_URL`, `TRANSACTION_SERVICE_URL`, `TRANSACTION_DB_URL`, `KEYCLOAK_TOKEN_URI`, `TRANSACTION_SERVICE_CLIENT_SECRET`, `USER_DB_URL`, `USER_DB_USER`, `USER_DB_PASSWORD`, `TRANSACTION_DB_USER`, `TRANSACTION_DB_PASSWORD`, `NOTIFICATION_DB_URL`, `NOTIFICATION_DB_USER`, `NOTIFICATION_DB_PASSWORD`, `SMTP_HOST`, `SMTP_PORT`, `SERVER_PORT`, `KYC_ENCRYPTION_KEY`, `KYC_HASH_KEY`, `PAYMENT_DB_URL`, `PAYMENT_DB_USER`, `PAYMENT_DB_PASSWORD`, `PAYMENT_SERVICE_URL`, `SIMULATOR_URL`, `SIMULATOR_API_KEY`, `WEBHOOK_URL`, `WEBHOOK_SECRET`; sẽ thêm `BANK_ACCOUNT_ENCRYPTION_KEY`. Thiếu biến bắt buộc thì service dừng ngay lúc khởi động |
| `.env` (gitignored) | Secret cho Docker Compose. Mẫu ở `.env.example`. Bản mới cần thêm secret thì chạy lại `scripts/init-env.sh`, giá trị cũ giữ nguyên |

Hạn mức khai trong `application.yaml` của transaction-service:

```yaml
dwallet:
  limits:
    per-transaction: 20000000
    daily: 50000000
    monthly: 100000000
```

Khi nâng cấp lên bản có hạn mức tháng (migration V6), dừng hẳn transaction-service cũ rồi mới chạy bản mới: bản cũ chỉ trừ hạn mức ngày.

Khi nâng cấp lên bản bỏ xác thực khuôn mặt, dừng hẳn user-service và transaction-service cũ trước, vì migration V6 của user-service xóa bảng và cột mà bản cũ còn dùng.

Số tiền tối thiểu (1.000 ₫) và luật khóa PIN (5 lần sai, 30 phút) là hằng số trong code.

## 4. CI/CD Pipeline (GitHub Actions)

> Hiện CI mới chạy `./mvnw verify`, smoke test trên Compose và gitleaks. Phần còn lại của sơ đồ là kế hoạch.

```mermaid
flowchart LR
    A[Push / PR] --> B[Build + Unit test]
    B --> C[Integration test<br/>Testcontainers]
    C --> D[Static analysis<br/>SpotBugs]
    D --> E[Security scan<br/>Trivy, gitleaks]
    E --> F{branch = main?}
    F -- no --> G[PR status ✔]
    F -- yes --> H[Build image<br/>Jib / Buildpacks]
    H --> I[Push GHCR<br/>tag = git sha]
    I --> J[E2E trên docker compose]
    J --> K[Deploy k8s<br/>Helm, optional]
```

- Chỉ build service có thay đổi. Phần dùng chung thay đổi thì build tất cả.
- Cache Maven (`actions/setup-java` với `cache: maven`).
- Image tag: `ghcr.io/<owner>/dwallet-<service>:<git-sha>` và `:main`.

## 5. Health, readiness, shutdown

| Endpoint | Dùng cho |
|---|---|
| `/actuator/health/liveness` | K8s livenessProbe |
| `/actuator/health/readiness` | K8s readinessProbe (hiện mới kiểm DB) |
| `/actuator/prometheus` | Prometheus scrape (M5) |

- `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase=30s`: xử lý nốt request và commit Kafka offset trước khi tắt.
- Flyway chạy khi service khởi động (local). Production nên chạy migration như một job riêng.

## 6. Observability

### 6.1 Logs
- JSON (Logback + `logstash-logback-encoder` hoặc structured logging có sẵn của Spring Boot), gồm `timestamp, level, service, traceId, spanId, userId, transactionId, message`.
- Masking dữ liệu nhạy cảm ([Security §4](../08-security/security-design.md#4-bảo-vệ-dữ-liệu)).
- Thu thập: Docker log driver / Promtail → Loki.

### 6.2 Metrics

| Metric | Loại | Labels | Ý nghĩa |
|---|---|---|---|
| `dwallet_transactions_total` | counter | `type, status` | Số giao dịch |
| `dwallet_transaction_duration_seconds` | histogram | `type` | Từ `CREATED` tới trạng thái cuối |
| `dwallet_transactions_in_flight` | gauge | `type, status` | Giao dịch đang dở |
| `dwallet_ledger_postings_total` | counter | `posting_type, result` | |
| `dwallet_ledger_invariant_violations` | gauge | `invariant` | **Phải luôn = 0** |
| `dwallet_outbox_pending` | gauge | `service` | Outbox chưa publish |
| `dwallet_outbox_lag_seconds` | gauge | `service` | Tuổi của bản ghi cũ nhất chưa publish |
| `dwallet_pin_failures_total` | counter | | |
| `http_server_requests_seconds` | (Spring) | `uri, status` | |
| `kafka_consumer_lag` | (exporter) | `group, topic` | |
| `resilience4j_circuitbreaker_state` | (R4j) | `name` | |

### 6.3 Dashboards (Grafana)
1. **Business overview**: TPS theo loại, tỉ lệ thành công, tổng tiền giao dịch theo giờ, giao dịch in-flight.
2. **Ledger health**: invariant violations, posting rate, lock wait time.
3. **Service RED**: Rate, Errors, Duration cho mỗi service.
4. **Messaging**: outbox lag, consumer lag, số message trong DLT.

### 6.4 Alerts

| Alert | Điều kiện | Mức |
|---|---|---|
| `LedgerInvariantViolation` | `dwallet_ledger_invariant_violations > 0` | 🔴 Critical |
| `TransactionsStuck` | Có tx in-flight > 15 phút | 🟠 High |
| `OutboxLagHigh` | `outbox_lag_seconds > 30` trong 5 phút | 🟠 High |
| `KafkaDltNotEmpty` | Có message mới trong `*.dlt` | 🟠 High |
| `ReconciliationMismatch` | Báo cáo đối soát có `mismatched_count > 0` | 🟠 High |
| `HighErrorRate` | 5xx > 2% trong 5 phút | 🟡 Medium |
| `CircuitBreakerOpen` | State = OPEN > 1 phút | 🟡 Medium |

---

## 7. Runbooks

### RB-01: LedgerInvariantViolation 🔴
1. **Dừng ghi sổ**: tắt wallet-service. Giao dịch mới trả `503`, giao dịch dở dang được job làm tiếp khi bật lại.
2. Chạy các query ở [Database §2.3](../04-data/database-design.md#23-truy-vấn-kiểm-tra-bất-biến-dùng-trong-job-fr-rec-02) để xác định account hoặc transaction lệch.
3. Dùng `reference_id` của ledger tx lệch (là id giao dịch) để truy vết trong Tempo và Loki.
4. Tìm và sửa nguyên nhân, rồi sửa sổ bằng lệnh `REVERSAL` (có review của 2 người), **không** sửa trực tiếp bút toán.
5. Viết postmortem.

### RB-02: TransactionsStuck
1. Query: `SELECT id, type, status, updated_at FROM transactions WHERE status NOT IN (...) AND updated_at < now() - interval '15 minutes';`
2. Kiểm tra RecoveryJob có chạy không (log).
3. Kiểm tra service phụ thuộc (wallet, payment) và circuit breaker.
4. Với từng tx: tra bảng `ledger_transactions` theo `reference_id` để biết sổ đã ghi chưa, rồi để RecoveryJob tiếp tục, hoặc xử lý thủ công qua admin API.

### RB-03: KafkaDltNotEmpty
1. Dùng `kafka-console-consumer.sh` xem message trong DLT, offset và header `kafka_dlt-exception-message` (DLT của notification-service: `kafka_exception-message`).
2. Phân loại: bug code (sửa và deploy) hay dữ liệu xấu (ghi nhận, bỏ qua có lý do).
3. Sửa xong thì gửi lại: `scripts/replay-dlt.sh <dlt-topic> <target-topic> [offset cần bỏ qua]...`. Script gửi mọi message vào DLT kể từ lần chạy trước, trừ các offset bỏ qua. Gửi thừa cũng an toàn vì consumer idempotent. Bản cũ dùng DLT chung tên `<topic>.dlt`; message còn trong đó vẫn gửi lại được bằng script này.

### RB-04: OutboxLagHigh
1. Kiểm tra Kafka broker có sống không (`docker compose ps kafka`).
2. Kiểm tra log lỗi của `OutboxRelay`.
3. Kiểm tra lock: `SELECT * FROM pg_stat_activity WHERE wait_event_type = 'Lock';`

### RB-05: ReconciliationMismatch
1. Xem `reconciliation_items` có `result <> 'MATCHED'`.
2. `MISSING_INTERNAL` (provider có, mình không có): kiểm tra webhook có bị mất không, rồi tạo credit thủ công theo BR-10.
3. `MISSING_PROVIDER` / `AMOUNT_MISMATCH`: liên hệ provider, giữ trạng thái tx và ghi chú.

### RB-06: Kết quả thanh toán không khớp
Log `ERROR` của payment-service có `but the provider reports` (sai số tiền) hoặc `now reports another result` (kết quả sau khác kết quả đã ghi). Hệ thống không tự cộng hay trừ tiền trong hai trường hợp này.

1. Lấy `provider_ref` của khoản thu trong bảng `payments`, rồi xem các webhook đã nhận trong `webhook_events`.
2. Hỏi cổng thanh toán số tiền và trạng thái thật của `provider_ref` đó.
3. Chưa có công cụ sửa bằng tay. Không sửa thẳng database; ghi lại để xử lý khi có đối soát và trang admin.

---

## 8. Sao lưu và khôi phục

| | Local / Demo | Hướng production |
|---|---|---|
| Backup | `pg_dump` hằng ngày (script chưa làm) | PITR (WAL archiving), snapshot |
| RPO | 24h | ≤ 5 phút |
| RTO | 1h | ≤ 30 phút |
| Kiểm tra | Restore thử mỗi milestone | Diễn tập định kỳ |
