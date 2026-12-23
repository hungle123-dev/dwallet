# Software Design Document (SDD)

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-24 |
| **Liên quan** | [SAD](../02-architecture/architecture.md) · [Database](../04-data/database-design.md) · [API](../05-api/api-specification.md) · [Events](../06-events/event-catalog.md) |

---

## 1. Tổng quan

Tài liệu mô tả thiết kế chi tiết của từng service: domain model, thuật toán chính, máy trạng thái và các luồng tuần tự. Trọng tâm nằm ở **wallet-service (Ledger)** và **transaction-service (Saga)**, vì đây là hai nơi quyết định tính đúng đắn của tiền.

---

## 2. Value Object dùng chung: `Money`

`record Money(long amount, Currency currency)` trong [`libs/common-core`](../../libs/common-core/src/main/java/com/dwallet/common/money/Money.java). Doc chỉ ghi luật; code là nguồn sự thật, để hai bên không lệch nhau.

- Dùng `long` theo **minor unit** (VND: 1 = 1 đồng), không dùng `double` hay `float` ([ADR-0003](../07-adr/0003-double-entry-ledger.md)).
- Không âm: constructor từ chối `amount < 0`, và `minus` ném lỗi nếu kết quả âm. Số dư được âm của tài khoản hệ thống vì vậy là `long`, không phải `Money` (§3.1).
- `plus` dùng `Math.addExact`: tràn số thì ném lỗi, không âm thầm sai.
- `plus`, `minus`, `compareTo` ném `IllegalArgumentException` khi khác currency.
- JSON: `{"amount": 150000, "currency": "VND"}`.

---

## 3. wallet-service: Ledger

### 3.1 Domain model

```mermaid
classDiagram
    class Account {
        AccountId id
        UserId ownerId  "null nếu là system"
        AccountType type  "quyết định được âm hay không"
        Currency currency
        AccountStatus status
        long balance
        +withBalance(newBalance) Account
        +isLocked()
    }
    class LedgerTransaction {
        LedgerTransactionId id
        ReferenceId referenceId
        PostingType postingType
        Money amount  "chưa gồm phí"
        Money fee
        String description
        Instant createdAt
        List~Entry~ entries
        +currency() Currency
    }
    class Entry {
        UUID id
        int lineNo
        AccountId accountId
        Direction direction
        Money amount
        long balanceAfter
    }
    LedgerTransaction "1" --> "2..*" Entry
    Entry "*" --> "1" Account
```

`Account` là record **không đổi được**: `Ledger.post` không sửa tài khoản truyền vào mà trả về `PostedTransaction(transaction, updatedAccounts)`, gồm posting đã ghi và các tài khoản với số dư mới. Nhờ vậy một posting bị từ chối không thể để lại số dư sửa dở, và nhìn chữ ký là biết cái gì thay đổi. Tầng persistence lưu đúng hai thứ đó. Code ở `wallet-service/.../domain/model` và `domain/service`.

**Id có kiểu riêng.** `AccountId`, `UserId`, `ReferenceId`, `LedgerTransactionId` là record bọc `UUID`, để truyền nhầm id ví vào chỗ id user (hay ngược lại) không biên dịch được (G0.03 §6.3). `LedgerTransactionId` lộ ra API (`ledgerTransactionId`, API §4.5). Id của dòng bút toán (`Entry.id`) vẫn là `UUID`: đó là khóa kỹ thuật, chỉ được sinh ra rồi lưu, không được truyền làm tham số ở đâu.

**Record tự kiểm.** Mỗi record của domain kiểm giá trị trong constructor, giống CHECK tương ứng trong schema: `Account` (ví user có chủ, tài khoản hệ thống thì không; loại không được âm thì số dư không âm), `Entry` (`lineNo ≥ 1`, `amount > 0`), `LedgerTransaction` (không thiếu trường, có ít nhất một dòng). `ownerId` của tài khoản hệ thống và `description` để trống là `null`, đúng như cột cho phép NULL; javadoc ghi rõ.

**Currency** của `LedgerTransaction` lấy từ `amount`, không lưu thành trường riêng, để không có hai nguồn có thể lệch nhau. `Ledger.post` chưa kiểm currency của tài khoản có khớp currency của dòng: hệ thống mới có VND nên chưa viết được test cho trường hợp lệch. Thêm currency thứ hai thì phải thêm kiểm tra này.

**Lệnh ghi sổ** là sealed interface `PostingCommand`, mỗi loại posting một record chỉ có đúng các trường loại đó cần (G0.03 §6.5):

```mermaid
classDiagram
    class PostingCommand {
        <<sealed interface>>
        ReferenceId referenceId()
        PostingType postingType()
        Money amount()
        Money fee()
        String description()
        List~UserId~ walletOwners()
        +parse(...)$ PostingCommand
    }
    class Transfer {
        UserId senderId
        UserId receiverId
    }
    class TopupCredit {
        UserId ownerId
    }
    class WithdrawHold {
        UserId ownerId
        Money fee
    }
    class WithdrawRelease {
        UserId ownerId
        Money fee
    }
    class WithdrawSettle {
        UserId ownerId
        Money fee
    }
    PostingCommand <|.. Transfer
    PostingCommand <|.. TopupCredit
    PostingCommand <|.. WithdrawHold
    PostingCommand <|.. WithdrawRelease
    PostingCommand <|.. WithdrawSettle
```

