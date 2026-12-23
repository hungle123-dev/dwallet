# Test Strategy

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-24 |

---

## 1. Mục tiêu

1. Chứng minh **tiền không bao giờ sai** trong mọi kịch bản: đồng thời, trùng lặp, lỗi mạng, crash.
2. Phát hiện lỗi sớm và rẻ: phần lớn test là unit test và integration test chạy trong CI.
3. Mỗi yêu cầu Must trong SRS đều có ít nhất một test tự động (mục 8).

## 2. Kim tự tháp test

```mermaid
flowchart TB
    E2E["E2E (RestAssured trên docker compose)<br/>~20 kịch bản"]
    CT["Contract test (Spring Cloud Contract)<br/>mỗi cặp provider-consumer"]
    IT["Integration test (Testcontainers: Postgres, Kafka, Redis)<br/>mỗi adapter + mỗi use case"]
    UT["Unit test (JUnit 6 + AssertJ)<br/>domain: Money, Posting, StateMachine, Limits"]
    E2E --- CT --- IT --- UT
```

| Mức | Phạm vi | Công cụ | Khi chạy | Thời gian mục tiêu |
|---|---|---|---|---|
| Unit | Domain thuần, không Spring | JUnit 6, AssertJ, Mockito | Mỗi commit | < 30s mỗi service |
| Architecture | Quy tắc phụ thuộc hexagonal | ArchUnit | Mỗi commit | < 10s |
| Integration | Repository, Kafka listener, REST controller, Flyway migration | `@SpringBootTest` + **Testcontainers** | Mỗi PR | < 3 phút mỗi service |
| Contract | API và message giữa service | Spring Cloud Contract (hoặc Pact) | Mỗi PR | |
| E2E | Luồng nghiệp vụ xuyên service | RestAssured + Docker Compose | Merge vào `main`, nightly | < 10 phút |
| Concurrency | Race condition | JUnit + `ExecutorService` + Testcontainers | Mỗi PR (wallet, transaction) | |
| Load | Hiệu năng NFR-PERF | **k6** | Thủ công / nightly | |
| Chaos | Khả năng chịu lỗi | Toxiproxy, `docker kill`, simulator chaos flags | Thủ công trước release | |
| Security | Lỗ hổng phổ biến | OWASP ZAP baseline, Trivy, test BOLA | Nightly | |

## 3. Kịch bản test trọng yếu

### 3.1 Ledger (wallet-service)
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-LED-01 | Posting cân bằng hợp lệ | Ghi thành công, `balance_after` đúng |
| TC-LED-02 | Posting không cân bằng | `IllegalArgumentException`, không ghi gì |
| TC-LED-03 | Debit vượt số dư ví user | `INSUFFICIENT_FUNDS`, số dư không đổi |
| TC-LED-04 | Gửi cùng `(referenceId, postingType)` 2 lần | Lần 2 trả kết quả cũ, chỉ có 1 ledger tx |
| TC-LED-05 | 2 request trùng chạy **song song** | Chỉ 1 ledger tx, cả 2 nhận cùng kết quả |
| TC-LED-06 | Ví khóa: chuyển đi, nhận chuyển khoản, bắt đầu rút | `WALLET_LOCKED`, số dư không đổi. Ba ca ở unit test (`LedgerTest`), một ca qua DB (`PostingIT`, người gửi bị khóa) theo §6 |
| TC-LED-07 | `UPDATE ledger_entries` trực tiếp | DB raise exception (trigger) |
| TC-LED-08 | Reversal | Số dư hai bên về như trước, `reversal_of` được set |
| TC-LED-09 | Ví khóa nhận khoản hệ thống buộc phải ghi: hoàn tiền rút (`WITHDRAW_RELEASE`), tiền nạp đã thu (`TOPUP_CREDIT`) | Ghi thành công (BR-08, BR-10) |
| TC-LED-10 | Kết thúc lần rút sai: `RELEASE` khi chưa `HOLD`, `RELEASE` sau `SETTLE`, `SETTLE` khác số tiền `HOLD` | `INVALID_STATE_TRANSITION` / `VALIDATION_ERROR`, quỹ `SUSPENSE` không đổi (INV-8) |
| TC-LED-11 | Posting tới user chưa có ví | `WALLET_NOT_FOUND`, không tạo ví nào |

