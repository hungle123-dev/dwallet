# Cấu trúc source code

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |
| **Quyết định liên quan** | [ADR-0008](../07-adr/0008-hexagonal-architecture.md) |

---

## 1. Toàn dự án

Đây là cấu trúc khi hoàn thành; hiện mới có `api-gateway/`, `user-service/`, `wallet-service/`, `transaction-service/`, `payment-service/`, `notification-service/`, `payment-simulator/`, `common/`, `docker/`, `scripts/` và `docs/`.

```
dwallet/
├── api-gateway/
├── user-service/
├── wallet-service/
├── transaction-service/
├── payment-service/
├── notification-service/
├── payment-simulator/
├── common/                 # phần kỹ thuật dùng chung
├── docker/                 # cấu hình Keycloak, PostgreSQL, Grafana...
├── docs/
├── scripts/                # script chạy tay: lấy token, gửi lại message lỗi, sao lưu
├── docker-compose.yml
├── .env.example
├── pom.xml
└── README.md
```

Mỗi service là một Maven module, build và chạy độc lập. payment-simulator đóng vai hệ thống bên ngoài nên không dùng `common`.

---

## 2. Bên trong một service

Theo [hexagonal-architecture-template](https://github.com/kamilmazurek/hexagonal-architecture-template). Ví dụ với wallet-service:

```
wallet-service/src/main/
├── java/com/dwallet/wallet/
│   ├── Application.java
│   ├── application/                    # nghiệp vụ
│   │   ├── domain/
│   │   │   ├── model/                  # Account, LedgerTransaction, LedgerEntry
│   │   │   └── service/                # WalletService, PostingService
│   │   ├── usecase/                    # OpenWallet, ReadWallet, ReadStatement, PostToLedger
│   │   ├── port/                       # WalletWebPort, PostingWebPort, AccountRepositoryPort
│   │   └── exception/                  # InsufficientFundsException
│   ├── infrastructure/
│   │   └── adapter/                    # kết nối với bên ngoài
│   │       ├── web/                    # WalletController, WalletWebAdapter
│   │       ├── persistence/            # AccountEntity, AccountRepository, AccountRepositoryAdapter
│   │       └── messaging/              # UserEventConsumer, WalletCommandConsumer, WalletEventPublisher
│   └── config/                         # KafkaTopicConfig
└── resources/
    ├── api.yaml                        # mô tả API, sinh ra interface và DTO
    ├── application.yaml
    └── db/migration/                   # V1__create_ledger.sql
```

| Thư mục | Chứa gì |
|---|---|
| `application/domain/model` | Đối tượng nghiệp vụ và luật của riêng nó |
| `application/domain/service` | Xử lý nghiệp vụ, ranh giới transaction |
| `application/usecase` | Những việc service làm được, mỗi interface một chủ đề |
| `application/port` | Interface nối nghiệp vụ với bên ngoài |
| `infrastructure/adapter/web` | Nhận request, đổi giữa DTO và model |
| `infrastructure/adapter/persistence` | Lưu và đọc database, đổi giữa entity và model |
| `infrastructure/adapter/messaging` | Gửi và nhận message Kafka |
| `infrastructure/adapter/client` | Gọi sang service khác hoặc cổng thanh toán |
| `infrastructure/adapter/email` | Viết và gửi email |
| `infrastructure/adapter/job` | Việc chạy định kỳ |

Chỉ tạo thư mục khi có code để đặt vào. transaction-service và payment-service có thêm `client`; notification-service có `email` và không có `web`. api-gateway không có nghiệp vụ nên chỉ có `config`; các route khai báo trong `application.yaml`.

---

## 3. Đường đi của một request

Xem số dư ví:

```mermaid
flowchart LR
    C[WalletController] --> WA[WalletWebAdapter]
    WA --> WP([WalletWebPort])
    WP -.-> S[WalletService]
    S --> RP([AccountRepositoryPort])
    RP -.-> RA[AccountRepositoryAdapter]
    RA --> R[AccountRepository] --> DB[(wallet_db)]
```

Hình bo tròn là interface, nét đứt chỉ tới class cài đặt nó.

1. `WalletController` nhận request. Interface và DTO của nó được sinh từ `api.yaml`.
2. `WalletWebAdapter` đổi DTO thành model và gọi port.
3. `WalletService` cài đặt `WalletWebPort` và xử lý nghiệp vụ.
4. `AccountRepositoryAdapter` cài đặt `AccountRepositoryPort`, đổi entity thành model và gọi Spring Data.

Message Kafka đi tương tự: `UserEventConsumer` gọi thẳng use case `OpenWallet`, `WalletCommandConsumer` gọi `PostToLedger`.

**Luật phụ thuộc:** `infrastructure` được dùng `application`, chiều ngược lại thì không. Service không đọc database của service khác.

---

## 4. Annotation

| Class | Annotation |
|---|---|
| Controller | `@RestController`, `@AllArgsConstructor` |
| Adapter | `@Component`, `@AllArgsConstructor`; `@Repository` nếu tự gọi `EntityManager`; consumer Kafka thêm `@Transactional` để ghi inbox cùng với việc xử lý, hoặc dùng `TransactionTemplate` nếu phải ghi kết quả từ chối sau khi rollback |
| Service | `@Service`, `@AllArgsConstructor`; `@Transactional` ở hàm ghi dữ liệu |
| Repository | `@Repository` trên interface kế thừa `JpaRepository` |
| Entity | `@Entity`, `@Table`, `@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor` |
| Model | `@Getter`, `@Builder` nếu có trạng thái thay đổi; `@Value`, `@Builder` hoặc `record` nếu không |
| Xử lý lỗi | `@RestControllerAdvice`, `@ExceptionHandler` |

---

## 5. Khác với template

Template là mẫu CRUD cho một service. dwallet xử lý tiền nên khác ở các điểm sau:

| Template | dwallet | Lý do |
|---|---|---|
| `@Transactional` ở repository adapter | Ở class trong `domain/service` | Khóa ví, đổi số dư và ghi bút toán phải nằm chung một transaction |
| Model có setter cho mọi trường (`@Data`) | Model chỉ có getter; số dư chỉ đổi qua hàm như `withdraw`, `deposit` | Không để code nào gán thẳng số dư |
| Đổi dữ liệu bằng ModelMapper | Viết tay trong adapter | Sai tên trường thì báo lỗi lúc biên dịch, không âm thầm để trống |
| Port lặp lại các thao tác CRUD | Port chỉ có thao tác nghiệp vụ cần | Sổ cái không có thao tác sửa hay xóa |
| Mọi use case đi qua port | `WalletService` cài đặt thẳng `OpenWallet` | Chỉ consumer Kafka mở ví, không có API nào gọi |
| Exception chỉ có message | Exception kế thừa `BusinessException`, có thêm loại lỗi và `code` | Bên gọi xử lý lỗi theo `code` ([API §3.2](../05-api/api-specification.md#32-mã-lỗi-nghiệp-vụ)) |
| H2 | PostgreSQL và Flyway | Cần khóa dòng và ràng buộc của database thật |
| Unit test dùng mock cho mọi lớp | Unit test cho nghiệp vụ và chỗ có rẽ nhánh; controller và repository kiểm bằng integration test | Mock không chứng minh được câu truy vấn, khóa và ràng buộc |

---

## 6. `common`

```
common/src/main/
├── java/com/dwallet/common/
│   ├── exception/      # BusinessException, ApiExceptionHandler: đổi exception thành Problem Details
│   ├── security/       # SecurityConfig: kiểm token; CurrentUser: user đang đăng nhập
│   ├── persistence/    # JdbcConfig: đổi lỗi chờ khóa quá lâu thành lỗi tạm thời
│   ├── time/           # ClockConfig: đồng hồ chung; VietnamDays: ngày theo giờ Việt Nam
│   ├── crypto/         # AesGcmCipher: mã hóa dữ liệu cần đọc lại
│   └── event/          # EventEnvelope; outbox: Outbox, OutboxRelay; inbox: Inbox, EventReader
└── resources/
    ├── common.yaml     # mọi service: kiểm token, đọc JSON, không ghi dữ liệu dòng lỗi vào log
    ├── database.yaml   # service có API dùng database: thời gian chờ, readiness
    └── kafka.yaml      # service gửi hoặc nhận event: địa chỉ Kafka, thời gian chờ, đọc từ đầu topic
```

Service dùng `common` ở hai chỗ, đều nhìn thấy được trong service đó:

- `Application`: `@SpringBootApplication(scanBasePackages = {...})` liệt kê đúng những phần service dùng, ví dụ `com.dwallet.common.security`, `com.dwallet.common.event.outbox`
- `application.yaml`: `spring.config.import` liệt kê các file cấu hình service dùng, ví dụ `classpath:common.yaml`, `classpath:database.yaml`

File được import có ưu tiên cao hơn `application.yaml`. Một giá trị đã có trong file chung thì khai lại ở `application.yaml` không có tác dụng.

`common` chỉ chứa phần nhiều service cùng dùng. Nghiệp vụ của service nào nằm ở service đó.