- Không tạo được lệnh sai hình dạng: chuyển khoản luôn có người nhận, chỉ lệnh rút có phí (`Transfer.fee()` và `TopupCredit.fee()` luôn là 0).
- Constructor của mỗi record kiểm giá trị: `amount > 0` (INV-2), mô tả tối đa 255 ký tự (đếm code point như `VARCHAR` của PostgreSQL), người gửi khác người nhận (BR-06), và với lệnh rút thì `amount + fee` vừa `long` (tràn số là lệnh sai, `VALIDATION_ERROR`, không phải lỗi 500). Constructor là cách duy nhất có một lệnh, nên cầm một `PostingCommand` là chắc nó hợp lệ (G0.03 §6.2).
- `PostingCommand.parse(...)` đọc lệnh dạng phẳng của API §4.5 thành đúng record. Đây là nơi duy nhất rẽ nhánh theo `postingType` caller gửi: thiếu trường bắt buộc, `counterpartyOwnerId` ở loại không phải `TRANSFER`, phí khác 0 ở `TRANSFER`/`TOPUP_CREDIT`, hay `REVERSAL` (chưa làm, M4-14) đều thành `VALIDATION_ERROR`. Phí không gửi nghĩa là 0.
- Chưa có record cho `REVERSAL`: dòng bút toán của nó lấy từ posting gốc, không suy ra từ lệnh.

**AccountType**
| Type | Ý nghĩa | allowNegative |
|---|---|---|
| `USER_WALLET` | Ví của người dùng | ❌ (BR-01) |
| `SYSTEM_TOPUP_SETTLEMENT` | Tiền nạp đang nằm ở payment provider | ✅ |
| `SYSTEM_PAYOUT_SETTLEMENT` | Tiền chi hộ đã chuyển cho payment provider | ✅ |
| `SYSTEM_WITHDRAW_SUSPENSE` | Tiền rút đang tạm giữ, chờ kết quả chi hộ | ❌ |
| `SYSTEM_FEE_REVENUE` | Doanh thu phí | ❌ |

Quyền "được âm" gắn với **loại** tài khoản (`AccountType`), không với từng tài khoản. DB không có cột `allow_negative`: CHECK `chk_accounts_non_negative` viết thẳng theo `account_type`, nên không thể có một tài khoản khai sai quyền này. Danh sách loại được âm trong enum và trong CHECK phải khớp nhau (`DomainMatchesSchemaIT`). Constructor của `Account` cũng giữ luật của CHECK `chk_accounts_owner` (ví user phải có chủ, tài khoản hệ thống thì không) và của `chk_accounts_non_negative`. `Ledger.post` kiểm số dư trước và báo `INSUFFICIENT_FUNDS`; constructor chỉ là lớp chặn bug.

System accounts được tạo bằng Flyway migration (seed data) với UUID cố định. Khóa/mở ví (admin) làm ở M4-15.

**Quy ước dấu:** CREDIT làm **tăng** `balance`, DEBIT làm **giảm** `balance`, áp dụng cho mọi loại account.
Hệ quả: **tổng `balance` của toàn bộ account luôn bằng 0**. Đây là bất biến kiểm tra được.

### 3.2 Posting rules

| PostingType | DEBIT | CREDIT | Do ai gọi |
|---|---|---|---|
| `TRANSFER` | Ví người gửi: `amount` | Ví người nhận: `amount` | transaction-service (REST) |
| `TOPUP_CREDIT` | `SYSTEM_TOPUP_SETTLEMENT`: `amount` | Ví user: `amount` | transaction-service (Kafka command) |
| `WITHDRAW_HOLD` | Ví user: `amount + fee` | `SYSTEM_WITHDRAW_SUSPENSE`: `amount + fee` | transaction-service (REST) |
| `WITHDRAW_RELEASE` | `SYSTEM_WITHDRAW_SUSPENSE`: `amount + fee` | Ví user: `amount + fee` | transaction-service (Kafka command), dùng làm compensation |
| `WITHDRAW_SETTLE` | `SYSTEM_WITHDRAW_SUSPENSE`: `amount + fee` | `SYSTEM_PAYOUT_SETTLEMENT`: `amount`<br/>`SYSTEM_FEE_REVENUE`: `fee` | transaction-service (Kafka command) |
| `REVERSAL` | Đảo chiều toàn bộ entry của posting gốc | | transaction-service (REST, admin) |

Bảng trên nằm trong `PostingRules.linesFor`, một `switch` trên sealed `PostingCommand` không có `default`: thêm loại lệnh thì compiler chỉ ra chỗ phải sửa. Mọi luật khác phụ thuộc loại lệnh (replay, INV-8) cũng nằm trong `PostingRules`, nên use case không có `if` theo loại lệnh (G3.07 §7.2).

**Ví bị khóa (BR-08) chặn loại posting nào:** khóa là trạng thái của ví, nhưng có bị chặn hay không tùy **loại posting**, nên luật nằm ở `PostingType.requiresActiveWallets()` và được `Ledger.post` kiểm.

