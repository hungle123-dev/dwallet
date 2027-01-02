# Test Strategy

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-26 |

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
    IT["Integration test (Testcontainers: Postgres, Kafka, Redis)<br/>truy vấn, message, API"]
    UT["Unit test (JUnit 6 + Mockito)<br/>tiền, luật ghi sổ, máy trạng thái, hạn mức"]
    E2E --- CT --- IT --- UT
```

| Mức | Phạm vi | Công cụ | Khi chạy | Thời gian mục tiêu |
|---|---|---|---|---|
| Unit | Logic nghiệp vụ, không cần Spring | JUnit 6, Mockito | Mỗi commit | < 30s mỗi service |
| Integration | Repository, Kafka listener, REST controller, Flyway migration | `@SpringBootTest` + **Testcontainers** | Mỗi PR | < 3 phút mỗi service |
| Contract | API và message giữa service | Spring Cloud Contract (hoặc Pact), chưa làm | Mỗi PR | |
| E2E | Luồng nghiệp vụ xuyên service | RestAssured + Docker Compose, chưa làm (hiện có smoke test) | Merge vào `main`, nightly | < 10 phút |
| Concurrency | Race condition | JUnit + `ExecutorService` + Testcontainers | Mỗi PR (wallet, transaction) | |
| Load | Hiệu năng NFR-PERF | **k6** | Thủ công / nightly | |
| Chaos | Khả năng chịu lỗi | Toxiproxy, `docker kill`, simulator chaos flags | Thủ công trước release | |
| Security | Lỗ hổng phổ biến | OWASP ZAP baseline, Trivy, test BOLA | Nightly | |

## 3. Kịch bản test trọng yếu

### 3.1 Ledger (wallet-service)
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-LED-01 | Posting cân bằng hợp lệ | Ghi thành công, `balance_after` đúng |
| TC-LED-02 | Mọi giao dịch đã ghi | Σ DEBIT = Σ CREDIT (INV-1) |
| TC-LED-03 | Debit vượt số dư ví user | `INSUFFICIENT_FUNDS`, số dư không đổi |
| TC-LED-04 | Gửi cùng `(referenceId, postingType)` 2 lần | Lần 2 trả kết quả cũ, chỉ có 1 ledger tx |
| TC-LED-05 | 2 request trùng chạy **song song** | Chỉ 1 ledger tx, cả 2 nhận cùng kết quả |
| TC-LED-06 | Ví khóa: chuyển đi, nhận chuyển khoản, bắt đầu rút | `WALLET_LOCKED`, số dư không đổi |
| TC-LED-07 | `UPDATE ledger_entries` trực tiếp | DB raise exception (trigger) |
| TC-LED-08 | Reversal | Số dư hai bên về như trước, `reversal_of` được set |
| TC-LED-09 | Ví khóa nhận khoản hệ thống buộc phải ghi: hoàn tiền rút (`WITHDRAW_RELEASE`), tiền nạp đã thu (Integration test) | Ghi thành công (BR-08, BR-10) |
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

### 3.3 Transaction / Saga
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-TRX-01 | Bảng chuyển trạng thái: mọi cặp (from, to) không hợp lệ | Bị từ chối |
| TC-TRX-02 | Cùng `Idempotency-Key` + cùng body | Response giống nhau, wallet chỉ nhận 1 posting |
| TC-TRX-03 | Cùng key + khác body | `422 IDEMPOTENCY_KEY_REUSED` |
| TC-TRX-04 | Wallet timeout ở lần gọi đầu, thành công khi retry | `COMPLETED`, 1 posting |
| TC-TRX-05 | Wallet chết hẳn | `202 PROCESSING`. Khi wallet sống lại, RecoveryJob đưa tx về `COMPLETED`/`FAILED` |
| TC-TRX-06 | Payout thất bại | `FAILED`, số dư được hoàn đủ, hạn mức được trả lại |
| TC-TRX-07 | `PaymentSucceeded` tới 2 lần | Chỉ cộng tiền 1 lần |
| TC-TRX-08 | `PaymentSucceeded` tới sau khi `EXPIRED` | Vẫn cộng tiền (BR-10) |
| TC-TRX-09 | Sai PIN 5 lần | Lần 5 trả `PIN_LOCKED`, lần 6 (dù PIN đúng) vẫn `PIN_LOCKED` |
| TC-TRX-10 | Webhook trùng, hoặc webhook và job cùng báo một kết quả | Mỗi khoản thu chỉ phát 1 event |
| TC-TRX-11 | Webhook tới trước khi biết phiên thanh toán | `404`, không lưu gì. Gửi lại thì được ghi nhận |
| TC-TRX-12 | Cổng thanh toán báo sai số tiền | Giữ `PENDING`, không phát event, có log `ERROR` |
| TC-TRX-13 | Mất webhook | Job hỏi cổng thanh toán và ghi nhận kết quả |

### 3.4 Messaging
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-MSG-01 | Ghi outbox rồi DB rollback | Không có message nào trên Kafka |
| TC-MSG-02 | Kill service sau khi commit nhưng trước khi publish | Message vẫn được publish sau khi restart |
| TC-MSG-03 | Consumer nhận message trùng | Xử lý 1 lần (inbox) |
| TC-MSG-04 | Consumer ném exception liên tục | Message vào DLT sau 3 lần retry |
| TC-MSG-05 | Event giao dịch tới hai lần, hoặc gửi được một người rồi lỗi | Mỗi người nhận đúng 1 email |
| TC-MSG-06 | Máy chủ email lỗi liên tục, sau đó gửi lại event từ DLT | Event vào DLT sau 3 lần retry, event khác không bị chặn. Gửi lại thì chỉ người chưa nhận được email |
| TC-MSG-07 | Lệnh ghi sổ qua Kafka tới hai lần, hoặc được phát lại bằng event mới | Ghi sổ 1 lần. Phát lại thì vẫn có câu trả lời |
| TC-MSG-08 | Lệnh ghi sổ qua Kafka bị từ chối | Có `WalletPostingRejected`, không ghi thêm bút toán, lệnh sau trên cùng partition vẫn chạy |
| TC-MSG-09 | Ghi sổ được nhưng không lưu được câu trả lời | Không có bút toán nào; lần thử lại ghi đúng 1 lần |

### 3.5 Security
| ID | Kịch bản | Kỳ vọng |
|---|---|---|
| TC-SEC-01 | User A gọi `GET /transactions/{id của B}` | `404` |
| TC-SEC-02 | Gọi `/internal/**` qua gateway | `404` |
| TC-SEC-03 | Gọi `/internal/postings` trực tiếp bằng token USER | `403` |
| TC-SEC-04 | Webhook sai chữ ký / timestamp cũ | `401` |
| TC-SEC-05 | Log có chứa PIN | Không có (assert trên log appender) |

## 4. E2E scenarios (docker compose)

1. **Happy journey:** đăng ký 2 user → đăng nhập → onboarding → KYC → nạp 500k → A chuyển 150k cho B → B rút 100k → kiểm tra số dư, sao kê, email (Mailpit API) và INV-5 → làm mới token, đăng xuất.
2. **Withdrawal failure:** `SIMULATOR_FAILURE_RATE=1.0` → rút tiền → số dư được hoàn.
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

- Integration test chạy trên PostgreSQL và Kafka **thật** bằng Testcontainers. Không dùng H2, vì H2 khác PostgreSQL ở cách khóa dòng, partial index và JSONB.
- Các test dùng chung container để chạy nhanh. Mỗi test tự tạo dữ liệu với id ngẫu nhiên và không dựa vào dữ liệu của test khác.
- Luật nghiệp vụ được kiểm hết các nhánh ở unit test. Integration test kiểm những gì chỉ database thật mới chứng minh được: câu truy vấn, khóa, ràng buộc và chạy song song.
- Test song song cho mọi luồng bắt đầu cùng lúc và luôn lấy kết quả của từng luồng, để lỗi không bị nuốt. Chờ theo điều kiện, không dùng `Thread.sleep`.
- Hết giờ chờ khóa và deadlock đều phải có test riêng: phải trả `503` và không ghi gì.
- Thời gian trong test là đồng hồ giả, để kiểm được hết hạn, hạn mức và khóa PIN.

## 7. Quality gates trong CI

| Gate | Ngưỡng |
|---|---|
| Unit + integration test | 100% pass |
| Coverage (JaCoCo) | Logic nghiệp vụ (package `application`) ≥ 80% line, ≥ 70% branch, tính gộp unit và integration test. Báo cáo ở `target/site/jacoco/` của từng module |
| Static analysis | SpotBugs / Sonar: 0 bug blocker/critical (chưa làm) |
| Dependency scan | Không có CVE Critical |
| OpenAPI diff | Không có breaking change nếu chưa bump version (chưa làm) |

## 8. Ma trận truy vết (Traceability Matrix)

| Yêu cầu | Test case |
|---|---|
| FR-AUTH-01..03 | E2E #1 |
| FR-USR-01 | Integration test, E2E #1 |
| FR-USR-02, FR-USR-04 | Integration test |
| FR-USR-03, FR-TRF-02, BR-07 | TC-TRX-09 |
| FR-USR-05 | Integration test (masking + rate limit) |
| FR-WAL-01, FR-WAL-02 | Integration test, E2E #1 |
| FR-WAL-03, BR-08 | TC-LED-06, TC-LED-09 |
| FR-TRF-01 | TC-LED-01, E2E #1 |
| FR-TRF-03, BR-09 | TC-TRX-02, TC-TRX-03, TC-LED-04, TC-LED-05 |
| FR-TRF-04, BR-01 | TC-LED-03, TC-CON-01 |
| BR-03, BR-04 | Unit test, Integration test, TC-CON-03 |
| BR-13 | Unit test, Integration test |
| BR-06 | Unit test |
| FR-TOP-01, FR-TOP-03 | Integration test, E2E #1 |
| FR-TOP-02 | TC-SEC-04, TC-TRX-07, TC-TRX-10..13, E2E #3 |
| FR-TOP-04, BR-10 | TC-TRX-08, TC-LED-09 |
| FR-WDR-01 | Integration test, E2E #1 |
| FR-WDR-02..04 | TC-TRX-06, TC-LED-10, TC-CON-05, E2E #2 |
| FR-ADM-01, FR-ADM-03 | Integration test |
| FR-ADM-02, BR-11 | TC-LED-08, TC-LED-07 |
| FR-REC-02 | Integration test |
| FR-REC-03 | TC-TRX-05 |
| FR-TXN-01, FR-TXN-02 | Integration test, TC-SEC-01 |
| NFR-CONS-01 | TC-CON-01..04, chaos test |
| NFR-REL-01 | TC-MSG-01..03, TC-MSG-07..09 |
| NFR-PERF-01 | k6 (mục 5) |
| NFR-SEC-02 | TC-SEC-05 |
