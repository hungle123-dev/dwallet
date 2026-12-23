# ADR-0008: Hexagonal architecture bên trong mỗi service

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Logic tiền tệ (posting, state machine, hạn mức) cần được unit test kỹ, nhanh, không cần Spring context hay DB. Kiến trúc layered truyền thống (controller → service → repository) thường để domain lệ thuộc vào JPA entity và annotation của framework.

## Quyết định
- Mỗi service theo **Ports & Adapters**: `domain` (thuần Java) ← `application` (use case, transaction) ← `adapter` (web, messaging, persistence, client).
- JPA entity tách khỏi domain model, map viết tay ở adapter persistence (method `toDomain`, constructor từ domain).
- Quy tắc phụ thuộc được kiểm tra tự động bằng **ArchUnit** trong CI.
- Với service rất mỏng (notification, gateway) được phép đơn giản hóa thành layered.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| Layered truyền thống | Quen thuộc, ít code | Domain dính chặt vào framework, khó unit test |
| **Hexagonal** | Domain test được độc lập, dễ thay adapter (ví dụ đổi payment provider) | Nhiều class và mapper hơn |
| Clean Architecture đầy đủ | Rất tách bạch | Quá nặng cho quy mô dự án |

## Hệ quả
- ➕ Domain test chạy trong vài mili-giây, coverage cao dễ đạt.
- ➕ Thay `SimulatorPaymentAdapter` bằng `StripeAdapter` mà không đụng domain.
- ➖ Boilerplate mapping. Giảm bằng Java records; map viết tay để đọc thẳng được, không có code sinh ẩn.