| PostingType | Ví khóa | Lý do |
|---|---|---|
| `TRANSFER` | ❌ chặn (cả gửi lẫn nhận) | User tự làm (BR-08) |
| `WITHDRAW_HOLD` | ❌ chặn | User tự bắt đầu rút |
| `TOPUP_CREDIT` | ✅ vẫn ghi | Cổng thanh toán đã thu tiền thật (BR-10). Không cho **bắt đầu** nạp khi ví khóa là việc của transaction-service lúc tạo giao dịch |
| `WITHDRAW_RELEASE` | ✅ vẫn ghi | Bước bù không được thất bại, nếu không tiền kẹt trong `SYSTEM_WITHDRAW_SUSPENSE` |
| `WITHDRAW_SETTLE` | ✅ (không đụng ví user) | Chỉ đụng tài khoản hệ thống |
| `REVERSAL` | ✅ vẫn ghi | Admin phải sửa được sổ của ví khóa |

**Phí bằng 0:** dòng 0 đồng vi phạm INV-2, nên `WITHDRAW_SETTLE` không phí chỉ có 2 dòng (SUSPENSE → PAYOUT). Mức phí 3.300 ₫ (BR-05) và mức tối thiểu 1.000 ₫ (BR-02) là chính sách sản phẩm, do transaction-service kiểm khi tạo giao dịch. wallet-service ghi đúng số tiền và phí trong lệnh, chỉ kiểm `amount > 0` và chặn phí ở loại không phải `WITHDRAW_*` (§3.1, `PostingCommand`).

**Kết thúc một lần rút:** `WITHDRAW_RELEASE` và `WITHDRAW_SETTLE` chỉ hợp lệ khi đã có `WITHDRAW_HOLD` cùng `referenceId`, trừ từ **đúng** ví đó, với **đúng** số tiền và phí, và lần rút chưa kết thúc theo hướng kia (INV-8). Dòng bút toán của HOLD chỉ có tổng `amount + fee`, nên `ledger_transactions` lưu riêng `amount` và `fee` để so được từng phần. `SYSTEM_WITHDRAW_SUSPENSE` là quỹ chung, nên thiếu kiểm tra này thì một lệnh RELEASE không có HOLD sẽ lấy tiền đang giữ của người khác, còn RELEASE sau SETTLE sẽ hoàn tiền trong khi tiền đã ra ngân hàng.

### 3.3 Bất biến (Invariants)

| ID | Bất biến | Thực thi tại |
|---|---|---|
| INV-1 | Mỗi `LedgerTransaction`: Σ DEBIT = Σ CREDIT | Domain (`Ledger.post`) |
| INV-2 | Mỗi entry: `amount > 0` | Domain + DB `CHECK` |
| INV-3 | `USER_WALLET.balance ≥ 0` (và mọi loại không được âm) | Domain + DB `CHECK (account_type IN ('SYSTEM_TOPUP_SETTLEMENT', 'SYSTEM_PAYOUT_SETTLEMENT') OR balance >= 0)` |
| INV-4 | `account.balance` = Σ CREDIT − Σ DEBIT của account đó | Job đối soát (FR-REC-02) |
| INV-5 | Σ `balance` mọi account = 0 | Job đối soát |
| INV-6 | `(reference_id, posting_type)` là duy nhất, nên mỗi lệnh chỉ ghi sổ đúng một lần | DB `UNIQUE` |
| INV-7 | Entry không bị UPDATE/DELETE | Không có API nào. DB: trigger `forbid_ledger_mutation` chặn `UPDATE`/`DELETE`/`TRUNCATE`. `REVOKE` có tác dụng khi tách role ở M5-13 (với role sở hữu bảng thì REVOKE vô nghĩa) |
| INV-8 | Mỗi lần rút có tối đa một `WITHDRAW_HOLD` và tối đa **một** posting kết thúc (`RELEASE` **hoặc** `SETTLE`), cùng ví, số tiền và phí với HOLD | Domain (`PostingRules.requireAllowedAfter`), kiểm sau khi khóa `SUSPENSE` |

### 3.4 Thuật toán Posting

Toàn bộ lệnh chạy trong **một** transaction, trong `PostingService.post` (`@Transactional(isolation = READ_COMMITTED)`: ghi rõ dù là mặc định của PostgreSQL, vì lập luận "khóa rồi mới đọc" bên dưới cần nó). `PostingService` chỉ điều phối: đọc và ghi qua port, mọi quyết định nghiệp vụ là của `PostingRules` và `Ledger` (G3.07 §7.2). Ghi sổ **không bao giờ tạo ví** (xem §3.5). Lệnh tới đây đã hợp lệ, vì mỗi record `PostingCommand` tự kiểm trong constructor (§3.1).