### 3.2 Concurrency (bắt buộc, chạy trên Postgres thật)
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-CON-01 | Ví A có 1.000.000 ₫. 100 luồng đồng thời, mỗi luồng chuyển 20.000 ₫ từ A sang B | Đúng 50 lần thành công, 50 lần `INSUFFICIENT_FUNDS`, A = 0, B = +1.000.000, INV-5 giữ nguyên |
| TC-CON-02 | A→B và B→A đồng thời 200 lần | Không lệnh nào bị từ chối (khóa theo thứ tự id nên không có deadlock), đủ 200 posting, số dư A và B như ban đầu, tổng số dư mọi tài khoản không đổi |
| TC-CON-03 | 2 request vượt hạn mức ngày chạy song song | Chỉ 1 request được chấp nhận |
| TC-CON-04 | Chạy 2 instance wallet-service cùng lúc | Kết quả như TC-CON-01 |
| TC-CON-05 | `WITHDRAW_RELEASE` và `WITHDRAW_SETTLE` của cùng một lần rút chạy song song | Đúng một lệnh được ghi, lệnh kia `INVALID_STATE_TRANSITION`, quỹ `SUSPENSE` về như trước khi giữ (INV-8) |

Cách viết một test song song, ví dụ TC-CON-01:

```java
@Test
void shouldAcceptExactlyWhatTheBalanceCoversWhenManyTransfersRace() throws Exception {
  Account alice = walletWithBalance(1_000_000);
  Account bob = walletWithBalance(0);
  long totalBefore = totalBalance();

  // Mọi task chờ một latch rồi cùng chạy; luôn lấy kết quả của từng Future.
  List<Future<PostingResult>> futures =
      startTogether(100, () -> posting.post(transfer(newReference(), alice, bob, 20_000)));

  Map<ErrorCode, Integer> rejections = ...; // đếm theo rejectionOf(future)
  assertThat(accepted).isEqualTo(50);
  assertThat(rejections).containsExactly(Map.entry(ErrorCode.INSUFFICIENT_FUNDS, 50));
  assertThat(balanceOf(alice.id())).isZero();
  assertThat(totalBalance()).isEqualTo(totalBefore); // INV-5
}
```

### 3.3 Transaction / Saga
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-TRX-01 | Bảng chuyển trạng thái: mọi cặp (from, to) không hợp lệ | Ném `IllegalStateTransitionException` (parameterized test) |
| TC-TRX-02 | Cùng `Idempotency-Key` + cùng body | Response giống nhau, wallet chỉ nhận 1 posting |
| TC-TRX-03 | Cùng key + khác body | `422 IDEMPOTENCY_KEY_REUSED` |
| TC-TRX-04 | Wallet timeout ở lần gọi đầu, thành công khi retry | `COMPLETED`, 1 posting |
| TC-TRX-05 | Wallet chết hẳn | `202 PROCESSING`. Khi wallet sống lại, RecoveryJob đưa tx về `COMPLETED`/`FAILED` |
| TC-TRX-06 | Payout thất bại | `FAILED`, số dư được hoàn đủ, hạn mức được trả lại |
| TC-TRX-07 | `PaymentSucceeded` tới 2 lần | Chỉ cộng tiền 1 lần |
| TC-TRX-08 | `PaymentSucceeded` tới sau khi `EXPIRED` | Vẫn cộng tiền (BR-10) |
| TC-TRX-09 | Sai PIN 5 lần | Lần 5 trả `PIN_LOCKED`, lần 6 (dù PIN đúng) vẫn `PIN_LOCKED` |

