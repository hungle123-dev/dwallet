# Bộ tài liệu kỹ thuật: dwallet

| | |
|---|---|
| **Phiên bản** | 0.1 (Draft) |
| **Cập nhật** | 2026-12-24 |
| **Tác giả** | _(điền tên)_ |

## Danh mục tài liệu

| # | Tài liệu | Trả lời câu hỏi | Người đọc chính |
|---|---|---|---|
| 01 | [Software Requirements Specification (SRS)](01-requirements/SRS.md) | Hệ thống **phải làm gì**? | Tất cả |
| 02 | [Software Architecture Document (SAD)](02-architecture/architecture.md) | Hệ thống **được chia và kết nối thế nào**? | Dev, reviewer |
| 03 | [Software Design Document (SDD)](03-design/service-design.md) | Từng service **hoạt động bên trong ra sao**? | Dev |
| 04 | [Database Design](04-data/database-design.md) | Dữ liệu **được lưu thế nào**? | Dev |
| 05 | [API Specification](05-api/api-specification.md) | Client **gọi API nào, nhận gì**? | Dev, frontend |
| 06 | [Event Catalog](06-events/event-catalog.md) | Service **trao đổi sự kiện gì** qua Kafka? | Dev |
| 07 | [Architecture Decision Records](07-adr/README.md) | **Vì sao** chọn cách này mà không chọn cách khác? | Reviewer, interviewer |
| 08 | [Security Design](08-security/security-design.md) | Hệ thống **được bảo vệ thế nào**? | Dev, reviewer |
| 09 | [Test Strategy](09-testing/test-strategy.md) | **Làm sao biết** hệ thống chạy đúng? | Dev, QA |
| 10 | [Deployment & Operations](10-operations/deployment-and-operations.md) | **Chạy, giám sát, xử lý sự cố** thế nào? | DevOps, dev |
| 11 | [Roadmap & Backlog](11-project/roadmap.md) | **Làm gì trước, làm gì sau**? | Tất cả |
| 11b | [Task Backlog](11-project/backlog.md) | Mỗi milestone gồm **những task nào, theo thứ tự nào**? | Dev |
| 12 | [Engineering Conventions](11-project/engineering-conventions.md) | **Viết code, commit, review** theo chuẩn nào? | Dev |
| — | [Glossary](glossary.md) | Thuật ngữ nghĩa là gì? | Tất cả |

## Gợi ý thứ tự đọc

- **Interviewer / reviewer, 15 phút:** SAD (mục 1–5) → ADR-0003, ADR-0004, ADR-0005 → SDD mục 3 (Ledger)
- **Developer mới:** SRS → SAD → SDD → Database → API → Event Catalog → Conventions
- **Trước khi code một tính năng:** tìm FR-xxx trong SRS → luồng tương ứng trong SDD → API/Event → test case trong Test Strategy

## Quy ước tài liệu

- Viết bằng Markdown, sơ đồ bằng **Mermaid** (GitHub tự hiển thị).
- Mỗi yêu cầu có **ID** (`FR-TRF-01`, `NFR-PERF-01`, `BR-03`...) để truy vết từ yêu cầu tới thiết kế và test.
- Tài liệu là **living document**: khi code khác với tài liệu, sửa tài liệu trong cùng Pull Request.
- Quyết định kiến trúc quan trọng phải có ADR. Không sửa ADR đã `Accepted`; nếu đổi ý thì tạo ADR mới với trạng thái `Supersedes ADR-xxxx`. Được **thêm** mục có ngày ở cuối (`Ghi chú triển khai`, `Đính chính`) để ghi cách code đã làm hoặc sửa một câu sai sự thật, miễn là quyết định không đổi. Các dòng cũ giữ nguyên, để đọc lại thấy được ADR ban đầu đã viết gì.
- Trạng thái tài liệu: `Draft` → `Review` → `Approved`.
