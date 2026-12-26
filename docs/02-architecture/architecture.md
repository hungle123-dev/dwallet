# Software Architecture Document (SAD)

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **Mô hình mô tả** | C4 model (Context → Container → Component) |

---

## 1. Mục tiêu kiến trúc (Architecture Drivers)

Xếp theo thứ tự ưu tiên. Khi hai mục xung đột, mục đứng trên thắng:

| # | Thuộc tính chất lượng | Ý nghĩa với dwallet | Yêu cầu |
|---|---|---|---|
| 1 | **Correctness / Consistency** | Không mất tiền, không sinh tiền, không trừ hai lần | NFR-CONS-01, BR-01, BR-11 |
| 2 | **Security** | Chỉ chủ ví mới thao tác được ví của mình | NFR-SEC-01..03 |
| 3 | **Reliability** | Crash hoặc mất mạng không làm hỏng dữ liệu, không mất event | NFR-REL-01 |
| 4 | **Observability** | Truy vết được mọi giao dịch qua nhiều service | NFR-OBS-01..02 |
| 5 | **Maintainability** | Service tách biệt, test được, deploy độc lập | NFR-MAINT-01..02 |
| 6 | **Performance / Scalability** | Đủ nhanh ở 100 TPS, scale ngang được | NFR-PERF-01, NFR-SCAL-01 |

> Nguyên tắc chủ đạo: **"Correct first, then fast."** Ở chỗ nào tính đúng đắn và hiệu năng mâu thuẫn, ta chọn đúng đắn (ví dụ dùng pessimistic lock, xem [ADR-0009](../07-adr/0009-pessimistic-locking-for-balances.md)).

---

## 2. System Context (C4 Level 1)

```mermaid
flowchart TB
    user((End User))
    admin((Admin))
    subgraph dwallet [dwallet platform]
        sys[Digital Wallet System]
    end
    kc[Keycloak<br/>Identity Provider]
    psp[Payment Provider<br/>payment-simulator]
    mail[SMTP<br/>Mailpit]

    user -- "HTTPS / JSON" --> sys
    admin -- "HTTPS / JSON" --> sys
    user -- "Login (OIDC)" --> kc
    sys -- "Validate JWT (JWKS)" --> kc
    sys -- "Create payment / payout" --> psp
    psp -- "Webhook (HMAC signed)" --> sys
    sys -- "Send email" --> mail
```

---

## 3. Container View (C4 Level 2)

```mermaid
flowchart TB
    client[Client: Postman / Web SPA]

    subgraph edge [Edge]
        gw[api-gateway<br/>Spring Cloud Gateway<br/>:8080]
    end

    subgraph core [Core services]
        us[user-service<br/>:8081]
        ws[wallet-service<br/>Ledger<br/>:8082]
        ts[transaction-service<br/>Saga orchestrator<br/>:8083]
        ps[payment-service<br/>:8084]
        ns[notification-service<br/>:8085]
    end

    subgraph data [Data stores]
        udb[(user_db)]
        wdb[(wallet_db)]
        tdb[(transaction_db)]
        pdb[(payment_db)]
        ndb[(notification_db)]
        redis[(Redis)]
        kafka{{Kafka}}
    end

    kc[Keycloak :8180]
    sim[payment-simulator :8090]

    client --> gw
    gw --> us & ws & ts & ps
    gw -. rate limit .-> redis
    gw -. JWKS .-> kc

    ts -- "REST (sync)" --> us
    ts -- "REST (sync)" --> ws
    ts -- "REST (sync)" --> ps
    ps <--> sim

    us --> udb
    ws --> wdb
    ts --> tdb
    ps --> pdb
    ns --> ndb

    us & ws & ts & ps -- "outbox → publish" --> kafka
    kafka -- consume --> ws & ts & ps & ns
```

---

## 4. Service Catalog

| Service | Port | Trách nhiệm | Dữ liệu sở hữu | Publish | Consume |
|---|---|---|---|---|---|
| **api-gateway** | 8080 | Định tuyến, xác thực JWT, rate limit, chặn `/internal/**`, gắn `X-Request-Id`, gom Swagger | (không) | | |
| **user-service** | 8081 | Hồ sơ, KYC (giả lập), PIN giao dịch, tra cứu SĐT | `user_db` | `user.events.v1` | |
| **wallet-service** | 8082 | Ví, **sổ cái kế toán kép**, số dư, sao kê, khóa ví | `wallet_db` | `wallet.events.v1` | `user.events.v1`, `wallet.commands.v1` |
| **transaction-service** | 8083 | Tiếp nhận giao dịch, idempotency, hạn mức, **máy trạng thái + saga orchestration**, reversal | `transaction_db` | `transaction.events.v1`, `wallet.commands.v1`, `payment.commands.v1` | `wallet.events.v1`, `payment.events.v1` |
| **payment-service** | 8084 | Tích hợp cổng thanh toán, webhook, payout, đối soát | `payment_db` | `payment.events.v1` | `payment.commands.v1` |
| **notification-service** | 8085 | Gửi email theo template, chống gửi trùng | `notification_db` | | `transaction.events.v1`, `user.events.v1` |
| **payment-simulator** | 8090 | Giả lập cổng thanh toán: trang checkout, webhook, payout, file đối soát | in-memory/H2 | | |

