# dwallet

Ví điện tử VND xây bằng microservices: mở ví, nạp tiền, chuyển tiền, rút tiền và tra cứu lịch sử giao dịch.

> Dự án học tập. Không xử lý tiền thật; cổng thanh toán và KYC đều là giả lập.

**Trạng thái:** đã chuyển được tiền giữa hai người dùng: onboarding, mở ví tự động, PIN, chuyển tiền, email thông báo, sao kê và lịch sử giao dịch. Phải KYC (giả lập) mới chuyển được tiền, giao dịch lớn phải xác thực khuôn mặt (giả lập). Chưa có nạp và rút ([backlog](docs/11-project/backlog.md)).

## Kiến trúc

```mermaid
flowchart LR
    C[Client] --> GW[api-gateway]
    GW --> U[user-service]
    GW --> W[wallet-service]
    GW --> T[transaction-service]
    GW --> P[payment-service]
    T --> U & W & P
    U --> K{{Kafka}}
    W & T & P <--> K
    K --> N[notification-service]
    P <--> S[payment-simulator]
```

| Service | Port | Nhiệm vụ |
|---|---|---|
| api-gateway | 8080 | Cổng vào duy nhất: định tuyến, kiểm token, giới hạn tần suất (M5) |
| user-service | 8081 | Hồ sơ, PIN giao dịch, KYC |
| wallet-service | 8082 | Ví, số dư, sổ cái, sao kê |
| transaction-service | 8083 | Điều phối chuyển, nạp và rút tiền |
| payment-service | 8084 | Làm việc với cổng thanh toán, đối soát |
| notification-service | 8085 | Gửi email |
| payment-simulator | 8090 | Cổng thanh toán giả lập |

## Công nghệ

Java 25, Spring Boot, Spring Cloud Gateway, PostgreSQL, Kafka, Redis, Keycloak, Docker Compose.

## Build và test

Cần JDK 25 và Docker đang chạy (test dùng PostgreSQL thật trong container).

```bash
./mvnw verify        # Windows: mvnw.cmd verify
```

## Chạy cả hệ thống

```bash
scripts/init-env.sh                                  # tạo .env với mật khẩu ngẫu nhiên, hoặc thêm biến còn thiếu; sửa cổng trong đó nếu bị trùng
./mvnw package -DskipTests
docker compose --profile apps up -d --build --wait
scripts/smoke-test.sh                                # kiểm mọi thứ đã chạy đúng
```

Xem email mà hệ thống gửi ở `http://localhost:8025`. Mailpit chỉ giữ lại để xem, không gửi đi đâu.

Smoke test xác minh KYC cho `alice` và `bob`, chuyển 150.000 đ từ `alice` sang `bob` và đặt PIN của `alice` là `281947`. Muốn thêm tiền vào ví: `scripts/topup.sh alice 500000`. Cổng thanh toán giả lập chạy ở cổng 8090, đã nối với payment-service nhưng chưa cộng tiền vào ví.

Gọi thử bằng token của user mẫu (`alice`, `bob`), đổi `8080` nếu đã sửa `GATEWAY_PORT`:

```bash
TOKEN=$(scripts/get-token.sh alice)
curl -X POST -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/users/me/onboarding
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/users/me
```

Trên Windows, chạy các lệnh này trong Git Bash. Dừng bằng `docker compose --profile apps down`, thêm `-v` để xóa cả dữ liệu.

Muốn chạy một service trong IDE thì chỉ cần `docker compose up -d --wait` để có PostgreSQL, Keycloak, Kafka và Mailpit. Các biến môi trường của service nằm ở [Deployment & Operations §3](docs/10-operations/deployment-and-operations.md#3-cấu-hình).

## Tài liệu

Bắt đầu từ [docs/README.md](docs/README.md). Muốn biết code nằm ở đâu, xem [Cấu trúc source code](docs/02-architecture/source-structure.md).
