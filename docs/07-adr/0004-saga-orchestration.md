# ADR-0004: Saga kiểu orchestration trong transaction-service

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Nạp và rút tiền trải qua nhiều service (transaction, wallet, payment) và một hệ thống bên ngoài. Không thể dùng một DB transaction chung, và 2PC/XA thì không phù hợp vì không được Kafka hay cổng thanh toán hỗ trợ, còn làm giảm availability. Cần một cơ chế đảm bảo: hoặc tất cả các bước hoàn tất, hoặc các bước đã làm được bù trừ.

## Quyết định
- Dùng **Saga Orchestration**. `transaction-service` là orchestrator, giữ **máy trạng thái** của từng giao dịch trong DB của mình.
- Orchestrator gửi command (REST hoặc Kafka) và nhận phản hồi qua event.
- Mỗi bước có compensation tương ứng (ví dụ `WITHDRAW_HOLD` ↔ `WITHDRAW_RELEASE`).
- Tự viết state machine gọn nhẹ (enum + bảng chuyển trạng thái), **không** dùng framework saga (Axon, Temporal) để giữ code minh bạch.
- **P2P transfer không dùng saga nhiều bước**: chỉ một posting cục bộ trong wallet-service.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| **Orchestration** | Luồng tập trung một chỗ, dễ đọc, dễ debug, dễ thêm timeout | Orchestrator là điểm tập trung logic |
| Choreography | Service ít coupling hơn | Luồng nằm rải rác, khó biết giao dịch đang ở đâu, dễ có vòng lặp event |
| 2PC / XA | Nhất quán mạnh | Kafka và payment provider không hỗ trợ, block tài nguyên, giảm availability |
| Temporal / Camunda | Đã có sẵn durable workflow, retry | Thêm hạ tầng nặng, che khuất cơ chế cần thể hiện trong portfolio |

## Hệ quả
- ➕ Trạng thái mọi giao dịch truy vấn được ở một nơi (`transactions` + `transaction_status_history`).
- ➖ Phải tự xử lý timeout, recovery job, idempotency ở từng bước.
- 📝 Có thể nâng lên Temporal sau này mà không đổi domain logic của wallet hay payment.
