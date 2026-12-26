# ADR-0006: Dùng Keycloak cho identity

- **Trạng thái:** Accepted
- **Ngày:** 2026-12-22

## Bối cảnh
Hệ thống cần đăng ký, đăng nhập, refresh token, phân quyền theo role, token cho service-to-service, và có thể cả MFA. Tự viết phần này vừa tốn công vừa dễ có lỗ hổng bảo mật (lưu mật khẩu, quản lý session, ký token).

## Quyết định
- Dùng **Keycloak** làm OIDC Identity Provider, realm `dwallet` được import từ `docker/keycloak/dwallet-realm.json`.
- Client:
  - `dwallet-web` (public, Authorization Code + PKCE) cho người dùng
  - `transaction-service` (confidential, Client Credentials) cho lời gọi nội bộ
  - `dwallet-dev` (public, lấy token bằng mật khẩu) chỉ để thử API ở máy dev
- Realm role: `USER` (mặc định cho mọi user mới), `ADMIN`, `INTERNAL_SERVICE` (gán cho service account, bảo vệ `/internal/**`).
  - Dùng **role** chứ không dùng client scope `internal`: khai báo `clientScopes` trong file import realm sẽ *thay thế* toàn bộ scope mặc định (`roles`, `profile`, `email`...), làm token mất `realm_access`.
- Issuer cố định `KC_HOSTNAME=http://localhost:8180`: token lấy từ host hay từ container đều có cùng `iss`. Service lấy khóa qua `jwk-set-uri` nội bộ (`http://keycloak:8080/...`) và vẫn kiểm `iss` bằng `issuer-uri`.
- Mọi service là **OAuth2 Resource Server**, kiểm JWT qua JWKS.
- `user-service` chỉ lưu **profile nghiệp vụ**. Thông tin đăng nhập nằm hoàn toàn ở Keycloak. `users.id` = `sub` của Keycloak.
- PIN giao dịch **không** lưu ở Keycloak, vì đây là dữ liệu nghiệp vụ do user-service quản lý.

## Các phương án đã cân nhắc
| Phương án | Ưu | Nhược |
|---|---|---|
| Tự viết auth-service (Spring Security + JWT) | Hiểu sâu cơ chế | Dễ sai bảo mật, tốn thời gian, không phải trọng tâm dự án |
| **Keycloak** | Chuẩn OIDC, miễn phí, chạy Docker được, có admin UI | Image nặng (~500MB RAM), phải học cấu hình |
| Auth0 / Cognito | Managed | Phụ thuộc cloud, không chạy offline được |

## Hệ quả
- ➕ Có đầy đủ tính năng auth chuẩn ngành mà không phải tự viết.
- ➖ Đồng bộ user giữa Keycloak và user-service đi qua bước onboarding do client gọi.
- 📝 Có thể thay bằng Keycloak Event Listener SPI để tự động hóa onboarding.
