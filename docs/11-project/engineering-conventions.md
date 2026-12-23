# Engineering Conventions

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-24 |

---

## 1. Java & Spring

| Chủ đề | Quy ước |
|---|---|
| Format | **Spotless** + google-java-format (CI chạy `spotless:check`) |
| Package gốc | `com.dwallet.<service>` theo cấu trúc hexagonal ([SAD §7](../02-architecture/architecture.md#7-kiến-trúc-bên-trong-mỗi-service-c4-level-3)) |
| DTO, Value Object, Event | Ưu tiên **Java `record`** |
| Lombok | **Không dùng.** Getter/constructor viết tay để đọc code thấy hết, không có code sinh ẩn. JPA entity có constructor `protected` rỗng cho Hibernate |
| Injection | Constructor injection, field `final`. Không dùng `@Autowired` trên field |
| Null | Không trả `null` từ method public. Dùng `Optional` cho truy vấn có thể rỗng. Ngoại lệ duy nhất: component của record ánh xạ một cột cho phép NULL (ví dụ `Account.ownerId` của tài khoản hệ thống, `description`). Khi đó javadoc ghi rõ khi nào là `null`, và constructor kiểm luật đi kèm (ví dụ ví user phải có chủ) |
| Exception | Domain exception kế thừa `DomainException(ErrorCode code)`. `@RestControllerAdvice` map sang Problem Details |
| Transaction | Chỉ mở ở tầng `application`. Use case một transaction: `@Transactional`. Trùng khóa unique mà là câu trả lời nghiệp vụ (đã có ví, đã ghi sổ): dùng `INSERT ... ON CONFLICT (<cột>) DO NOTHING` và xem số dòng chèn được, **không** bắt exception, vì câu lệnh lỗi làm PostgreSQL hủy cả transaction. Lỗi khóa (`PessimisticLockingFailureException`) bắt ở một chỗ: method public `@Transactional` bọc phần thân trong `try/catch` (SDD §3.4). Chỉ tách hai bean khi thật sự phải chạy tiếp câu lệnh DB sau một lỗi, trong một transaction mới. Không gọi method `@Transactional` trong cùng class, vì lời gọi đó không qua proxy nên không có transaction. **Không** gọi REST hay Kafka bên trong transaction giữ lock |
| Thời gian | Inject `Clock`. Không gọi `Instant.now()` / `LocalDate.now()` trực tiếp trong domain |
| Tiền | Chỉ dùng `Money`. Cấm `double`/`float` cho tiền. Rule ArchUnit bắt field, tham số, kiểu trả về và lời gọi method có `double`/`float` trong chữ ký; nó **không** thấy phép tính số thực trên biến cục bộ (ví dụ `(long) (amount * 0.005)`), nên phần tính phí phải có unit test và review |
| Mapping | Viết tay, trong adapter: method `toDomain(entity)` của adapter dựng object domain, entity không biết domain. Ghi bằng SQL tường minh thì truyền thẳng giá trị từ object domain. Không dùng MapStruct |
| Cấu hình | `@ConfigurationProperties` + record. Giá trị có ràng buộc thì thêm `@Validated` và annotation Bean Validation (cần `spring-boot-starter-validation`, service nào có request DTO thì cần nó). Giá trị có `@DefaultValue` hợp lệ thì không cần |
| Logging | SLF4J, message có tham số (`log.info("Posted {}", id)`). Không nối chuỗi. Không log PII |

### Đặt tên
| Loại | Ví dụ |
|---|---|
| Use case (port in) | `TransferMoneyUseCase`, `CreateTopupUseCase` |
| Port out | Repository: `AccountRepository`, `LedgerRepository`. Hệ thống ngoài: `PaymentProviderPort` |
| Adapter | `AccountPersistenceAdapter`, `WalletRestClient`, `UserEventsListener` |
| Controller | `TransferController` |
| Test | `<Class>Test` (unit, surefire, không cần Docker), `<Class>IT` (integration, failsafe ở pha `integration-test`, cần Docker). Method là một câu camelCase mô tả hành vi, **không có gạch dưới**: `shouldRejectTransferWhenSenderIsLocked` (G5.01 §6.2). Repo chưa có Checkstyle để bắt luật này, nên review phải để ý |

### Phong cách code: tường minh, đọc từ trên xuống

Code tiền phải đọc được như một quy trình. Người review cần thấy ngay cái gì ghi DB, cái gì có thể lỗi, và vì sao.

1. **Method chính đọc như danh sách bước** (step-down rule, G1.08 §3.2). Mỗi bước là một lời gọi có tên nói rõ việc nó làm, và các method đó đứng ngay bên dưới. **Không** dùng comment tiêu đề kiểu `// Bước 1`, `// 4a.`: đó là dấu hiệu nên tách hàm, và số bước trong comment dễ lệch khỏi doc (G1.08 §5.2). Comment trong method chính chỉ để giải thích *vì sao* thứ tự là như vậy (ví dụ "khóa trước, rồi mới đọc posting đã ghi").
2. **Không có side effect ẩn.** Không truyền method reference/lambda mà bên trong ghi DB (ví dụ `resolver::openWallet`). Lời gọi ghi DB phải nhìn thấy được ở chỗ gọi.
3. **Xử lý lỗi ở một chỗ.** Gom `try/catch` ở method chính, mỗi `catch` một loại lỗi, có comment giải thích vì sao lỗi đó xảy ra.
4. **Vòng lặp `for` thay cho stream chain dài.** Stream chỉ dùng khi ngắn (một `map`/`filter`) và rõ hơn vòng lặp.
5. **Comment giải thích *vì sao*, không lặp lại *cái gì*.** Comment và javadoc viết **tiếng Việt**. Tên class/method/biến, message của exception và log viết **tiếng Anh**.
6. **Use case chỉ điều phối** (G3.07 §7.2). Thấy `if` theo loại lệnh hay trạng thái nghiệp vụ trong tầng `application` là luật đang rò ra khỏi domain: chuyển nó vào domain.
7. **Làm cho dữ liệu sai không tạo được** (G0.03 §6). Id nghiệp vụ có kiểu riêng (`AccountId`, `UserId`, `LedgerTransactionId`), không dùng `UUID` trần. Khóa kỹ thuật không bao giờ được truyền làm tham số (ví dụ `Entry.id`) thì để `UUID`. Trường chỉ có nghĩa với một loại **lệnh** thì tách thành sealed interface, mỗi loại một record (`PostingCommand`). Record tự kiểm giá trị trong constructor, giống CHECK tương ứng trong DB.

## 2. REST API
- Tuân thủ [API Specification §1](../05-api/api-specification.md#1-quy-ước-chung).
- Danh từ số nhiều, kebab-case: `/api/v1/reconciliation-reports`.
- Không trả JPA entity ra ngoài.

## 3. Database
- Tuân thủ [Database Design §1](../04-data/database-design.md#1-quy-ước).
- Migration **không bao giờ sửa** sau khi đã merge. Muốn thay đổi thì tạo `V{n+1}`.
- Migration phải tương thích ngược với code phiên bản trước (expand → migrate → contract).

## 4. Git workflow

- **Trunk-based**: nhánh ngắn hạn từ `main`, đặt tên theo task trong [backlog](backlog.md): `feat/M2-12-posting-service`, `fix/M2-xx-...`, `docs/...`, `chore/...`.
- **Conventional Commits**:
  ```
  feat(wallet): add idempotent posting endpoint

  Implements DW-204. Uses (reference_id, posting_type) unique constraint.

  Refs: DW-204
  ```
  Type: `feat`, `fix`, `docs`, `test`, `refactor`, `perf`, `build`, `ci`, `chore`. Scope là tên service hoặc `libs`, `infra`, `docs`.
- Merge vào `main` bằng fast-forward, giữ nguyên từng commit của task (mỗi commit một bước, review được riêng). `main` luôn xanh.
- Tag release theo milestone: `v0.1.0` (M1), `v0.2.0` (M2)...

## 5. Pull Request checklist

```markdown
## Mô tả
<Thay đổi gì, vì sao. Link story DW-xxx>

## Checklist
- [ ] Test mới / cập nhật (unit + integration)
- [ ] Không có dữ liệu nhạy cảm trong log
- [ ] Docs cập nhật (API / Event / DB / ADR nếu cần)
- [ ] Migration tương thích ngược
- [ ] Đã tự review diff
```

Tiêu chí review ưu tiên: **đúng đắn của tiền** > bảo mật > khả năng chịu lỗi > dễ đọc > hiệu năng.

## 6. Versioning
- Service và lib: SemVer. Monorepo dùng chung version theo milestone.
- API: `/api/v{major}`. Event: topic `.v{major}` + `eventVersion`.