---

## 5. Giao tiếp giữa các service

### 5.1 Quy tắc chọn sync hay async ([ADR-0007](../07-adr/0007-sync-vs-async-communication.md))

| Dùng **REST đồng bộ** khi | Dùng **Kafka bất đồng bộ** khi |
|---|---|
| Người dùng đang **chờ kết quả ngay** (kiểm tra PIN, giữ tiền, chuyển P2P) | Bước do **bên ngoài kích hoạt** (webhook thanh toán, kết quả chi hộ) |
| Bước nhanh (< 100 ms), cần câu trả lời có/không | Thông báo cho bên quan tâm (email, cập nhật read model) |
| | Thao tác chấp nhận eventual consistency (tạo ví sau khi đăng ký) |

### 5.2 Quy tắc bắt buộc
1. **Không chia sẻ database** giữa các service. Muốn lấy dữ liệu của service khác thì chỉ qua API hoặc event.
2. **Không dùng distributed transaction (2PC/XA).** Nhất quán liên service đạt được bằng saga + outbox.
3. Mọi event được publish qua **Transactional Outbox** ([ADR-0005](../07-adr/0005-transactional-outbox.md)).
4. Mọi consumer phải **idempotent** (bảng `processed_events`).
5. Mọi lệnh ghi sổ gửi tới wallet-service đều mang `referenceId` duy nhất, nên **gọi lại bao nhiêu lần cũng an toàn**.
6. Mọi lời gọi REST nội bộ phải có **timeout** (kết nối 0,5 giây; đọc 1 giây với user-service, 2 giây với wallet-service). Retry **chỉ** áp dụng cho lời gọi idempotent. Circuit breaker dùng Resilience4j.
7. Endpoint nội bộ có prefix `/internal/**`. Gateway **chặn** prefix này từ bên ngoài, và service yêu cầu token service-account (client credentials).

### 5.3 Mô hình nhất quán

```mermaid
flowchart LR
    subgraph strong [Strong consistency: 1 DB transaction]
        A[Ghi bút toán + cập nhật số dư]
    end
    subgraph eventual [Eventual consistency: Saga]
        B[transaction state] --> C[wallet posting] --> D[payment payout] --> E[notification]
    end
```

- **Bên trong wallet-service:** strong consistency. Một posting (mọi bút toán, cập nhật số dư) là **một** DB transaction.
- **Giữa các service:** eventual consistency, điều phối bởi saga trong transaction-service ([ADR-0004](../07-adr/0004-saga-orchestration.md)).
- **Chuyển P2P** chỉ cần một posting cục bộ trong wallet-service nên **không cần saga phức tạp**. Đây là quyết định có chủ đích để giảm rủi ro.

---

## 6. Cross-cutting Concerns

