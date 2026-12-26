# ADR-0007: Quy tắc chọn REST đồng bộ hay Kafka bất đồng bộ

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Hệ thống có cả REST và Kafka. Nếu không có quy tắc rõ ràng, mỗi tính năng sẽ chọn một kiểu tùy ý, làm kiến trúc khó hiểu và dễ lỗi.

## Quyết định

**Dùng REST đồng bộ khi** cả ba điều kiện sau đều đúng:
1. Người dùng đang chờ và cần kết quả ngay (có/không)
2. Bước thực hiện nhanh (< 100 ms)
3. Lời gọi idempotent hoặc chỉ đọc

Ví dụ: verify PIN, resolve người nhận, posting `TRANSFER` / `WITHDRAW_HOLD`, tạo payment session.

**Dùng Kafka khi:**
- Bước do bên ngoài kích hoạt (webhook, kết quả chi hộ)
- Thông báo cho bên khác (email, tạo ví sau đăng ký)
- Bước sau "pivot" của saga, cần đảm bảo chạy tới cùng kể cả khi service đích đang tạm chết (`CreditWallet`, `SettleWithdrawal`, `ReleaseFunds`)

**Mọi lời gọi REST nội bộ phải có:** timeout (kết nối 0,5 giây; đọc 1 giây với user-service, 2 giây với wallet-service; gateway chờ tối đa 15 giây vì một request gồm nhiều lời gọi), retry tối đa 3 lần (chỉ khi idempotent, giãn cách tăng dần, lệch ngẫu nhiên), circuit breaker.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| Toàn bộ REST | Đơn giản, dễ debug | Lỗi lan truyền dây chuyền, khó với bước do bên ngoài kích hoạt |
| Toàn bộ Kafka | Coupling lỏng nhất | Trải nghiệm P2P kém (client phải poll), phức tạp không cần thiết |
| **Kết hợp, có quy tắc** | Đúng công cụ cho đúng việc | Cần kỷ luật tuân thủ quy tắc |

## Hệ quả
- ➕ P2P trả kết quả ngay (`200 COMPLETED`) trong đa số trường hợp.
- ➖ Wallet-service chết thì P2P không hoàn tất ngay: trả `202 PROCESSING` nếu lệnh có thể đã được gửi, `503` nếu circuit breaker đang mở. Chấp nhận được, vì không thể chuyển tiền khi sổ cái không sẵn sàng.
