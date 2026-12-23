# ADR-0001: Ghi lại quyết định kiến trúc bằng ADR

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Dự án có nhiều quyết định kiến trúc mang tính đánh đổi (consistency hay availability, sync hay async...). Nếu không ghi lại, sau vài tháng chính tác giả sẽ quên **vì sao** đã chọn như vậy. Người review cũng không thấy được quá trình suy nghĩ đằng sau.

## Quyết định
Mỗi quyết định kiến trúc quan trọng được ghi thành một file ADR trong `docs/07-adr/`, đánh số tăng dần, theo template trong [README](README.md). ADR đã `Accepted` thì không sửa nội dung; muốn thay đổi thì tạo ADR mới và đánh dấu ADR cũ là `Superseded`.

## Hệ quả
- ➕ Có lịch sử quyết định rõ ràng, phục vụ tốt cho phỏng vấn và review.
- ➖ Tốn thêm thời gian viết. Giảm thiểu bằng cách giữ mỗi ADR ngắn, khoảng 1 trang.