```text
PostingResult PostingService.post(cmd):          // @Transactional: MỘT transaction
  try:
    wallets  = findWallets(cmd)                  // ví của cmd.walletOwners(); chỉ đọc, chưa khóa
                                                 //   thiếu ví → WALLET_NOT_FOUND
    lines    = PostingRules.linesFor(cmd, wallets)   // bảng §3.2; caller KHÔNG gửi bút toán thô

    locked   = accounts.lockForPosting(ids của lines)
               // SELECT ... WHERE id IN (:ids) ORDER BY id FOR NO KEY UPDATE
               // mọi posting khóa theo cùng thứ tự id → không chờ vòng tròn (deadlock)
               // thiếu dòng nào → IllegalStateException (bug hoặc seed hỏng, 500)
    recorded = ledger.findPostings(cmd.referenceId)   // đọc SAU khi khóa (xem dưới)

    replay   = PostingRules.replayOf(cmd, wallets, lines, recorded)
               // cùng (referenceId, postingType), cùng amount, fee, dòng bút toán và chủ lệnh → kết quả cũ
               //   (SETTLE không có ví user trong dòng: so với ví đã bị trừ ở HOLD)
               // cùng khóa nhưng khác lệnh → IDEMPOTENCY_KEY_REUSED; khác description vẫn là cùng lệnh
    if replay: return PostingResult.replayed(replay)

    PostingRules.requireAllowedAfter(cmd, wallets, recorded)
               // INV-8, chỉ RELEASE/SETTLE: chưa có HOLD, hoặc đã kết thúc theo hướng kia
               //   → INVALID_STATE_TRANSITION (409); khác ví, số tiền, phí của HOLD → VALIDATION_ERROR (400)

    posted   = Ledger.post(cmd, lines, locked, ids, now)   // domain thuần, all-or-nothing
               // thứ tự kiểm: lỗi lập trình → ví khóa trên mọi dòng → số dư cộng dồn qua từng dòng
    save(posted)
               // INSERT ledger_transactions ... ON CONFLICT (reference_id, posting_type) DO NOTHING
               //   chèn 0 dòng → IDEMPOTENCY_KEY_REUSED (xem dưới)
               // INSERT ledger_entries; UPDATE accounts SET balance, version = version + 1
    return PostingResult.posted(posted.transaction)
  catch PessimisticLockingFailureException:      // lock_timeout 2s hoặc deadlock, nơi DUY NHẤT bắt lỗi
    DEPENDENCY_UNAVAILABLE (503): không ghi gì, caller gửi lại ĐÚNG lệnh này (an toàn vì idempotent)
```

**Vì sao đọc posting đã ghi sau khi khóa.** Hai lệnh giống hệt nhau khóa cùng tài khoản, nên lệnh sau phải chờ lệnh đầu commit, rồi mới đọc và thấy posting của lệnh đầu (TC-LED-05). HOLD, RELEASE và SETTLE của cùng lần rút đều khóa `SYSTEM_WITHDRAW_SUSPENSE`, nên cũng xếp hàng như vậy. Nếu đọc trước khi khóa, RELEASE và SETTLE chạy song song cùng thấy "mới có HOLD" và cùng được ghi: tiền vừa hoàn về ví vừa ra ngân hàng. IT `shouldCloseEachWithdrawalOnlyOnceWhenReleaseAndSettleRace` bắt đúng lỗi này.

**Vì sao một transaction là đủ, không cần đọc lại trong transaction mới.** Hai lệnh **giống hệt nhau** luôn khóa cùng các tài khoản, nên chúng xếp hàng ở bước khóa. Lệnh sau chỉ chạy tiếp khi lệnh đầu đã commit, và câu đọc posting đã ghi (READ COMMITTED: mỗi câu lệnh thấy dữ liệu đã commit mới nhất) thấy posting của lệnh đầu. Chỉ hai lệnh cùng `(referenceId, postingType)` mà **khác hẳn tài khoản** mới lọt qua bước khóa cùng lúc. Lệnh sau tới `INSERT ... ON CONFLICT` thì chờ lệnh đầu trên unique `uq_ledger_tx_reference`. Lệnh đầu commit thì chèn 0 dòng. Vì khác tài khoản nên chắc chắn đó là một lệnh khác, và câu trả lời luôn là `IDEMPOTENCY_KEY_REUSED`: không có gì cần đọc lại. Dùng `ON CONFLICT DO NOTHING` thay vì bắt lỗi unique, nên không có exception nào làm PostgreSQL hủy transaction.

**Khóa và ghi bằng SQL tường minh (`JdbcClient`), không qua entity JPA.** `findWallets` đọc ví qua JPA, nên entity ví nằm lại trong persistence context với số dư đọc lúc **chưa khóa**. Nếu câu khóa trả về entity, Hibernate trả lại chính object cũ đó, không lấy số dư mới của dòng vừa khóa: trừ tiền trên số dư cũ là mất cập nhật. Câu khóa trả thẳng `Account` của domain. JPA chỉ dùng để đọc (tìm ví, đọc posting đã ghi), và để kiểm schema lúc khởi động (`ddl-auto=validate`). Entity đó vẫn nằm trong persistence context tới hết transaction với số dư cũ: code nào sau này đọc lại ví bằng JPA trong cùng transaction (ví dụ consumer M4-06 dựng event) phải đọc bằng SQL hoặc `refresh`.

**`version` bảo vệ được gì.** Câu UPDATE số dư tăng `version` nhưng **không** kiểm nó (`WHERE id = :id`): bên trong ghi sổ, khóa dòng đã đủ, không có ai sửa xen vào. Tăng `version` để một chỗ khác ghi tài khoản bằng entity JPA đọc từ trước (`@Version` cũ) sẽ thất bại thay vì đè số dư (`AccountPersistenceAdapterIT`). Hiện chưa có chỗ nào ghi tài khoản bằng JPA.

