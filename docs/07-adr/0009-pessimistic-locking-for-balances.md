# ADR-0009: Pessimistic locking khi cập nhật số dư

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-26

## Bối cảnh
Nhiều request đồng thời có thể cùng sửa một ví, ví dụ hai lần chuyển tiền song song từ cùng một người gửi. Không kiểm soát thì bị **mất cập nhật** hoặc **số dư âm**.

## Quyết định
- Khóa dòng của mọi tài khoản tham gia trước khi đọc số dư, bằng khóa ghi của JPA (`PESSIMISTIC_WRITE`).
- **Khóa theo thứ tự `id` tăng dần**, để A chuyển cho B và B chuyển cho A cùng lúc không bị deadlock.
- Câu lệnh khóa là lần **đầu tiên** transaction đọc tài khoản. Đọc trước rồi mới khóa thì JPA có thể trả lại object cũ với số dư cũ.
- Giữ transaction **ngắn**: không gọi REST hay Kafka trong lúc giữ khóa.
- Chờ mỗi khóa tối đa 1 giây, vì bên gọi chỉ chờ 3 giây ([ADR-0007](0007-sync-vs-async-communication.md)). Quá hạn hoặc bị deadlock thì trả `503 DEPENDENCY_UNAVAILABLE`, không ghi gì; bên gọi gửi lại cùng `referenceId`.
- Ràng buộc số dư không âm ở DB là lớp bảo vệ cuối cùng.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| **Pessimistic lock** | Dễ hiểu, hành vi dễ đoán, không phải thử lại liên tục | Giảm throughput trên ví có nhiều giao dịch cùng lúc |
| Optimistic lock (`@Version`) | Không giữ khóa | Tranh chấp cao thì thử lại liên tục |
| `UPDATE ... SET balance = balance - x WHERE balance >= x` | Nhanh, một câu lệnh | Khó áp dụng khi một lệnh đụng nhiều tài khoản |
| Isolation `SERIALIZABLE` | DB tự phát hiện xung đột | Phải thử lại khi xung đột, khó dự đoán |

## Hệ quả
- ➕ Test 100 luồng chuyển tiền cùng lúc cho kết quả xác định.
- ➖ Tài khoản hệ thống là điểm nghẽn: mọi lệnh rút đều xếp hàng ở `SYSTEM_WITHDRAW_SUSPENSE`. Chấp nhận ở quy mô này.
- 📝 Chính hàng đợi đó ngăn `RELEASE` và `SETTLE` của cùng một lần rút cùng được ghi (INV-8). Muốn chia nhỏ tài khoản này thì trước hết phải khóa theo từng lần rút.
