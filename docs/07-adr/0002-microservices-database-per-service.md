# ADR-0002: Microservices với database-per-service

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Mục tiêu của dự án là thể hiện năng lực thiết kế hệ thống phân tán cho bài toán tài chính. Các domain có ranh giới khá rõ: định danh người dùng, sổ cái, điều phối giao dịch, tích hợp thanh toán, thông báo. Mỗi domain có đặc tính tải và mức độ quan trọng khác nhau.

## Quyết định
- Chia hệ thống thành 6 service theo **bounded context**: gateway, user, wallet, transaction, payment, notification.
- Mỗi service **sở hữu database riêng**. Không service nào đọc hay ghi DB của service khác.
- Local dev: một PostgreSQL instance, 5 database logic, mỗi DB một user với quyền giới hạn.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| Modular monolith | Đơn giản, transaction ACID xuyên module | Không thể hiện được kỹ năng hệ phân tán, vốn là mục tiêu chính của portfolio |
| Microservices + shared DB | Dễ query chéo | Coupling ở tầng dữ liệu (distributed monolith), không deploy độc lập được |
| **Microservices + DB-per-service** | Độc lập, ranh giới rõ, scale riêng | Phải giải quyết nhất quán liên service (saga, outbox) |

## Hệ quả
- ➕ Ranh giới rõ, đúng thông lệ ngành.
- ➖ Không join chéo service được. Phải dùng API composition hoặc event-carried state.
- ➖ Cần saga ([ADR-0004](0004-saga-orchestration.md)) và outbox ([ADR-0005](0005-transactional-outbox.md)).
- 📝 Giữ số service **ít** nhất có thể. Không tách thêm khi chưa có lý do rõ ràng.