**Lỗi khóa phải được dịch đúng.** Từ Spring 6, `JdbcTemplate` mặc định dịch lỗi theo lớp exception. Driver PostgreSQL chỉ ném `PSQLException`, nên hết `lock_timeout` (SQLSTATE 55P03) thành `UncategorizedSQLException`. `config/JdbcConfig` đặt `SQLErrorCodeSQLExceptionTranslator`: bảng mã lỗi của Spring biết 55P03 và deadlock (40P01) là `PessimisticLockingFailureException`. Cả hai đường có IT: ví bị giữ khóa quá 2s, và một transaction khác khóa hai ví theo thứ tự ngược làm ghi sổ bị chọn làm nạn nhân deadlock.

**Lưới an toàn của kết nối** (`connection-init-sql`, G4.06 §9.3): `lock_timeout = 2s`, `statement_timeout = 5s` (lớn hơn `lock_timeout`, để chờ khóa luôn báo đúng là lỗi khóa), `idle_in_transaction_session_timeout = 10s` (session mở transaction rồi bỏ đó không giữ khóa mãi). `DatabaseSessionIT` kiểm cả ba.

**Thời gian** lấy từ bean `Clock`, cắt tới micro giây (độ chính xác của `TIMESTAMPTZ`), để kết quả trả về lần đầu giống hệt kết quả đọc lại khi replay.

**Vì sao khóa bi quan (`FOR NO KEY UPDATE`) mà không dùng optimistic lock?** Xem [ADR-0009](../07-adr/0009-pessimistic-locking-for-balances.md). Tóm lại: với ví bị ghi đồng thời nhiều, optimistic lock gây retry storm. Pessimistic lock, khóa theo thứ tự cố định và giữ transaction ngắn, cho kết quả dễ đoán hơn.

**Kết quả thất bại nghiệp vụ** (không đủ tiền, ví khóa, kết thúc lần rút sai) **không** ghi bút toán. wallet-service trả lỗi kèm mã lỗi (`400`/`409`/`422`, API §4.5). transaction-service ghi nhận `FAILED`.

### 3.5 Tạo ví
- **Nơi duy nhất tạo ví** là `OpenWalletUseCase.open(ownerId, currency)`. Ghi sổ (§3.4) không bao giờ tự tạo ví: tạo ví cho một id bất kỳ sẽ sinh ví "ma", và tiền chuyển nhầm sẽ chui vào đó.
- Luồng: user onboarding (user-service) → outbox `UserRegistered` trên `user.events.v1` → wallet-service consume → `OpenWalletUseCase` tạo `USER_WALLET` (VND, `ACTIVE`, balance 0) → outbox `WalletCreated`, cùng một DB transaction.
- Idempotent hai lớp: bảng `processed_events` (event bị gửi lặp) và `INSERT ... ON CONFLICT DO NOTHING` trên unique index `(owner_id, currency) WHERE account_type = 'USER_WALLET'` (hai bản tới song song).
- `OpenWalletService.open`: tạo `Account.openUserWallet` (`ACTIVE`, số dư 0), `INSERT ... ON CONFLICT (owner_id, currency) WHERE account_type = 'USER_WALLET' DO NOTHING`, rồi **luôn SELECT lại** và trả ví đọc được. Không trả thẳng ví vừa tạo trong bộ nhớ: nếu owner đã có ví thì ví đó chưa bao giờ được lưu.
  - Conflict target ghi rõ để chỉ bỏ qua đúng trường hợp "đã có ví". `ON CONFLICT DO NOTHING` trơn sẽ nuốt im lặng cả các vi phạm unique khác.
  - Hai request song song: request sau chờ khóa trên unique index tới khi request đầu kết thúc. Request đầu commit thì INSERT sau không làm gì, và câu SELECT kế tiếp (READ COMMITTED, mỗi câu lệnh thấy dữ liệu đã commit mới nhất) đọc được ví đó. Request đầu rollback thì INSERT sau tạo ví của nó.
  - Không dùng "SELECT, chưa có thì INSERT": hai request cùng thấy "chưa có", request sau vi phạm unique và PostgreSQL hủy cả transaction của nó. Không dùng `DO UPDATE ... RETURNING`: UPDATE ví không cần thiết, tăng `version`.
- Ví được tạo bất đồng bộ, chậm nhất 5 giây (FR-USR-01). Trong khoảng đó, `GET /wallets/me` trả `404 RESOURCE_NOT_FOUND` (tài nguyên chưa có, client thử lại sau vài giây) và posting tới ví này trả `422 WALLET_NOT_FOUND` (lệnh nghiệp vụ bị từ chối, không ghi bút toán). Khác các lỗi 422 khác, đây là trạng thái **tạm thời**: caller gửi lại đúng lệnh sau vài giây. Với `TOPUP_CREDIT` thì bắt buộc gửi lại, vì cổng thanh toán đã thu tiền (BR-10).

### 3.6 Sao kê
- Đọc `ledger_entries` JOIN `ledger_transactions` theo `account_id`, sắp xếp `(created_at DESC, id DESC)`.
- `created_at` lấy từ đồng hồ của instance đã ghi. Chạy nhiều instance mà đồng hồ lệch nhau thì hai posting liên tiếp trên cùng ví có thể có thứ tự `created_at` ngược với thứ tự ghi thật (chuỗi `balance_after`). Một instance (hiện tại) thì không có chuyện này. M2-14 quyết định cách xử lý trước khi chạy nhiều instance: lấy giờ của DB lúc ghi, hoặc thêm số thứ tự theo từng tài khoản.
- Phân trang **keyset/cursor**: cursor = base64(`createdAt|id`), không dùng `OFFSET`.

