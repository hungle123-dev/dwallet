# ADR-0009: Pessimistic locking khi cập nhật số dư

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Nhiều request đồng thời có thể cùng sửa một ví (ví dụ hai lần chuyển tiền song song từ cùng một người gửi). Nếu không kiểm soát sẽ bị **lost update** hoặc **số dư âm**. Có ba cách xử lý phổ biến.

## Quyết định
- Dùng **`SELECT ... ORDER BY id FOR NO KEY UPDATE`** trên các account tham gia posting. Mức này đủ để chặn hai posting cùng sửa số dư, nhưng không chặn việc kiểm foreign key từ bảng khác (`FOR KEY SHARE`), điều mà `FOR UPDATE` sẽ chặn.
- Câu khóa viết thẳng bằng SQL (`JdbcClient`), không dùng JPA `@Lock(PESSIMISTIC_WRITE)`: thấy rõ mức khóa trong code, và tránh việc Hibernate trả lại entity đã nằm trong persistence context với số dư đọc lúc chưa khóa ([SDD §3.4](../03-design/service-design.md#34-thuật-toán-posting)).
- **Khóa theo thứ tự `id` tăng dần** để tránh deadlock khi A chuyển cho B và B chuyển cho A cùng lúc. PostgreSQL sắp xếp xong rồi mới khóa từng dòng, nên các dòng được khóa đúng theo thứ tự id.
- **Một transaction sửa nhiều aggregate.** Mỗi tài khoản là một aggregate, nhưng một posting sửa hai hoặc ba tài khoản trong cùng một transaction. Luật thường là "một transaction, một aggregate" (G3.09 §7.3). Ở đây cố ý làm ngược lại vì mọi tài khoản nằm trong cùng một database (`wallet_db`), và double-entry đòi nợ và có được ghi cùng lúc hoặc không ghi gì (INV-1). Cái giá là khóa nhiều dòng một lúc, nên phải khóa theo thứ tự id.
- Giữ transaction **ngắn**: không gọi mạng (REST, Kafka) bên trong transaction đang giữ lock.
- Timeout ở mức session (Hikari `connection-init-sql`, G4.06 §9.3): `lock_timeout = 2s`, `statement_timeout = 5s`, `idle_in_transaction_session_timeout = 10s`. Hết `lock_timeout`, hoặc bị PostgreSQL chọn làm nạn nhân deadlock (SQLSTATE 40P01), thì wallet-service trả `503 DEPENDENCY_UNAVAILABLE`, không ghi gì, để orchestrator retry cùng `referenceId`.
- Ghi sổ không tạo ví (ví được tạo từ event `UserRegistered`, SDD §3.5), nên transaction ghi sổ không bao giờ vừa giữ lock vừa chờ `INSERT` tạo ví. Vẫn có một trường hợp chờ `INSERT`: hai lệnh khác nhau dùng cùng `(referenceId, postingType)` trên các tài khoản khác hẳn nhau, lệnh sau chờ lệnh đầu trên unique `uq_ledger_tx_reference`. Trường hợp này không thành vòng chờ: nếu hai lệnh có chung tài khoản thì chúng đã xếp hàng ở bước khóa.
- `version` tăng ở mỗi lần ghi số dư nhưng không được kiểm trong câu UPDATE: bên trong ghi sổ, khóa dòng đã đủ. Nó chỉ để một lần ghi tài khoản bằng entity JPA đọc từ trước thất bại thay vì đè số dư.
- DB `CHECK (account_type IN ('SYSTEM_TOPUP_SETTLEMENT', 'SYSTEM_PAYOUT_SETTLEMENT') OR balance >= 0)` là lớp bảo vệ cuối cùng.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| **Pessimistic lock** | Đúng đắn rõ ràng, không retry storm, hành vi dễ đoán | Giảm throughput trên ví "nóng" |
| Optimistic lock (`@Version`) | Không giữ lock | Tranh chấp cao thì retry liên tục, logic retry phức tạp |
| Atomic update `UPDATE ... SET balance = balance - x WHERE balance >= x` | Nhanh, một câu lệnh | Khó áp dụng cho posting nhiều account, khó lấy `balance_after` nhất quán |
| SERIALIZABLE isolation | DB tự phát hiện xung đột | Lỗi serialization phải retry, khó dự đoán |

## Hệ quả
- ➕ Test đồng thời (100 luồng chuyển tiền) cho kết quả đúng một cách xác định.
- ➖ Ví "nóng" (system account) có thể nghẽn.
- ➖ Id của tài khoản hệ thống là `00000000-…`, nhỏ hơn mọi UUID v7, nên tài khoản hệ thống luôn bị khóa **trước** ví user. Một lệnh rút đang giữ `SYSTEM_WITHDRAW_SUSPENSE` mà phải chờ ví user thì mọi lệnh rút khác chờ theo, tối đa `lock_timeout`. Chấp nhận ở quy mô này vì lệnh trên ví user đều ngắn và không gọi mạng. Cách giảm sau này, vẫn giữ một thứ tự tổng: khóa tài khoản hệ thống sau cùng (`ORDER BY (owner_id IS NULL), id`).
- 📝 **Không chia shard tài khoản hệ thống khi chưa có khóa theo từng lần rút.** `WITHDRAW_RELEASE` và `WITHDRAW_SETTLE` của cùng một lần rút chỉ xếp hàng được vì cả hai khóa cùng một dòng `SYSTEM_WITHDRAW_SUSPENSE` (INV-8). Chia SUSPENSE thành N shard chọn ngẫu nhiên thì hai lệnh có thể khóa hai shard khác nhau, cùng thấy "mới có HOLD", và cùng được ghi. Muốn chia shard thì trước hết phải khóa theo từng lần rút, ví dụ `pg_advisory_xact_lock` trên `referenceId` trước khi đọc posting đã ghi.
