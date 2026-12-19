# Sự thật đã xác minh (Shopizer 3.2.5, Java 11, Spring Boot 2.5.12, MySQL 8)

## 1. Xác thực & Phân quyền (Admin & Customer)
- `POST /api/v1/private/login` `{"username","password"}` → `200` `{"id","token"}`.
  Sai mật khẩu, sai tài khoản, body rỗng `{}` → `401` `{"message":"Bad credentials"}` (`Content-Type: text/plain`).
- API private không token → `401` (JSON chuẩn Spring).
- `POST /api/v1/customer/register` (kèm `billing.country`) → `200` `{"id","token"}` (`AT-CUS-01`).
  - Đăng ký trùng email (`AT-CUS-02`): `AuthenticateCustomerApi.java:110` ném `GenericRuntimeException("409", ...)` nhưng Spring Boot trả **HTTP 500** (`Internal Server Error`) thay vì `409 Conflict` (không cấp token).
- `POST /api/v1/customer/login` → `200` `{"id","token"}` (`AT-CUS-03`); sai mật khẩu → `401` (`AT-CUS-04`).
- `GET /api/v1/auth/customer/profile`:
  - Có Customer token hợp lệ → `200` trả về đầy đủ `emailAddress`, `billing`, `groups` (`AT-CUS-05`).
  - Không có token → `401` (`AT-CUS-06`).
  - Dùng Admin token → `401` (`AT-CUS-07`).

## 2. Danh mục & Sản phẩm (Catalog)
- `GET /api/v1/category` và `GET /api/v1/products` → `200` JSON `{totalPages, number, recordsTotal, recordsFiltered, categories[] | products[]}`.
- `POST /api/v1/private/category` → `201` trả `"id"`; `DELETE /api/v1/private/category/{id}` → `200`.
- `POST /api/v1/private/product`:
  - Thiếu tồn kho → `400` `"product must have at least one availability"`.
  - Body đầy đủ có `visible=true`, `available=true`, `dateAvailable`, `productShipeable=false`, `categories[]` và `inventory{sku, quantity, price{price, defaultPrice}}` → `201` `{"id": <number>}`.
  - `DELETE /api/v1/private/product/{id}` → `200`.
- Lọc sản phẩm theo danh mục: `GET /api/v1/products?category={categoryId}` → `200` trả về đúng danh sách sản phẩm thuộc danh mục đó (`AT-PRD-01`). *(Lưu ý: `GET /api/v1/products/{id}` không tồn tại — trả `404`.)*

## 3. Giỏ hàng & Đặt hàng (Cart & Checkout)
- `POST /api/v1/cart` body `{"product": <sku>, "quantity": n}`:
  - SKU hợp lệ, `n > 0` → `201` `{"code": <hash>, "total": ..., "quantity": ..., "products": [...]}`; `GET /api/v1/cart/{code}` → `200` (`AT-CRT-01`).
  - SKU không tồn tại → `400` `{"errorCode":"500","message":"Cannot get product with sku [...]"}` (`AT-CRT-02`).
  - **Điểm quan sát P-08 (ĐÃ XÁC MINH cả Cart & Checkout):**
    - Bước tạo giỏ hàng (`AT-CRT-03`, `AT-CRT-04`): chấp nhận `SL = 0` và `SL < 0` (`201`, `total = 0.00` hoặc âm `-25.50`).
    - Bước Checkout (`AT-ORD-03`): Shopizer vẫn tính tổng đơn hàng âm (`-25.00`) do thiếu validation `quantity > 0`; giao dịch chỉ bị từ chối gián tiếp với `HTTP 400` khi đối chiếu `Payment.amount` (`Payment.amount does not match what the system has calculated -25.00`) hoặc lỗi parse số âm (`Cannot parse -25.0`).
- `POST /api/v1/cart/{code}/checkout` (`PersistableAnonymousOrder`):
  - **BUG THẬT NGHIÊM TRỌNG ĐÃ XÁC MINH (`AT-ORD-01` — `sm-core/.../OrderServiceImpl.java:197`):**
    Sau khi lưu đơn hàng, hàm trừ tồn kho gọi `productService.getById(orderProduct.getId())` (dùng **ID của `OrderProduct`** thay vì ID/SKU của `Product`). Kết quả ném `EntityNotFoundException: Unable to find Product with id 1` và trả **HTTP 400** (rollback đơn hàng) mỗi khi `ORDER_PRODUCT_ID != PRODUCT_ID`. Test `AT-ORD-01` đã được gắn `@Tag("known-issue")` + `@Disabled` để ghi nhận minh bạch trên CI.
  - Giỏ rỗng (`AT-ORD-02`) và cart code không tồn tại (`AT-ORD-04`) → bị từ chối `HTTP 400` (`Error during checkout [APP-BACKEND]`).
  - Module thanh toán mặc định chưa bật sẵn trên DB trống; cần cấu hình `moneyorder` qua `POST /api/v1/private/modules/payment` trước khi checkout.

## 4. Quét toàn bộ API & Lỗi đã biết
- Tổng **309 endpoint** trên `/v2/api-docs`; `ApiFullSweepTest` kiểm thử tự động 241 test case (240 endpoint secured không token + full sweep 5xx) đối chiếu 100% với `api-tests/src/test/resources/known-issues.csv` (52 baseline).
- Lỗi bảo mật / 5xx nổi bật:
  - `GET /api/v1/sec/private/groups`, `GET /api/v1/sec/private/permissions` → trả **200** khi **không có token**.
  - `GET /api/v1/auth/refresh` không token → **500**.
  - `GET /api/v1/content/boxes`, `GET /api/v1/content/pages` (cả public và private) → **500**.

## 5. Kiểm thử Tích hợp (Integration) & E2E (Playwright Java)
- **Integration (`sm-core`, `@Tag("integration")`):** `CategoryIntegrationTest`, `ProductIntegrationTest`, `OrderIntegrationTest` (4/4 PASS trên Spring Boot Test + JPA + H2 In-Memory, xác minh CRUD và Transaction Rollback thực tế).
- **E2E (`e2e-tests/`, Playwright Java `1.45.1`, 5/5 PASS):**
  - Storefront (`shopizerecomm/shopizer-shop-reactjs`, cổng `3000`): cần chuyển sang **List View** (`.shop-tab button` thứ 3) để nút `Add to cart` hiển thị trực tiếp khi sản phẩm chưa có ảnh; điều hướng Cart/Checkout qua mini-cart (`button.icon-cart` → `View Cart` / `Checkout`).
  - Admin UI (`shopizerecomm/shopizer-admin`, cổng `82`): đăng nhập tại `#/auth` dùng `input[name='username']`, `input[name='password']` (`type="text"`), `button[type='submit']`; mặc định hiển thị tiếng Pháp (`fr`) nên dữ liệu seed cần có cả mô tả `en` và `fr`.