---

## 4. transaction-service: Saga Orchestrator

### 4.1 Domain model

```mermaid
classDiagram
    class Transaction {
        UUID id
        TransactionType type
        TransactionStatus status
        UUID userId
        UUID counterpartyUserId
        Money amount
        Money fee
        String description
        String idempotencyKey
        String requestHash
        String failureCode
        Instant expiresAt
        long version
        +transitionTo(status, reason)
    }
    class TransactionStatusHistory {
        UUID id
        TransactionStatus from
        TransactionStatus to
        String reason
        Instant at
    }
    class LimitUsage {
        UUID userId
        LocalDate date
        long usedAmount
    }
    Transaction "1" --> "*" TransactionStatusHistory
```

Mọi chuyển trạng thái đi qua `Transaction.transitionTo()`. Phương thức này kiểm tra **bảng chuyển hợp lệ** và ném `IllegalStateTransitionException` nếu chuyển sai, đồng thời ghi `TransactionStatusHistory`.

### 4.2 Máy trạng thái

**P2P TRANSFER**
```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PROCESSING: validate OK
    CREATED --> FAILED: PIN sai / hạn mức / KYC
    PROCESSING --> COMPLETED: posting OK
    PROCESSING --> FAILED: INSUFFICIENT_FUNDS / WALLET_LOCKED
    PROCESSING --> PROCESSING: timeout → retry / recovery job
    COMPLETED --> REVERSED: admin reversal
    COMPLETED --> [*]
    FAILED --> [*]
```

**TOPUP**
```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> AWAITING_PAYMENT: payment session tạo xong
    CREATED --> FAILED: payment-service lỗi
    AWAITING_PAYMENT --> PAYMENT_CONFIRMED: PaymentSucceeded
    AWAITING_PAYMENT --> FAILED: PaymentFailed
    AWAITING_PAYMENT --> EXPIRED: quá 15 phút
    EXPIRED --> PAYMENT_CONFIRMED: PaymentSucceeded đến muộn (BR-10)
    PAYMENT_CONFIRMED --> COMPLETED: WalletPostingCompleted
    COMPLETED --> [*]
```

**WITHDRAWAL**
```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> FAILED: validate lỗi
    CREATED --> FUNDS_HELD: WITHDRAW_HOLD OK
    FUNDS_HELD --> PAYOUT_PENDING: payout đã gửi
    PAYOUT_PENDING --> COMPLETED: PayoutSucceeded → WITHDRAW_SETTLE
    PAYOUT_PENDING --> REFUNDING: PayoutFailed
    FUNDS_HELD --> REFUNDING: gửi payout lỗi vĩnh viễn
    REFUNDING --> FAILED: WITHDRAW_RELEASE OK
    COMPLETED --> [*]
    FAILED --> [*]
```

### 4.3 Định nghĩa Saga

**Withdrawal saga** (ví dụ đầy đủ nhất)

| # | Bước | Service | Kiểu | Compensation |
|---|---|---|---|---|
| 1 | Validate (KYC, PIN, hạn mức, reserve `LimitUsage`) | user / transaction | REST sync | Trả lại hạn mức đã reserve |
| 2 | Giữ tiền `WITHDRAW_HOLD` (ref = `txId`) | wallet | REST sync | `WITHDRAW_RELEASE` (ref = `txId`) |
| 3 | Yêu cầu chi hộ `RequestPayout` | payment | Kafka command | (chi hộ không hoàn tác được, chỉ chờ kết quả) |
| 4a | `PayoutSucceeded` → `WITHDRAW_SETTLE` | wallet | Kafka command | (không có, đây là bước pivot) |
| 4b | `PayoutFailed` → compensation bước 2 và bước 1 | wallet | Kafka command | |

**Topup saga**

| # | Bước | Service | Kiểu |
|---|---|---|---|
| 1 | Tạo payment session → `checkoutUrl` | payment | REST sync |
| 2 | Chờ `PaymentSucceeded` / `PaymentFailed` | payment → transaction | Kafka event |
| 3 | `CreditWallet` (`TOPUP_CREDIT`, ref = `txId`) | wallet | Kafka command |
| 4 | Nhận `WalletPostingCompleted` → `COMPLETED` | wallet → transaction | Kafka event |

### 4.4 Idempotency ở API

```text
POST /api/v1/transfers   (Idempotency-Key: K, user U, body B)

hash = SHA-256(canonicalJson(B))
tx = repo.findByUserIdAndIdempotencyKey(U, K)
if tx exists:
    if tx.requestHash != hash → 422 IDEMPOTENCY_KEY_REUSED
    else → trả lại response theo trạng thái hiện tại của tx (200/202), KHÔNG xử lý lại
else:
    insert Transaction(status=CREATED, idempotencyKey=K, requestHash=hash)
      └─ unique (user_id, idempotency_key): request song song thua → đọc lại, xử lý như nhánh trên
    tiếp tục saga
```

Key hết hạn sau 24 giờ (BR-09). Job dọn dẹp xóa cột `idempotency_key` (set NULL) của giao dịch quá 24 giờ, nhưng **không** xóa giao dịch.