### 3.4 Messaging
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-MSG-01 | Ghi outbox rồi DB rollback | Không có message nào trên Kafka |
| TC-MSG-02 | Kill service sau khi commit nhưng trước khi publish | Message vẫn được publish sau khi restart |
| TC-MSG-03 | Consumer nhận message trùng | Xử lý 1 lần (inbox) |
| TC-MSG-04 | Consumer ném exception liên tục | Message vào DLT sau 3 lần retry |

### 3.5 Security
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-SEC-01 | User A gọi `GET /transactions/{id của B}` | `404` |
| TC-SEC-02 | Gọi `/internal/**` qua gateway | `404` |
| TC-SEC-03 | Gọi `/internal/postings` trực tiếp bằng token USER | `403` |
| TC-SEC-04 | Webhook sai chữ ký / timestamp cũ | `401` |
| TC-SEC-05 | Log có chứa PIN | Không có (assert trên log appender) |

## 4. E2E scenarios (docker compose)

1. **Happy journey:** đăng ký 2 user → onboarding → nạp 500k → A chuyển 150k cho B → B rút 100k → kiểm tra số dư, sao kê, email (Mailpit API) và INV-5.
2. **Withdrawal failure:** simulator `FAILURE_RATE=1.0` → rút tiền → số dư được hoàn.
3. **Duplicate webhook:** `SIMULATOR_DUPLICATE_WEBHOOK=true` → chỉ cộng 1 lần.

## 5. Load test (k6)

```javascript
export const options = {
  scenarios: { transfers: { executor: 'constant-arrival-rate', rate: 100, timeUnit: '1s',
                             duration: '5m', preAllocatedVUs: 200 } },
  thresholds: { 'http_req_duration{name:transfer}': ['p(95)<300', 'p(99)<800'],
                'http_req_failed': ['rate<0.01'] },
};
```
Sau load test: chạy job kiểm bất biến, kết quả phải bằng 0 vi phạm.

## 6. Dữ liệu và môi trường test

- Integration test dùng **Testcontainers** với Postgres và Kafka thật, không dùng H2 (vì H2 khác Postgres ở `FOR UPDATE`, partial index, JSONB).
- Dùng **singleton container** (`PostgresTestcontainersConfiguration` trong common-test, dùng bằng `@Import`) để tái sử dụng giữa các test class, giúp tăng tốc. Container là field static, **không** phải Spring bean: nếu là bean, Spring Boot dừng nó khi context của nó đóng và context sau phải khởi động container mới. Spring nhận kết nối qua bean `JdbcConnectionDetails`. Các test dùng chung một DB nên mỗi test tự sinh id/owner ngẫu nhiên, không phụ thuộc dữ liệu của test khác.
- Cách chạy: `*Test` chạy bằng surefire ở pha `test` (không cần Docker), `*IT` chạy bằng failsafe ở pha `integration-test` (cần Docker), goal `verify` của failsafe làm build đỏ khi IT lỗi. `./mvnw verify` chạy cả hai, `./mvnw verify -DskipITs` chỉ chạy unit. Chạy một IT: `-Dit.test=TenIT -Dtest=NONE -Dsurefire.failIfNoSpecifiedTests=false`.
- Mọi IT class của một module chạy chung **một JVM** (`forkCount=1`, `reuseForks=true`, khai rõ trong parent pom), nên chung một container. M2-02 có IT kiểm điều này: đổi sang một JVM mỗi class thì IT đó đỏ.
- Heap của JVM test: `-Xmx256m`, metaspace tối đa 192 MB (property `argLine` ở parent pom, dùng chung cho surefire và failsafe). Hibernate làm metaspace tăng nhiều, nên đây là giới hạn cần theo dõi trước tiên. Đo khi thêm IT nặng (nhiều Spring context) bằng `-Xlog:gc*:file=gc.log` thêm vào `argLine`. Nếu thiếu, trước hết giảm `spring.test.context.cache.maxSize` (an toàn, vì đóng context không dừng container chung), sau đó mới tăng `-Xmx`.
- Sau khi đổi nhánh, nếu `target/failsafe-reports` còn kết quả cũ mà module hiện không có IT nào, goal `verify` sẽ đọc kết quả cũ đó. Chạy `./mvnw clean verify`. CI luôn bắt đầu sạch nên không gặp.
- Test data dựng bằng helper method ngắn trong chính test class (ví dụ `topUp(owner, amount)`), không dùng file SQL dài.
- **Chia việc giữa unit và IT** (G5.03 §13): luật nghiệp vụ (dòng bút toán, replay, INV-8, ví khóa, đủ tiền) được test hết các nhánh ở unit test của domain. IT chỉ test chỗ nối với DB: SQL, khóa, ràng buộc, đọc lại đúng dữ liệu đã ghi, và chạy song song. Mỗi luật chỉ cần một ca IT chứng minh nó chạy qua DB.
- **Test song song** dùng `ConcurrencySupport` (wallet-service test): mọi task chờ một `CountDownLatch` rồi cùng chạy, luôn gọi `Future.get()` để exception trong task không bị nuốt, và chờ "có session đang chờ khóa **ở đúng câu lệnh**" (lọc `pg_stat_activity.query` theo đầu câu SQL) bằng Awaitility thay vì `Thread.sleep`. Mọi lần chờ có giới hạn 10 giây. Sau mỗi test, `stopAndAwait` dừng executor và chờ task dừng hẳn, để một task sót lại của test đỏ không làm đổi số dư mà test sau đang đo.
- **Đường lỗi khóa** có IT riêng cho cả hai mã: `lock_timeout` (55P03, ví bị giữ khóa quá 2s) và deadlock (40P01, một transaction khác khóa hai ví theo thứ tự ngược, ghi sổ bị chọn làm nạn nhân). Cả hai phải thành `503 DEPENDENCY_UNAVAILABLE` và không ghi gì. `DatabaseSessionIT` kiểm ba timeout của session.
- Thời gian: inject `Clock`, dùng `Clock.fixed(...)` trong test (expiry, hạn mức ngày, khóa PIN).

