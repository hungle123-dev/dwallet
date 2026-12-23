# Architecture Decision Records (ADR)

ADR ghi lại **một** quyết định kiến trúc quan trọng: bối cảnh, lựa chọn, các phương án đã cân nhắc và hệ quả. Định dạng theo Michael Nygard.

| # | Tiêu đề | Trạng thái | Ngày |
|---|---|---|---|
| [0001](0001-record-architecture-decisions.md) | Ghi lại quyết định kiến trúc bằng ADR | Accepted | 2026-12-22 |
| [0002](0002-microservices-database-per-service.md) | Microservices với database-per-service | Accepted | 2026-12-22 |
| [0003](0003-double-entry-ledger.md) | Sổ cái kế toán kép, tiền là số nguyên minor unit | Accepted | 2026-12-22 |
| [0004](0004-saga-orchestration.md) | Saga kiểu orchestration trong transaction-service | Accepted | 2026-12-22 |
| [0005](0005-transactional-outbox.md) | Transactional Outbox với polling relay | Accepted | 2026-12-22 |
| [0006](0006-keycloak-for-identity.md) | Dùng Keycloak cho identity | Accepted | 2026-12-22 |
| [0007](0007-sync-vs-async-communication.md) | Quy tắc chọn REST đồng bộ hay Kafka bất đồng bộ | Accepted | 2026-12-22 |
| [0008](0008-hexagonal-architecture.md) | Hexagonal architecture bên trong mỗi service | Accepted | 2026-12-22 |
| [0009](0009-pessimistic-locking-for-balances.md) | Pessimistic locking khi cập nhật số dư | Accepted | 2026-12-22 |
| [0010](0010-payment-simulator.md) | Dùng payment simulator thay cổng thanh toán thật | Accepted | 2026-12-22 |

## Template

```markdown
# ADR-XXXX: <Tiêu đề>

- **Trạng thái:** Proposed | Accepted | Deprecated | Superseded by ADR-YYYY
- **Ngày:** YYYY-MM-DD

## Bối cảnh
Vấn đề gì cần quyết định? Ràng buộc nào?

## Quyết định
Chúng ta sẽ ...

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |

## Hệ quả
Tích cực / Tiêu cực / Việc cần làm theo.
```
