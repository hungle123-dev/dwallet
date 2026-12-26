# dwallet

Ví điện tử VND xây bằng microservices: mở ví, nạp tiền, chuyển tiền, rút tiền và tra cứu lịch sử giao dịch.

> Dự án học tập. Không xử lý tiền thật; cổng thanh toán và KYC đều là giả lập.

**Trạng thái:** mới có user-service (tạo và xem hồ sơ) và wallet-service (xem số dư, ghi sổ chuyển tiền và nạp tiền). Ví chưa được mở tự động.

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
| api-gateway | 8080 | Cổng vào duy nhất: định tuyến, kiểm token, giới hạn tần suất |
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

## Chạy ở máy

```bash
scripts/init-env.sh              # tạo .env với mật khẩu ngẫu nhiên, sửa cổng trong đó nếu bị trùng
docker compose up -d --wait      # PostgreSQL và Keycloak

set -a; source .env; set +a
export WALLET_DB_URL=jdbc:postgresql://localhost:$POSTGRES_PORT/wallet_db WALLET_DB_USER=wallet_db
export KEYCLOAK_ISSUER_URI=http://localhost:$KEYCLOAK_PORT/realms/dwallet
export KEYCLOAK_JWKS_URI=$KEYCLOAK_ISSUER_URI/protocol/openid-connect/certs
./mvnw package -DskipTests
java -jar wallet-service/target/wallet-service-0.1.0-SNAPSHOT.jar
```

Ở terminal khác, gọi thử bằng token của user mẫu (`alice`, `bob`, `admin`):

```bash
curl -H "Authorization: Bearer $(scripts/get-token.sh alice)" http://localhost:8082/api/v1/wallets/me
```

Kết quả là `404` vì alice chưa có ví. Trên Windows, chạy các lệnh này trong Git Bash.

## Tài liệu

Bắt đầu từ [docs/README.md](docs/README.md). Muốn biết code nằm ở đâu, xem [Cấu trúc source code](docs/02-architecture/source-structure.md).