## 7. Quality gates trong CI

| Gate | Ngưỡng |
|---|---|
| Unit + integration test | 100% pass |
| Coverage (JaCoCo) | `domain` ≥ 80% line, ≥ 70% branch |
| ArchUnit | 0 vi phạm |
| Static analysis | SpotBugs / Sonar: 0 bug blocker/critical |
| Dependency scan | Không có CVE Critical |
| OpenAPI diff | Không có breaking change nếu chưa bump version |

## 8. Ma trận truy vết (Traceability Matrix)

| Yêu cầu | Test case |
|---|---|
| FR-USR-01 | IT `OnboardingIT`, E2E #1 |
| FR-USR-03, BR-07 | TC-TRX-09 |
| FR-USR-05 | IT `UserLookupIT` (masking + rate limit) |
| FR-WAL-01, FR-WAL-02 | IT `StatementIT`, E2E #1 |
| FR-WAL-03, BR-08 | TC-LED-06, TC-LED-09 |
| FR-TRF-01 | TC-LED-01, E2E #1 |
| FR-TRF-03, BR-09 | TC-TRX-02, TC-TRX-03, TC-LED-04, TC-LED-05 |
| FR-TRF-04, BR-01 | TC-LED-03, TC-CON-01 |
| BR-03, BR-04 | `LimitPolicyTest`, TC-CON-03 |
| BR-06 | `TransferValidationTest` |
| FR-TOP-02 | TC-SEC-04, TC-TRX-07, E2E #3 |
| FR-TOP-04, BR-10 | TC-TRX-08, TC-LED-09 |
| FR-WDR-02..04 | TC-TRX-06, TC-LED-10, TC-CON-05, E2E #2 |
| FR-ADM-02, BR-11 | TC-LED-08, TC-LED-07 |
| FR-REC-02 | `LedgerInvariantJobIT` |
| FR-REC-03 | TC-TRX-05 |
| FR-TXN-01 | TC-SEC-01 |
| NFR-CONS-01 | TC-CON-01..04, chaos test |
| NFR-REL-01 | TC-MSG-01..03 |
| NFR-PERF-01 | k6 (mục 5) |
| NFR-SEC-02 | TC-SEC-05 |
