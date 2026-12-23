# ADR-0003: Sổ cái kế toán kép, tiền là số nguyên minor unit

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Cách đơn giản nhất để làm ví là có một cột `balance` rồi `UPDATE balance = balance - x`. Cách này có nhiều vấn đề:
- Không có lịch sử. Không trả lời được câu hỏi "vì sao số dư là X".
- Lỗi logic có thể âm thầm sinh ra hoặc làm mất tiền mà không ai phát hiện.
- Không đối soát được.

Thêm nữa, kiểu số thực (`double`) gây sai số làm tròn (`0.1 + 0.2 ≠ 0.3`).

## Quyết định
1. Dùng **double-entry ledger**: mọi biến động tiền là một `ledger_transaction` gồm ≥ 2 `ledger_entries` có Σ DEBIT = Σ CREDIT.
2. Tiền hệ thống (nạp, rút, phí) đi qua **system accounts**, nên tổng số dư toàn hệ thống luôn bằng 0.
3. Bút toán **append-only**. Sửa sai bằng posting `REVERSAL`.
4. `accounts.balance` là **giá trị cache** của tổng bút toán. Nó được cập nhật trong cùng transaction với việc ghi bút toán, và được kiểm tra định kỳ bằng job.
5. Tiền lưu dưới dạng `BIGINT` minor unit kèm `currency`. Trong Java là `long` bọc trong value object `Money`. Không dùng `double`/`float`.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| Chỉ cột `balance` | Đơn giản nhất | Không audit, không đối soát được |
| `balance` + bảng `transactions` (single-entry) | Có lịch sử | Không có bất biến cân bằng, khó phát hiện lỗi |
| **Double-entry** | Có bất biến kiểm chứng được, audit đầy đủ, chuẩn kế toán | Phức tạp hơn, ghi nhiều dòng hơn |
| Tính số dư từ bút toán mỗi lần đọc (không cache) | Không bao giờ lệch | Chậm khi lịch sử lớn |
| `NUMERIC(19,4)` / `BigDecimal` | Hỗ trợ đơn vị lẻ | Không cần cho VND, chậm hơn, dễ quên `setScale` |

## Hệ quả
- ➕ Các bất biến INV-1..INV-7 ([SDD §3.3](../03-design/service-design.md#33-bất-biến-invariants)) kiểm chứng được bằng SQL.
- ➕ Sao kê có `balance_after` cho từng dòng.
- ➖ Cần thiết kế kỹ các posting rule cho từng loại nghiệp vụ.
- 📝 Khi hỗ trợ tiền có đơn vị lẻ (USD), số tiền vẫn là `long` (cent). Mỗi currency có `minorUnits` riêng.