### 4.5 Hạn mức ngày (chống race condition)

Hai request chuyển tiền song song có thể cùng vượt qua bước "kiểm tra hạn mức". Cách giải:

```text
@Transactional
reserveLimit(userId, amount, today):
    usage = limitRepo.findForUpdate(userId, today)      // SELECT ... FOR UPDATE, tạo mới nếu chưa có
    if usage.used + amount > dailyLimit(kycLevel) → LIMIT_EXCEEDED
    usage.used += amount
```
Giao dịch `FAILED` thì `releaseLimit` trả lại hạn mức (compensation bước 1).

### 4.6 Xử lý timeout và khôi phục (Recovery)
- Gọi REST tới wallet bị timeout thì **không biết** kết quả (có thể đã ghi sổ). Vì vậy:
  1. Retry tối đa 3 lần với **cùng `referenceId`**. wallet-service idempotent nên an toàn.
  2. Vẫn lỗi thì giữ `PROCESSING`, trả `202 Accepted` cho client.
  3. **RecoveryJob** (mỗi 1 phút) quét giao dịch ở trạng thái trung gian quá 5 phút, gọi `GET /internal/postings?referenceId=&postingType=` để hỏi kết quả, rồi tiếp tục hoặc kết thúc saga.
- Topup ở `AWAITING_PAYMENT` quá `expiresAt` thì `EXPIRED` (ExpiryJob).
- Chạy nhiều instance: job dùng **ShedLock** (hoặc `SELECT ... FOR UPDATE SKIP LOCKED`) để không xử lý trùng.

### 4.7 Reversal (Admin)
1. Kiểm tra: tx là `TRANSFER`, `COMPLETED`, ≤ 30 ngày (BR-12), có `reason`.
2. Gọi wallet `POST /internal/postings` với `postingType=REVERSAL`, `referenceId=txId`, `reversalOf=<ledgerTxId gốc>`.
3. Người nhận không đủ số dư → `422 INSUFFICIENT_FUNDS`, admin phải xử lý thủ công.
4. Thành công → tx `REVERSED`, ghi `admin_audit_log`, outbox `TransactionReversed`.

---

## 5. user-service

| Thành phần | Thiết kế |
|---|---|
| Onboarding | `POST /api/v1/users/me/onboarding`: tạo `users` từ claim JWT (`sub`, `email`, `phone_number`). Idempotent theo `sub`. Outbox `UserRegistered`. |
| PIN | Hash bằng **BCrypt (cost 12)** hoặc Argon2id. Bảng `transaction_pins(failed_attempts, locked_until)`. Verify qua `POST /internal/users/{id}/pin/verify`. Cập nhật counter trong transaction có `FOR UPDATE`. |
| KYC (giả lập) | Nộp hồ sơ → `PENDING`. `KycSimulatorJob` sau 10 giây chuyển `VERIFIED` (CCCD 12 số) hoặc `REJECTED`. Outbox `KycStatusChanged`. Lưu số CCCD **mã hóa** (AES-GCM) và hash để tra trùng. |
| Lookup SĐT | `GET /api/v1/users/lookup?phone=` trả `{userId, maskedName}`. Rate limit 10 lần/phút/user. |

---

## 6. payment-service

### 6.1 Provider adapter (Port & Adapter)

```java
public interface PaymentProviderPort {
    CheckoutSession createCheckout(PaymentRequest req);        // nạp tiền
    PayoutAck requestPayout(PayoutRequest req);                // rút tiền
    WebhookEvent parseAndVerify(String rawBody, Map<String,String> headers); // ném InvalidSignatureException
    ReconciliationFile fetchSettlementReport(LocalDate date);
}
```
- MVP: `SimulatorPaymentAdapter`. Sau này có thể thêm `StripeTestModeAdapter` mà không đổi domain.

### 6.2 Webhook
1. Nhận raw body (không deserialize trước), verify `X-Signature = HMAC-SHA256(secret, timestamp + "." + body)` và `X-Timestamp` lệch ≤ 5 phút (chống replay).
2. Lưu `webhook_events(provider_event_id UNIQUE, raw_payload)`. Event trùng thì trả `200` ngay.
3. Cập nhật `payments.status` và outbox `PaymentSucceeded` / `PaymentFailed`, **trong cùng một transaction**.
4. Trả `200` nhanh (< 1s). Xử lý nặng làm sau bất đồng bộ.

### 6.3 Đối soát (FR-REC-01)
`ReconciliationJob` (01:00 VN) tải file settlement của simulator, so khớp theo `provider_ref` với `payments`, sinh `reconciliation_reports` + `reconciliation_items(MATCHED | MISSING_INTERNAL | MISSING_PROVIDER | AMOUNT_MISMATCH)`.

### 6.4 payment-simulator
- `GET /checkout/{sessionId}`: trang HTML có nút **Pay** / **Fail**.
- Cấu hình chaos: `SIMULATOR_FAILURE_RATE`, `SIMULATOR_WEBHOOK_DELAY_MS`, `SIMULATOR_DUPLICATE_WEBHOOK=true`, để test idempotency và độ trễ.

---

