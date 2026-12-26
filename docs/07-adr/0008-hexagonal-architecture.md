# ADR-0008: Hexagonal architecture bên trong mỗi service

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-26

## Bối cảnh
Luật ghi sổ, máy trạng thái và hạn mức là phần quan trọng nhất của dự án, và cần test được mà không phải chạy database hay web server. Mỗi service cũng nhận việc từ nhiều phía (REST, Kafka) và gọi ra nhiều phía (database, service khác, cổng thanh toán). Các service cần chung một khuôn để đọc một service là hiểu các service còn lại.

## Quyết định
- Mỗi service theo Hexagonal Architecture, dựa trên [hexagonal-architecture-template](https://github.com/kamilmazurek/hexagonal-architecture-template) của Kamil Mazurek. Chi tiết và những chỗ khác template: [Cấu trúc source code](../02-architecture/source-structure.md).
- `application` chứa nghiệp vụ và chỉ biết các **port** (interface). `infrastructure` chứa **adapter** nối port với REST, database, Kafka và service khác.
- Dùng Lombok để giảm code lặp, Spring Data JPA để truy cập database, OpenAPI để sinh interface và DTO của API.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| Phân lớp (controller → service → repository) | Ít file nhất, quen thuộc | Nghiệp vụ dính vào JPA entity |
| **Hexagonal theo template có sẵn** | Nghiệp vụ test riêng được, đổi cổng thanh toán không đụng nghiệp vụ, có mẫu chạy được để đối chiếu | Nhiều file hơn, phải đổi qua lại giữa DTO, model và entity |
| Clean Architecture đầy đủ | Tách bạch nhất | Quá nặng cho quy mô dự án |

## Hệ quả
- ➕ Mọi service có cùng cấu trúc và cùng đường đi của một request.
- ➖ Thêm một trường dữ liệu phải sửa ở API, model và entity.
- 📝 api-gateway không có nghiệp vụ nên không theo khuôn này.
