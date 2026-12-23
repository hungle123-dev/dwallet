# Task Backlog

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-24 |
| **Liên quan** | [Roadmap & Backlog (stories)](roadmap.md), [Test Strategy](../09-testing/test-strategy.md), [Engineering Conventions](engineering-conventions.md) |

Tài liệu này chia mỗi milestone trong [Roadmap](roadmap.md) thành **task**. Mỗi task đủ nhỏ để làm xong, review và merge độc lập. Story (`DW-xxx`) nói *cần gì*; task (`Mx-yy`) nói *làm theo thứ tự nào*.

---

## 1. Cách làm việc với backlog

### 1.1 Nguyên tắc
- **Một task = một nhánh = một Pull Request.** Không gộp nhiều task vào một PR. Không bắt đầu task mới khi task trước chưa merge, trừ khi hai task không phụ thuộc nhau.
- **Làm theo cột "Phụ thuộc".** Task chỉ được bắt đầu khi mọi task nó phụ thuộc đã merge.
- **Cỡ task:** **S** ≤ ½ ngày, **M** ≤ 1 ngày, **L** ≤ 2 ngày. Task nào phình to hơn L thì dừng lại và tách nhỏ, cập nhật bảng này trước khi làm tiếp.
- **"Xong khi" là tiêu chí chấp nhận.** Nếu khi làm thấy tiêu chí sai, sửa tiêu chí trong cùng PR và ghi rõ lý do trong mô tả PR.
- **Không làm trước** những gì thuộc task sau, kể cả khi "tiện tay". Ghi lại ý tưởng thành task mới ở cuối milestone.