## 7. notification-service
- Consume `TransactionCompleted`, `TransactionFailed`, `KycStatusChanged`.
- Template bằng Thymeleaf (`transfer-sent.html`, `transfer-received.html`, ...).
- Chống gửi trùng: `notifications(event_id, recipient, template) UNIQUE`.
- Lỗi SMTP thì retry topic (1m, 5m, 30m), cuối cùng đưa vào DLT.
- Thông tin email người nhận: lấy từ payload event (đã có `email`) để tránh gọi đồng bộ sang user-service.

---

## 8. Sequence Diagrams

### 8.1 Chuyển tiền P2P (happy path)

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant GW as api-gateway
    participant TS as transaction-service
    participant US as user-service
    participant WS as wallet-service
    participant K as Kafka
    participant NS as notification-service

    U->>GW: POST /api/v1/transfers (JWT, Idempotency-Key)
    GW->>TS: forward (+traceparent)
    TS->>TS: idempotency check, insert tx CREATED
    TS->>US: GET /internal/users?phone=... (resolve recipient)
    TS->>US: POST /internal/users/{id}/pin/verify
    US-->>TS: 200 OK
    TS->>TS: reserveLimit (FOR UPDATE), tx → PROCESSING
    TS->>WS: POST /internal/postings {TRANSFER, ref=txId}
    WS->>WS: lock accounts (ordered), apply, insert entries + outbox
    WS-->>TS: 201 posting đã ghi (API §4.5)
    TS->>TS: tx → COMPLETED, outbox TransactionCompleted
    TS-->>GW: 200 {transactionId, status: COMPLETED}
    GW-->>U: 200
    TS--)K: (outbox relay) TransactionCompleted
    K--)NS: TransactionCompleted
    NS->>NS: gửi email cho người gửi và người nhận
```

### 8.2 Nạp tiền

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant TS as transaction-service
    participant PS as payment-service
    participant SIM as payment-simulator
    participant K as Kafka
    participant WS as wallet-service

    U->>TS: POST /api/v1/topups {amount}
    TS->>PS: POST /internal/payments {txId, amount}
    PS->>SIM: create checkout
    SIM-->>PS: sessionId, checkoutUrl
    PS-->>TS: checkoutUrl
    TS-->>U: 201 {status: AWAITING_PAYMENT, checkoutUrl}
    U->>SIM: mở checkoutUrl, bấm Pay
    SIM->>PS: POST /api/v1/payments/webhooks/simulator (HMAC)
    PS->>PS: verify, dedupe, payment SUCCEEDED, outbox
    PS--)K: PaymentSucceeded
    K--)TS: PaymentSucceeded
    TS->>TS: tx → PAYMENT_CONFIRMED, outbox CreditWallet
    TS--)K: CreditWallet (wallet.commands.v1)
    K--)WS: CreditWallet
    WS->>WS: posting TOPUP_CREDIT (idempotent theo ref)
    WS--)K: WalletPostingCompleted
    K--)TS: WalletPostingCompleted
    TS->>TS: tx → COMPLETED, outbox TransactionCompleted
```

### 8.3 Rút tiền thất bại, có compensation

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant TS as transaction-service
    participant WS as wallet-service
    participant K as Kafka
    participant PS as payment-service

    U->>TS: POST /api/v1/withdrawals
    TS->>TS: validate KYC + PIN + limit
    TS->>WS: POST /internal/postings {WITHDRAW_HOLD}
    WS-->>TS: 201
    TS->>TS: tx → FUNDS_HELD, outbox RequestPayout
    TS-->>U: 202 {status: FUNDS_HELD}
    TS--)K: RequestPayout
    K--)PS: RequestPayout
    PS->>PS: gọi simulator payout
    PS--)K: PayoutFailed {reason: BANK_ACCOUNT_INVALID}
    K--)TS: PayoutFailed
    TS->>TS: tx → REFUNDING, outbox ReleaseFunds
    TS--)K: ReleaseFunds
    K--)WS: ReleaseFunds
    WS->>WS: posting WITHDRAW_RELEASE
    WS--)K: WalletPostingCompleted
    K--)TS: WalletPostingCompleted
    TS->>TS: tx → FAILED, releaseLimit, outbox TransactionFailed
```

---

## 9. Outbox relay và Inbox (dùng chung, `libs/common-messaging`)

```text
OutboxRelay (@Scheduled mỗi 500ms, mỗi instance):
    BEGIN
    rows = SELECT * FROM outbox WHERE published_at IS NULL
           ORDER BY created_at LIMIT 100 FOR UPDATE SKIP LOCKED
    for r in rows: kafka.send(r.topic, key=r.aggregateId, value=r.payload, headers=r.headers).get()
    UPDATE outbox SET published_at = now() WHERE id IN (...)
    COMMIT
```
- Gửi Kafka xong mà crash trước khi COMMIT thì lần sau gửi lại, dẫn tới **trùng lặp**. Điều này chấp nhận được vì consumer idempotent.
- Producer: `acks=all`, `enable.idempotence=true`.
- Job dọn outbox: xóa bản ghi đã publish quá 7 ngày.

```text
Inbox (consumer):
    @Transactional
    handle(event):
        if processedEvents.exists(event.eventId, consumerName): return   // trùng thì bỏ qua
        ... xử lý nghiệp vụ ...
        processedEvents.insert(event.eventId, consumerName)
```
