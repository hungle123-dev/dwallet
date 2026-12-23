# ADR-0005: Transactional Outbox với polling relay

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Vấn đề **dual-write**: service cần cập nhật DB **và** publish event lên Kafka. Hai thao tác này không nằm chung một transaction:
- Commit DB xong rồi crash trước khi publish thì **mất event**.
- Publish trước rồi DB rollback thì có **event "ma"** (event của việc không xảy ra).

## Quyết định
- Ghi event vào bảng `outbox` **trong cùng DB transaction** với dữ liệu nghiệp vụ.
- **Polling relay** (`@Scheduled`, 500ms) đọc `outbox` bằng `FOR UPDATE SKIP LOCKED`, publish lên Kafka, rồi đánh dấu `published_at`.
- Đảm bảo **at-least-once**. Consumer khử trùng bằng `processed_events` (inbox).
- Đóng gói trong `libs/common-messaging` để mọi service dùng chung.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| Publish trực tiếp sau commit | Đơn giản | Mất event khi crash |
| Kafka transactions + DB | | Không phải transaction chung với PostgreSQL |
| **Outbox + polling** | Đơn giản, không cần thêm hạ tầng, dễ hiểu | Độ trễ ~0,5s, tạo tải query lên DB |
| Outbox + Debezium CDC | Độ trễ thấp, không polling | Thêm Kafka Connect và Debezium, cấu hình phức tạp |

## Hệ quả
- ➕ Không mất event, không có event "ma".
- ➖ Event có thể bị trùng, nên consumer phải idempotent (đã là quy tắc bắt buộc).
- ➖ Thứ tự chỉ đảm bảo theo `aggregate_id` (Kafka key).
- 📝 Lộ trình: M4 có thể thay polling bằng Debezium, coi như một bài tập nâng cấp.
