# ADR-0010: Dùng payment simulator thay cổng thanh toán thật

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Tích hợp cổng thanh toán thật (VNPay, MoMo) đòi hỏi tài khoản merchant, và môi trường sandbox thường hạn chế. Ngoài ra rất khó tạo **có chủ đích** các kịch bản lỗi (webhook trùng, webhook chậm, payout thất bại) để chứng minh hệ thống chịu lỗi tốt.

## Quyết định
- Viết `payment-simulator` (Spring Boot, nhỏ): trang checkout, webhook có ký HMAC, API payout, file đối soát.
- Hỗ trợ **chaos flags**: tỉ lệ lỗi, độ trễ webhook, gửi webhook trùng, gửi lệch số tiền (cho đối soát).
- payment-service giao tiếp qua `PaymentProviderPort`. Simulator chỉ là một adapter.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| VNPay/MoMo sandbox | Thực tế | Cần đăng ký, khó tạo lỗi có chủ đích, phụ thuộc mạng ngoài |
| Stripe test mode | Tài liệu tốt, có webhook CLI | Không phải VND-first, cần tài khoản |
| WireMock | Nhanh | Không có trạng thái, không mô phỏng được luồng checkout hay payout |
| **Simulator tự viết** | Kiểm soát hoàn toàn, chạy offline, test chaos được | Tốn công viết thêm một service |

## Hệ quả
- ➕ E2E và chaos test chạy hoàn toàn trong Docker Compose.
- 📝 Giai đoạn Could: thêm `StripeTestModeAdapter` để chứng minh adapter thay thế được.
