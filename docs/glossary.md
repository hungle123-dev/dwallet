# Glossary: Thuật ngữ

| Thuật ngữ | Giải thích |
|---|---|
| **Wallet (Ví)** | Tài khoản lưu tiền điện tử của người dùng trong hệ thống. Mỗi user có 1 ví VND. |
| **Account (Tài khoản sổ cái)** | Đơn vị ghi sổ trong ledger. Có 2 loại: `USER_WALLET` (ví người dùng) và tài khoản hệ thống (`SYSTEM_*`). |
| **Ledger (Sổ cái)** | Nơi ghi lại mọi biến động tiền dưới dạng bút toán, chỉ được thêm mới (append-only). |
| **Double-entry (Kế toán kép)** | Mỗi giao dịch có ít nhất 2 bút toán, tổng DEBIT = tổng CREDIT. Tiền không tự sinh ra, cũng không tự mất. |
| **Entry (Bút toán)** | Một dòng ghi DEBIT hoặc CREDIT một số tiền vào một account. |
| **Posting** | Hành động ghi một nhóm bút toán cân bằng vào ledger trong một DB transaction. |
| **DEBIT / CREDIT** | Trong dự án này, theo góc nhìn chủ tài khoản: CREDIT làm **tăng** số dư, DEBIT làm **giảm** số dư. |
| **Suspense account** | Tài khoản hệ thống tạm giữ tiền khi giao dịch chưa hoàn tất (ví dụ tiền rút đang chờ cổng thanh toán xử lý). |
| **Settlement account** | Tài khoản hệ thống đại diện cho tiền nằm ở đối tác thanh toán bên ngoài. |
| **Transaction (Giao dịch nghiệp vụ)** | Yêu cầu của người dùng (chuyển, nạp, rút), do `transaction-service` quản lý. Một transaction có thể sinh nhiều posting. |
| **Idempotency** | Gửi cùng một yêu cầu nhiều lần thì kết quả giống như gửi một lần. |
| **Idempotency-Key** | Header do client sinh (UUID), giúp server nhận ra yêu cầu bị gửi lặp. |
| **Replay** | Trả lại kết quả đã ghi của một yêu cầu trùng (cùng khóa idempotency, cùng nội dung) thay vì xử lý lại. Cùng khóa nhưng khác nội dung thì bị từ chối (`IDEMPOTENCY_KEY_REUSED`). |
| **Saga** | Chuỗi bước cục bộ ở nhiều service. Nếu một bước thất bại thì chạy các **bước bù trừ** (compensation) để đưa hệ thống về trạng thái nhất quán. |
| **Orchestration** | Kiểu saga có một service trung tâm (orchestrator) ra lệnh cho từng bước. |
| **Compensation** | Bước "hoàn tác" nghiệp vụ, ví dụ hoàn lại tiền đã giữ. Không phải rollback DB. |
| **Transactional Outbox** | Ghi event vào bảng `outbox` trong cùng DB transaction với dữ liệu nghiệp vụ, rồi tiến trình khác mới publish lên Kafka. |
| **Inbox / Processed events** | Bảng lưu `eventId` đã xử lý, giúp consumer bỏ qua message trùng lặp. |
| **At-least-once delivery** | Message được giao ít nhất 1 lần, có thể bị trùng, nên consumer phải idempotent. |
| **DLT (Dead Letter Topic)** | Topic chứa message xử lý thất bại sau khi đã retry hết số lần. |
| **Reconciliation (Đối soát)** | So sánh dữ liệu nội bộ với báo cáo của đối tác thanh toán để phát hiện chênh lệch. |
| **Reversal (Đảo giao dịch)** | Tạo posting ngược chiều để hủy tác động của một posting trước đó. |
| **KYC** | Know Your Customer: xác minh danh tính người dùng. Trong dự án này KYC là giả lập. |
| **PIN giao dịch** | Mã 6 số dùng để xác nhận giao dịch, tách biệt với mật khẩu đăng nhập. |
| **Minor unit** | Đơn vị tiền nhỏ nhất. VND không có đơn vị lẻ nên 1 minor unit = 1 đồng. |
| **BOLA** | Broken Object Level Authorization: lỗi cho phép user truy cập dữ liệu của user khác. |