| Mối quan tâm | Giải pháp |
|---|---|
| **Authentication** | Keycloak (OIDC). Gateway và từng service đều là OAuth2 Resource Server, kiểm JWT qua JWKS (defense in depth). |
| **Authorization** | Role `USER`, `ADMIN` (realm roles) và role `INTERNAL_SERVICE` cho service-account (Keycloak client credentials). `userId` **luôn lấy từ claim `sub`**, không bao giờ lấy từ request body. |
| **Correlation & tracing** | OpenTelemetry (Micrometer Tracing). `traceparent` lan truyền qua HTTP header và Kafka header. Log JSON có `traceId`, `spanId`. |
| **Error handling** | RFC 9457 Problem Details, kèm trường `code` nghiệp vụ. Xem [API Spec §3](../05-api/api-specification.md#3-xử-lý-lỗi). |
| **Configuration** | Spring profiles (`local`, `docker`, `test`, `k8s`). Secrets qua biến môi trường, không commit. |
| **Service discovery** | DNS của Docker Compose / Kubernetes Service. **Không** dùng Eureka cho đơn giản. |
| **API versioning** | Theo URL: `/api/v1/...`. Event versioning theo tên topic `.v1` và trường `eventVersion`. |
| **Time** | Lưu `TIMESTAMPTZ` UTC. |
| **IDs** | UUID v7 (sắp xếp theo thời gian, thân thiện với B-tree index); riêng `eventId` là UUID ngẫu nhiên. |
| **Resilience** | Resilience4j: timeout, retry (giãn cách tăng dần, lệch ngẫu nhiên), circuit breaker. |
| **Rate limiting** | Gateway: Redis token bucket, theo `sub` và theo IP. |

---

## 7. Deployment View

```mermaid
flowchart TB
    subgraph host [Docker host / K8s cluster]
        subgraph appnet [network: dwallet]
            gw[api-gateway x1]
            us[user-service x1]
            ws[wallet-service x2]
            ts[transaction-service x2]
            ps[payment-service x1]
            ns[notification-service x1]
            sim[payment-simulator]
        end
        subgraph infra [infra]
            pg[(PostgreSQL<br/>5 logical DBs)]
            kf{{Kafka KRaft}}
            rd[(Redis)]
            kc[Keycloak]
            mp[Mailpit]
        end
        subgraph obs [observability]
            otel[OTel Collector] --> tempo[Tempo]
            prom[Prometheus]
            loki[Loki]
            graf[Grafana]
        end
    end
```

- Môi trường local: **một** PostgreSQL instance chứa 5 database **logic** riêng, mỗi database có user riêng và chỉ có quyền trên DB của mình. Vẫn đúng nguyên tắc *database-per-service*, chỉ tiết kiệm RAM.
- Chạy 2 instance `wallet-service` và `transaction-service` để chứng minh service stateless và lock vẫn đúng khi scale ngang.

Chi tiết: [Deployment & Operations](../10-operations/deployment-and-operations.md)

---

## 8. Tech Stack

| Thành phần | Lựa chọn | Lý do |
|---|---|---|
| Ngôn ngữ | Java 25 LTS | Records, sealed types, pattern matching, virtual threads |
| Framework | Spring Boot 4.2.1, Spring Cloud 2026.0.1 | Hệ sinh thái fintech phổ biến. Phiên bản chốt ở parent `pom.xml` |
| Gateway | Spring Cloud Gateway (WebMVC) | Cùng hệ sinh thái, dùng chung phần kiểm token và trả lỗi với các service |
| Persistence | Spring Data JPA + Hibernate, Flyway | Migration có version, review được |
| DB | PostgreSQL | ACID, `SELECT ... FOR UPDATE`, partial index, JSONB |
| Messaging | Apache Kafka (KRaft) | Ordering theo partition key, retention, replay |
| Cache / rate limit | Redis | Token bucket, cache tra cứu |
| Identity | Keycloak | OIDC chuẩn, không tự viết auth ([ADR-0006](../07-adr/0006-keycloak-for-identity.md)) |
| Resilience | Resilience4j | Tích hợp Spring Boot, có metrics |
| API | OpenAPI 3, openapi-generator, springdoc | Viết `api.yaml` trước, sinh interface và DTO từ đó |
| Build | Maven (multi-module) | Phổ biến, dễ đọc |
| Test | JUnit 6, AssertJ, Mockito, Testcontainers, RestAssured, k6 | Xem [Test Strategy](../09-testing/test-strategy.md) |
| Observability | Micrometer, OpenTelemetry, Prometheus, Grafana, Tempo, Loki | Stack mở, chạy local được |

---

## 9. Rủi ro và đánh đổi

| Rủi ro / đánh đổi | Tác động | Giảm thiểu |
|---|---|---|
| Microservice tăng độ phức tạp vận hành | Khó debug, khó chạy local | Docker Compose một lệnh, tracing xuyên suốt, giữ số service ít |
| Pessimistic lock gây nghẽn ở ví "nóng" (nhiều người chuyển vào một ví) | Giảm throughput | Chấp nhận cho MVP. Hướng mở rộng: chia nhỏ tài khoản hệ thống (sharded system accounts) |
| Sync REST tạo coupling theo thời gian (temporal coupling) | Wallet chết thì P2P chết | Đây là đánh đổi có chủ đích (P2P cần kết quả ngay). Thêm circuit breaker, trả lỗi rõ ràng |
| Polling outbox relay có độ trễ | Event chậm 0,5–1 giây | Chấp nhận được. Có thể nâng lên Debezium CDC ([ADR-0005](../07-adr/0005-transactional-outbox.md)) |
| Code dùng chung gây coupling | Đổi phần chung thì phải build lại mọi service | Phần chung chỉ chứa kỹ thuật, không chứa nghiệp vụ của service nào |