### 1.2 Quy trình cho một task
1. Chọn task `⬜` đầu tiên có đủ phụ thuộc, đổi trạng thái thành `🟡`.
2. Tạo nhánh `feat/<task-id>-<mô-tả-ngắn>`, ví dụ `feat/M2-12-posting-service`.
3. Viết test trước cho tiêu chí "Xong khi" (TDD với domain và luồng tiền).
4. Code, chạy `./mvnw verify` ở local.
5. Mở PR với tiêu đề `[M2-12] Posting service with ordered locking`. Mô tả gồm: task, tiêu chí đã đạt, test case ID, docs đã sửa.
6. CI xanh, self-review theo [Definition of Done](roadmap.md#3-definition-of-done-cho-mỗi-story), rồi merge và đổi trạng thái thành `✅`.

### 1.3 Ký hiệu trạng thái
| Ký hiệu | Nghĩa |
|---|---|
| ⬜ | Chưa làm |
| 🟡 | Đang làm |
| ✅ | Đã merge |
| ⏸️ | Tạm hoãn (ghi lý do) |
| ✂️ | Đã cắt khỏi phạm vi |

---

## 2. M1: Skeleton & hạ tầng

Chưa tách task. Trước khi bắt đầu M1, tách các story DW-101..DW-106 ([Roadmap](roadmap.md), EPIC-01) thành task theo §1 và ghi vào mục này.

---

## 3. M2: Ledger & P2P transfer

**Mục tiêu:** lõi tiền tệ đúng đắn, và ví được tạo đúng luồng thật (event sau onboarding). **Exit criteria:** TC-LED-01..07, 09..11, TC-CON-01..03, 05, TC-TRX-01..04, TC-SEC-01..03, TC-MSG-01..04 pass. Ví `ACTIVE` ≤ 5 giây sau onboarding. Coverage domain ≥ 80%.

**Đường găng:** M2-10 → M2-16 → M2-12 → M2-15 → M2-33 → M2-34, và M2-50 → M2-51 → M2-52 → M2-55 → M2-56 → M2-41.
Epic 2.2 (wallet), Epic 2.3 (user) và 3.5 (messaging) không phụ thuộc nhau cho tới M2-55, có thể làm xen kẽ.

### 3.1 Nền tảng dùng chung
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M2-01 | `IdGenerator` và UUID v7 trong `common-core` | DW-204 | S | – | Id sinh sau lớn hơn id sinh trước. Đọc lại được timestamp. Có unit test | ⬜ |
| M2-02 | Module `libs/common-test`: Postgres Testcontainers singleton, ArchUnit rules dùng chung | DW-208 | S | – | Mọi IT của một service dùng chung một container, kể cả khi có nhiều Spring context. Có rule "domain không phụ thuộc Spring/JPA", "domain không dùng `double`/`float`" và 3 luật phụ thuộc của SAD §7. Mỗi luật có test với mẫu đúng và mẫu sai | ⬜ |
| M2-03 | Bật `maven-failsafe-plugin` cho `*IT`, chỉnh heap cho test JVM | DW-208 | S | M2-02 | `./mvnw verify` chạy IT ở pha `integration-test`, kể cả IT của `common-test`; CI xanh | ⬜ |
| M2-04 | Thêm error code `WEAK_PIN`, `NOT_ONBOARDED`, `PHONE_NUMBER_TAKEN`, `WALLET_NOT_FOUND` | DW-201, DW-204 | S | – | Bảng mã lỗi trong [API Spec](../05-api/api-specification.md) khớp với enum `ErrorCode`, có test tự đọc bảng để so | ⬜ |

### 3.2 wallet-service: Ledger
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M2-10 | Flyway: `accounts`, `ledger_transactions`, `ledger_entries`, seed tài khoản hệ thống, trigger append-only | DW-204 | M | M2-02 | TC-LED-07: `UPDATE`/`DELETE`/`TRUNCATE` trên bảng ledger bị DB từ chối. Service khởi động và Flyway chạy migration trên Postgres thật. Compose truyền biến DB cho wallet-service | ⬜ |
| M2-11 | Domain: `Account`, `EntryLine`, `PostingRules`, `Ledger.post` | DW-204 | M | M2-01, M2-02 | Unit test: mọi `PostingType` cân bằng nợ/có. Ví user không âm (BR-01). Ví khóa bị từ chối. Không tự chuyển (BR-06). `ArchitectureTest` của service dùng luật chung `ArchitectureRules`, 0 vi phạm | ⬜ |
| M2-12 | `PostingService` (SDD §3.4, một transaction): khóa tài khoản theo thứ tự id, idempotent theo `(referenceId, postingType)`, `lock_timeout` | DW-204, DW-208 | L | M2-10, M2-11, M2-16 | TC-LED-01, 03, 04, 05, 06, 09, 10, 11 pass. TC-CON-01 (đúng 50/100 thành công), TC-CON-02 (không deadlock), TC-CON-05 (RELEASE và SETTLE song song, chỉ một được ghi). Entity JPA khớp schema (`ddl-auto=validate`). Gửi lại cùng reference khác số tiền thì `IDEMPOTENCY_KEY_REUSED`. Ghi sổ không tạo ví: thiếu ví trả `WALLET_NOT_FOUND`. Ví trong test được tạo bằng `OpenWalletUseCase`. IT: loại tài khoản được âm trong enum `AccountType` khớp CHECK `chk_accounts_non_negative`, và `SystemAccounts` khớp dữ liệu seed | ⬜ |
| M2-13 | `LedgerInvariantChecker` (INV-1, 4, 5, 8) | DW-208 | S | M2-12 | Dữ liệu cố tình làm sai thì checker báo đúng bất biến bị vi phạm. Bất biến giữ sau mọi IT của wallet-service | ⬜ |
| M2-14 | API `GET /api/v1/wallets/me` và sao kê phân trang bằng cursor | DW-205 | M | M2-12 | Chỉ đọc, không tạo ví: chưa có ví (đang chờ event, ≤ 5 giây) trả `404 RESOURCE_NOT_FOUND`. Sao kê mới nhất trước, cursor ổn định. Cursor sai trả `400`. `ArchitectureTest` thêm luật `INBOUND_ADAPTERS_GO_THROUGH_PORTS`. Trước khi chạy nhiều instance: chốt cách giữ thứ tự sao kê khi đồng hồ các instance lệch nhau (SDD §3.6) | ⬜ |
| M2-15 | API nội bộ `POST /internal/postings` và `GET /internal/postings?referenceId&postingType` | DW-204 | S | M2-12 | Body là lệnh nghiệp vụ ([API §4.5](../05-api/api-specification.md#45-post-internalpostings-nội-bộ)), không nhận bút toán thô. Lần đầu `201`, gửi lại `200`, lỗi nghiệp vụ `422` + `code`, `409` khi kết thúc lần rút sai, token USER bị `403` (TC-SEC-03). Body response như API §4.5. `/v3/api-docs` không liệt kê `/internal/**` (springdoc `paths-to-exclude`), để Swagger qua gateway không lộ API nội bộ | ⬜ |
| M2-16 | `OpenWalletUseCase`: nơi duy nhất tạo `USER_WALLET` (SDD §3.5), idempotent bằng `INSERT ... ON CONFLICT DO NOTHING` | DW-302 | S | M2-10, M2-11 | IT: gọi lại, và gọi song song cho cùng owner, chỉ có 1 ví và đều trả về ví đó. Ví mới `ACTIVE`, số dư 0, VND. Chưa có consumer (M2-56). `ArchitectureTest` thêm luật `APPLICATION_INDEPENDENT_OF_ADAPTERS` | ⬜ |

### 3.3 user-service
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M2-20 | Flyway `users`, `transaction_pins`. Domain `PhoneNumber` (E.164), `NameMasker` | DW-201, DW-203 | S | M2-02 | Nhận `0912 345 678`, `84…`, `+84…`. Che tên: `Nguyễn Văn An` → `Nguyễn V*** A`. `ArchitectureTest` của service dùng luật chung `ArchitectureRules`, 0 vi phạm | ⬜ |
| M2-21 | Onboarding idempotent, `GET /users/me`, `PATCH /users/me` | DW-201 | M | M2-20, M2-04 | Lần đầu `201`, lần sau `200`. SĐT của người khác trả `409 PHONE_NUMBER_TAKEN`. Chưa onboarding trả `404 NOT_ONBOARDED`. PATCH chỉ đổi trường được gửi | ⬜ |
| M2-22 | PIN: thiết lập và đổi PIN, BCrypt, chặn PIN yếu, khóa 30 phút sau 5 lần sai | DW-202 | M | M2-21 | Lần sai vẫn được lưu dù request trả lỗi. TC-TRX-09. Đang khóa thì đổi PIN cũng bị chặn. Request object không in PIN ra `toString` | ⬜ |
| M2-23 | `GET /users/lookup?phone=` và API nội bộ: tìm theo id, tìm theo SĐT, `POST /internal/users/{id}/pin/verify` | DW-203 | S | M2-22 | Lookup chỉ trả SĐT + tên đã che. Verify trả `INVALID_PIN` kèm `remainingAttempts`, `PIN_LOCKED` kèm `lockedUntil` | ⬜ |

### 3.4 transaction-service: chuyển P2P
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M2-30 | Domain: `StateMachine` (cả 3 loại giao dịch), aggregate `Transaction`, `LimitPolicy`, `RequestHash` | DW-206 | M | M2-01, M2-02 | TC-TRX-01: test tham số hoá mọi cặp `(from, to)` không hợp lệ. `ArchitectureTest` của service dùng luật chung `ArchitectureRules`, 0 vi phạm | ⬜ |
| M2-31 | Flyway `transactions`, `transaction_status_history`, `limit_usage`. Repository JDBC | DW-206 | M | M2-30, M2-02 | Unique `(user_id, idempotency_key)`. Update có optimistic lock. Mỗi lần đổi trạng thái có một dòng history | ⬜ |
| M2-32 | REST client sang user-service: OAuth2 client-credentials, timeout, ánh xạ Problem Details | DW-206 | M | M2-23 | Test adapter bằng `MockRestServiceServer`: 404 → không tìm thấy, 422/423 → đúng `ErrorCode`, 5xx/timeout → `DEPENDENCY_UNAVAILABLE`. **Không retry** verify PIN | ⬜ |
| M2-33 | REST client sang wallet-service: retry 3 lần cùng `referenceId`, kết quả `POSTED`/`REJECTED`/`UNKNOWN` | DW-206 | M | M2-15, M2-32 | TC-TRX-04: timeout lần đầu, retry thành công, chỉ 1 posting | ⬜ |
| M2-34 | Saga `POST /api/v1/transfers`: `Idempotency-Key`, validate, verify PIN, posting | DW-206 | L | M2-31, M2-33 | TC-TRX-02, TC-TRX-03. `COMPLETED` → `200`, chưa rõ kết quả → `202 PROCESSING`, lỗi → `422` + `code`. Gửi lại giao dịch `FAILED` trả lại đúng lỗi cũ | ⬜ |
| M2-35 | Giữ và trả hạn mức ngày (BR-03, BR-04), theo giờ VN | DW-207 | M | M2-34 | TC-CON-03: hai request song song vượt hạn mức, chỉ một được nhận. Giao dịch `FAILED` sau khi giữ thì hạn mức được trả lại | ⬜ |
| M2-36 | `GET /api/v1/transactions` (lọc, cursor) và `GET /api/v1/transactions/{id}` (kèm lịch sử trạng thái) | DW-206 | M | M2-34 | TC-SEC-01: xem giao dịch của người khác trả `404`. Người nhận chỉ thấy giao dịch `COMPLETED`/`REVERSED`, không thấy lịch sử | ⬜ |

### 3.5 Tích hợp và đóng milestone
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M2-40 | Compose: biến DB cho user/transaction (wallet làm ở M2-10), Kafka bootstrap cho user/wallet, URL service và token URI cho transaction-service | – | S | M2-34, M2-56 | `docker compose --profile apps up` có 13 container healthy | ⬜ |
| M2-41 | Script E2E #1: onboarding 2 user → chờ ví tự tạo → nạp tiền seed → chuyển tiền qua gateway → xem sao kê | DW-206 | M | M2-40 | Script `infra/scripts/e2e-transfer.sh` chạy xanh trên stack local. Ví của cả hai có trong ≤ 5 giây mà không ai gọi `GET /wallets/me`. Tiền seed nạp bằng `POST /internal/postings` (`TOPUP_CREDIT`) với token service, chỉ ở local, vì luồng nạp thật làm ở M4 | ⬜ |
| M2-42 | Coverage gate: JaCoCo fail build nếu coverage package `domain` < 80% | – | S | M2-36 | CI fail khi coverage domain giảm dưới ngưỡng | ⬜ |
| M2-43 | Đồng bộ docs: API spec, Database design, SDD, Event Catalog, roadmap (M2 `done`) | – | S | M2-41 | Docs không còn khác code. Roadmap đánh dấu M2 xong | ⬜ |
| M2-44 | JWT phải có `aud` của dwallet: audience mapper `dwallet-api` trên client `dwallet-web` và client service, gateway và mọi service đặt `spring.security.oauth2.resourceserver.jwt.audiences` | – | S | – | Token cùng realm nhưng không có `aud` đúng (ví dụ của client `admin-cli`) bị `401` ở gateway và ở service. Test bằng JWT ký sẵn có `aud` sai. Security Design §3 ghi luật này | ⬜ |
| M2-45 | Giá trị mặc định cho dev chuyển sang profile `local`: `application.yml` gốc không có mật khẩu và URL mặc định. Realm export đổi tên thành bản dev, ghi rõ chỉ import ở máy dev | – | S | M2-40 | Thiếu `*_DB_PASSWORD` thì service dừng ngay lúc khởi động thay vì chạy bằng mật khẩu dev. Chạy từ IDE dùng `SPRING_PROFILES_ACTIVE=local`. Ops §3 cập nhật | ⬜ |
| M2-46 | Doc tách rõ hiện trạng và mục tiêu: Ops, Test strategy §7 (quality gate), Security §4–§8, header của API spec. Ma trận truy vết (Test strategy §8) đủ mọi yêu cầu Must và INV-1..8, TC-CON-04 có task. Chốt một kiểu header chữ ký webhook (API §4.6, SDD §6.2, M4-01 đang khác nhau). Nói rõ ghi sổ qua REST có phát `WalletPostingCompleted` không | – | S | – | Mỗi mục chưa có trong code ghi task sẽ làm nó. Không còn chỗ doc tự mâu thuẫn ở các điểm vừa nêu | ⬜ |

### 3.6 Messaging tối thiểu và tạo ví từ event (chuyển từ M3)
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M2-50 | `libs/common-messaging`: envelope chuẩn (`eventId`, `type`, `version`, `occurredAt`, `traceparent`), serializer JSON | DW-301 | S | – | Envelope khớp [Event Catalog §2](../06-events/event-catalog.md). Unit test round-trip | ⬜ |
| M2-51 | Outbox: migration mẫu, `OutboxWriter` ghi trong cùng DB transaction | DW-301 | M | M2-50, M2-02 | TC-MSG-01: DB rollback thì không có message | ⬜ |
| M2-52 | `OutboxRelay`: `FOR UPDATE SKIP LOCKED`, producer `acks=all` + idempotence, job dọn outbox 7 ngày | DW-301 | M | M2-51 | TC-MSG-02: kill sau commit, restart thì message vẫn được gửi. Kafka Testcontainers trong `common-test` | ⬜ |
| M2-53 | Inbox `processed_events` và helper xử lý message idempotent | DW-301 | M | M2-50 | TC-MSG-03: nhận trùng 2 lần, chỉ xử lý 1 lần | ⬜ |
| M2-54 | Error handling Kafka: retry có backoff, `DeadLetterPublishingRecoverer` sang `*.dlt` | DW-304 | M | M2-53 | TC-MSG-04: lỗi liên tục thì vào DLT sau 3 lần retry, không mất message | ⬜ |
| M2-55 | user-service publish `UserRegistered` khi onboarding (qua outbox, cùng transaction tạo `users`) | DW-302 | S | M2-52, M2-21 | IT: onboarding xong có đúng 1 message trên `user.events.v1`. Gọi lại onboarding không phát thêm | ⬜ |
| M2-56 | wallet-service consume `UserRegistered` → `OpenWalletUseCase` → outbox `WalletCreated`, cùng transaction | DW-302 | M | M2-16, M2-53, M2-54, M2-55 | Ví `ACTIVE` ≤ 5 giây sau onboarding (FR-USR-01). Message trùng không tạo ví thứ hai, không phát `WalletCreated` lần hai | ⬜ |

---

## 4. M3: Event-driven & thông báo

**Mục tiêu:** thông báo và event giao dịch. **Exit criteria:** email gửi đúng và không trùng. E2E M3-12 xanh. (TC-MSG-01..04 và tạo ví từ event đã xong ở M2.)

**Đường găng:** M3-08 → M3-09 → M3-12.

| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M3-01 | `libs/common-messaging`: envelope chuẩn (`eventId`, `type`, `version`, `occurredAt`, `traceparent`), serializer JSON | DW-301 | S | M2 | Chuyển lên M2 thành M2-50 (kế hoạch đổi ngày 2026-12-23, xem §3) | ✂️ |
| M3-02 | Outbox: migration mẫu, `OutboxWriter` ghi trong cùng DB transaction | DW-301 | M | M3-01 | Chuyển lên M2 thành M2-51 (kế hoạch đổi ngày 2026-12-23, xem §3) | ✂️ |
| M3-03 | `OutboxRelay`: `FOR UPDATE SKIP LOCKED`, producer `acks=all` + idempotence, job dọn outbox 7 ngày | DW-301 | M | M3-02 | Chuyển lên M2 thành M2-52 (kế hoạch đổi ngày 2026-12-23, xem §3) | ✂️ |
| M3-04 | Inbox `processed_events` và helper xử lý message idempotent | DW-301 | M | M3-01 | Chuyển lên M2 thành M2-53 (kế hoạch đổi ngày 2026-12-23, xem §3) | ✂️ |
| M3-05 | Error handling Kafka: retry có backoff, `DeadLetterPublishingRecoverer` sang `*.dlt` | DW-304 | M | M3-04 | Chuyển lên M2 thành M2-54 (kế hoạch đổi ngày 2026-12-23, xem §3) | ✂️ |
| M3-06 | user-service publish `UserRegistered` khi onboarding (qua outbox) | DW-302 | S | M3-03 | Chuyển lên M2 thành M2-55 (kế hoạch đổi ngày 2026-12-23, xem §3) | ✂️ |
| M3-07 | wallet-service consume `UserRegistered` → mở ví, publish `WalletCreated`. Bỏ cơ chế mở ví ở lần truy cập đầu | DW-302 | M | M3-04, M3-06 | Chuyển lên M2 thành M2-56 (kế hoạch đổi ngày 2026-12-23, xem §3) | ✂️ |
| M3-08 | transaction-service publish `TransactionCompleted`/`TransactionFailed` trong cùng transaction với việc đổi trạng thái | DW-303 | M | M2-52, M2-34 | Payload có email hai bên (lấy qua API nội bộ của user-service lúc validate) | ⬜ |
| M3-09 | notification-service: bảng `notifications` (unique theo event + người nhận + template), consumer, template Thymeleaf, SMTP Mailpit | DW-303 | M | M2-53, M3-08 | Chuyển tiền xong, Mailpit có 1 email cho người gửi và 1 cho người nhận | ⬜ |
| M3-10 | Retry topic cho notification (1m, 5m, 30m), cuối cùng vào DLT | DW-304 | S | M2-54, M3-09 | IT: SMTP chết tạm thời thì email vẫn tới sau khi SMTP sống lại | ⬜ |
| M3-11 | Replay DLT: script + runbook RB-03 | DW-304 | S | M2-54 | Đẩy được message từ DLT về topic gốc. Runbook có lệnh mẫu | ⬜ |
| M3-12 | E2E: onboarding → ví tự tạo → chuyển tiền → 2 email (kiểm qua Mailpit API) | – | M | M2-56, M3-09 | Script E2E chạy xanh | ⬜ |
| M3-13 | Đồng bộ docs: Event Catalog, SDD §9, roadmap | – | S | M3-12 | Docs khớp code | ⬜ |

---

## 5. M4: Nạp/Rút, Saga & đối soát

**Mục tiêu:** saga với hệ thống bên ngoài. **Exit criteria:** TC-TRX-05..08, TC-LED-08, TC-SEC-04, E2E #1–3 pass.

**Đường găng:** M4-01 → M4-03 → M4-04 → M4-05 → M4-07 → M4-09 → M4-10.

### 5.1 Cổng thanh toán giả lập và payment-service
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M4-01 | payment-simulator: tạo checkout session, trang HTML có nút Pay/Fail, gửi webhook ký HMAC | DW-401 | M | M2 | Bấm Pay thì simulator gửi webhook có `X-Signature` + `X-Timestamp` | ⬜ |
| M4-02 | payment-simulator: API payout (trả kết quả bằng webhook), file settlement, cờ chaos | DW-401 | M | M4-01 | `SIMULATOR_FAILURE_RATE`, `SIMULATOR_WEBHOOK_DELAY_MS`, `SIMULATOR_DUPLICATE_WEBHOOK` hoạt động | ⬜ |
| M4-03 | payment-service: migration `payments`, `webhook_events`. `PaymentProviderPort` + `SimulatorPaymentAdapter` | DW-402 | M | M4-01 | Adapter test bằng `MockRestServiceServer` | ⬜ |
| M4-04 | Webhook endpoint: verify HMAC trên raw body, lệch giờ ≤ 5 phút, chống trùng, outbox `PaymentSucceeded`/`PaymentFailed` | DW-402 | M | M4-03, M2-52 | TC-SEC-04 (sai chữ ký hoặc timestamp cũ trả `401`). Webhook trùng trả `200`, không phát event lần 2 | ⬜ |

### 5.2 Saga nạp tiền
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M4-05 | `POST /api/v1/topups`: tạo payment session (REST) → `AWAITING_PAYMENT`, trả `checkoutUrl` | DW-402 | L | M4-03 | FR-TOP-01. Idempotency giống chuyển tiền. Ví khóa không tạo được yêu cầu nạp (BR-08): kiểm qua `GET /internal/wallets?ownerId=` **trước** khi tạo payment session, vì tiền đã thu thì sổ cái buộc phải ghi | ⬜ |
| M4-06 | wallet-service consume `wallet.commands.v1` (`CreditWallet`, `SettleWithdrawal`, `ReleaseFunds`) → posting → `WalletPostingCompleted`/`Rejected` | DW-402, DW-403 | M | M2-53, M2-54, M2-12 | Command trùng chỉ ghi sổ 1 lần. `WalletPostingCompleted` qua outbox cùng transaction ghi sổ. Command lỗi liên tục vào DLT, không bị bỏ (tiền nạp đã thu, BR-10) | ⬜ |
| M4-07 | Hoàn tất nạp: `PaymentSucceeded` → `CreditWallet` → `COMPLETED`. `ExpiryJob` 15 phút. Thanh toán tới muộn sau `EXPIRED` vẫn được cộng (BR-10) | DW-402 | M | M4-04, M4-05, M4-06 | TC-TRX-07 (`PaymentSucceeded` tới 2 lần, chỉ cộng 1 lần), TC-TRX-08 | ⬜ |

### 5.3 KYC và rút tiền
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M4-08 | KYC: `POST /users/me/kyc` (mã hoá số CCCD bằng AES-GCM, hash HMAC để tra trùng), admin duyệt/từ chối, event `KycStatusChanged` | DW-404 | L | M2-55 | Không lưu CCCD dạng rõ. Một CCCD chỉ được `VERIFIED` cho một user. Hạn mức theo KYC có hiệu lực | ⬜ |
| M4-09 | `POST /api/v1/withdrawals`: KYC, PIN, hạn mức, phí 3.300 ₫, `WITHDRAW_HOLD` đồng bộ → command `RequestPayout` | DW-403 | L | M4-08, M4-06 | FR-WDR-01, 02. Chưa KYC trả `KYC_REQUIRED` | ⬜ |
| M4-10 | payment-service xử lý `RequestPayout` → simulator → `PayoutSucceeded`/`PayoutFailed`. Saga: `SETTLE` hoặc `REFUNDING` → `RELEASE` + trả hạn mức | DW-403 | M | M4-09, M4-02 | TC-TRX-06: payout lỗi thì `FAILED`, hoàn đủ tiền, trả lại hạn mức. Phí vào `SYSTEM_FEE_REVENUE` | ⬜ |

### 5.4 Vận hành và admin
| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M4-11 | `RecoveryJob`: giao dịch ở trạng thái trung gian quá 5 phút được hỏi lại hoặc chạy tiếp, an toàn khi nhiều instance (`SKIP LOCKED`) | DW-405 | M | M2-34, M4-10 | TC-TRX-05: wallet chết thì `202 PROCESSING`; wallet sống lại thì giao dịch về `COMPLETED`/`FAILED` | ⬜ |
| M4-12 | Job xoá `idempotency_key` quá 24 giờ (BR-09), giữ lại giao dịch | DW-405 | S | M2-34 | Sau 24 giờ dùng lại key được coi là request mới | ⬜ |
| M4-13 | Admin: tìm giao dịch (FR-ADM-01), bảng `admin_audit_log` | DW-406 | M | M2-36 | Mọi API admin ghi audit (FR-ADM-03). Token USER bị `403` | ⬜ |
| M4-14 | Admin đảo giao dịch P2P: posting `REVERSAL`, bắt buộc lý do, giới hạn thời gian | DW-406 | L | M4-13 | TC-LED-08: số dư hai bên về như trước, `reversal_of` được set. Event `TransactionReversed` | ⬜ |
| M4-15 | Admin khóa/mở ví, event `WalletStatusChanged` | DW-406 | S | M4-13 | Ví khóa không chuyển, không nhận chuyển khoản, không rút được; hoàn tiền rút và tiền nạp đã thu vẫn được ghi (BR-08, TC-LED-06, TC-LED-09) | ⬜ |
| M4-16 | `ReconciliationJob` 01:00 giờ VN: so khớp với file settlement, sinh báo cáo | DW-407 | M | M4-02, M4-07 | Có đủ 4 loại `MATCHED`/`MISSING_INTERNAL`/`MISSING_PROVIDER`/`AMOUNT_MISMATCH` trong test | ⬜ |
| M4-17 | Job kiểm tra bất biến sổ cái (FR-REC-02), metric `dwallet_ledger_invariant_violations` | DW-408 | S | M2-13 | Cố tình làm sai dữ liệu trong test thì metric > 0 | ⬜ |
| M4-18 | E2E #2 (rút tiền, có lỗi payout) và #3 (nạp tiền, webhook trùng) | – | M | M4-07, M4-10 | Script E2E chạy xanh | ⬜ |
| M4-19 | Đồng bộ docs: API, events, DB, SDD, runbook RB-02/RB-05 | – | S | M4-18 | Docs khớp code | ⬜ |
| M4-20 | Chặn lệnh ghi sổ tới muộn: trước khi kết luận `FAILED` cho giao dịch `UNKNOWN`, transaction-service yêu cầu wallet-service hủy `referenceId` (ghi một dấu hủy, khóa theo từng `referenceId`), để `TRANSFER`/`WITHDRAW_HOLD` tới sau đó bị từ chối | DW-405 | M | M2-15, M4-11 | IT: lệnh ghi sổ bị treo, RecoveryJob hủy reference, lệnh treo chạy xong thì bị từ chối và không có tiền nào di chuyển. Thiếu bước này, giao dịch đã báo thất bại vẫn có thể trừ tiền | ⬜ |

---

## 6. M5: Observability & hardening

**Mục tiêu:** sẵn sàng để demo. **Exit criteria:** dashboard hiển thị một giao dịch từ đầu tới cuối. TC-SEC-01..05 pass. Checklist OWASP trong [Security Design §7](../08-security/security-design.md) được tick đủ.

| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M5-01 | Compose profile `observability`: Prometheus, Grafana, Tempo, Loki | DW-502 | M | M4 | `docker compose --profile observability up` chạy được trên máy RAM thấp | ⬜ |
| M5-02 | Tracing: Micrometer Tracing + OTLP, truyền `traceparent` qua REST và Kafka header | DW-501 | M | M5-01 | Một chuyển tiền thấy đủ span gateway → transaction → user/wallet → Kafka → notification trong Tempo | ⬜ |
| M5-03 | Business metrics theo [Ops §6.2](../10-operations/deployment-and-operations.md) | DW-502 | M | M5-01 | Mọi metric trong bảng có trên `/actuator/prometheus` | ⬜ |
| M5-04 | Bốn Grafana dashboard dạng code (provisioning) | DW-502 | M | M5-02, M5-03 | Business, Ledger health, RED, Messaging | ⬜ |
| M5-05 | Alert rules + link runbook | DW-502 | S | M5-03 | Mọi alert ở Ops §6.4 có rule và runbook | ⬜ |
| M5-06 | Log JSON có `traceId`/`requestId`, che dữ liệu nhạy cảm (PIN, token, CCCD) | DW-504 | M | M5-02 | TC-SEC-05: assert trên log appender không có PIN | ⬜ |
| M5-07 | Rate limit ở gateway bằng Redis, theo user. Lookup SĐT và chuyển tiền có ngưỡng chặt hơn | DW-503 | M | M4 | Vượt ngưỡng trả `429` kèm `Retry-After`. Chống dò số (FR-USR-05) | ⬜ |
| M5-08 | Resilience4j circuit breaker cho REST client | DW-501 | S | M2-33 | Breaker mở khi wallet chết. Metric `resilience4j_circuitbreaker_state` | ⬜ |
| M5-09 | Bộ security test TC-SEC-01..05 gom lại, tick checklist OWASP API Top 10 | DW-504 | M | M5-06, M5-07 | Mọi dòng trong checklist có bằng chứng (test hoặc cấu hình) | ⬜ |
| M5-10 | Supply chain: quét dependency và image (Trivy/OWASP), Dependabot | DW-504 | S | – | CI fail khi có CVE mức Critical | ⬜ |
| M5-11 | Giới hạn kích thước body (64KB), rà `limit` ≤ 100, rà actuator chỉ expose `health`/`prometheus` | DW-504 | S | – | Body quá lớn trả `413` | ⬜ |
| M5-12 | Đồng bộ docs: Ops, Security | – | S | M5-09 | Docs khớp code | ⬜ |
| M5-13 | Tách role DB: `*_migrator` sở hữu schema (chỉ Flyway dùng), `*_app` chỉ có quyền DML cần thiết | DW-504 | M | M2-10 | Role app không `DROP TRIGGER`/`UPDATE ledger_entries` được ngay cả khi bỏ qua trigger ([Database §2.2](../04-data/database-design.md#22-append-only-inv-7-br-11)) | ⬜ |

---

## 7. M6: K8s, load test & showcase

**Mục tiêu:** gây ấn tượng khi review. **Exit criteria:** NFR-PERF-01 đạt. README hoàn chỉnh, có GIF demo.

| ID | Task | Story | Cỡ | Phụ thuộc | Xong khi | TT |
|---|---|---|---|---|---|---|
| M6-01 | CI build và push image lên GHCR (tag theo commit SHA) | DW-601 | S | M5 | Mỗi lần merge vào `main` có image mới | ⬜ |
| M6-02 | Helm chart: chart cho từng service + umbrella chart, values cho kind | DW-601 | L | M6-01 | `helm template` hợp lệ. Có probes, resources, secret không hard-code | ⬜ |
| M6-03 | Script dựng kind + hạ tầng (Postgres, Kafka, Keycloak) và deploy | DW-601 | M | M6-02 | Một lệnh dựng được cụm local, E2E #1 chạy xanh trên kind | ⬜ |
| M6-04 | k6: kịch bản chuyển tiền, ramp-up, báo cáo NFR-PERF-01 | DW-602 | M | M6-03 | Báo cáo p95/p99 + throughput trong README | ⬜ |
| M6-05 | Chaos demo: kill wallet-service khi đang chạy k6, rồi chứng minh bất biến và đối soát vẫn đúng | DW-603 | M | M6-04, M4-11 | Video/GIF + log `LedgerInvariantChecker` không có vi phạm | ⬜ |
| M6-06 | README: GIF demo, sơ đồ kiến trúc cập nhật, kết quả load test, hướng dẫn đọc nhanh cho reviewer | – | S | M6-05 | Reviewer hiểu dự án trong 5 phút | ⬜ |
| M6-07 | *(Could)* Web client tối giản (React/Next.js): đăng nhập PKCE, xem số dư, chuyển tiền | DW-604 | L | M6-03 | Demo được luồng chuyển tiền trên trình duyệt | ⬜ |
| M6-08 | *(Could)* Debezium CDC thay cho polling outbox | DW-605 | L | M6-03 | ADR mới ghi lý do. TC-MSG-01..03 vẫn pass | ⬜ |

---

## 8. Thêm hoặc sửa task

- Task mới: thêm vào cuối bảng của milestone tương ứng với ID tiếp theo. Không đánh số lại task cũ.
- Task bị cắt: đổi trạng thái thành ✂️, giữ dòng và ghi lý do ở cột "Xong khi".
- Cột "Xong khi" bị đổi thì PR phải ghi rõ lý do.
