# TÓM TẮT AUDIT PROJECT KIỂM THỬ SHOPIZER

- **Chuyên đề:** Kiểm thử đa tầng kết hợp CI/CD
- **Nhánh kiểm tra:** `do-an-kiem-thu` | **Ngày:** 2026-12-08
- **Đánh giá sẵn sàng tổng thể:** **~55–60%** (Nền tảng Unit Test & API Test tốt, nhưng chưa đủ để nghiệm thu vì thiếu E2E, Integration trong CI, Order API và CD).

---

## 1. Bạn ĐÃ làm được những gì?

- **Unit Testing (Tầng 1) rất tốt — 421/421 PASS (đã xác minh trực tiếp):**
  - 8 class test ở `sm-core` (317 tests) và 5 class test ở `sm-shop` (104 tests) dùng JUnit 5 + Mockito + AssertJ, cô lập hoàn toàn khỏi DB và Spring Context.
  - Bao phủ logic nghiệp vụ thực tế (giá, khuyến mãi, đơn hàng, giỏ hàng, JWT/RBAC, sản phẩm, danh mục, tồn kho, khách hàng, thanh toán).
- **JaCoCo Coverage:** Đã tích hợp sinh báo cáo coverage tự động khi chạy Unit Test.
- **API Testing (Tầng 3) có nền móng chuyên nghiệp (`api-tests/`):**
  - Tách module Maven riêng dùng RestAssured + JUnit 5 + AssertJ.
  - Có `CatalogFixture` tạo & dọn dẹp dữ liệu LIFO sạch sẽ.
  - Đã kiểm thử Login (`AT-AUT-01..04`), Private Auth (`AT-AUT-05..06`), Catalog cơ bản (`AT-CAT-01`, `AT-PRD-01`), Cart (`AT-CRT-01..04` kèm baseline lỗi `P-08`).
  - Đã xây dựng `ApiFullSweepTest` quét tự động 309 endpoint từ Swagger theo `known-issues.csv` — phát hiện được các lỗi thật của Shopizer (lỗi 500, lỗ hổng không kiểm tra token ở `/api/v1/sec/private/groups` và `/permissions`).
- **GitHub Actions CI (`.github/workflows/ci.yml`):** Đã tự động hóa 3 job (`unit-tests`, `build`, `api` với MySQL 8 container + khởi động backend + upload Surefire/JaCoCo artifacts).

---

## 2. Bạn ĐANG THIẾU những gì?

1. **E2E Testing (0%):** Hoàn toàn chưa có Playwright/Cypress/Selenium; 5/5 test case `ET-*` trong ma trận đều chưa làm.
2. **Integration Testing trong CI (0% trong CI):** Các file test tích hợp trong `sm-core`/`sm-shop` đều là đồ cũ của upstream (nhiều `@Ignore`) và không hề được chạy trong `ci.yml`.
3. **API Test cho luồng Order/Checkout (`AT-ORD-01`) & Customer:** Chưa kiểm thử đặt hàng từ giỏ, chưa kiểm chứng lỗi `P-08` (SL <= 0) ở bước checkout, chưa test Customer API.
4. **CD Pipeline (0%):** Chưa có bước build Docker image chuẩn / push lên registry (`ghcr.io`) hoặc deploy staging + Smoke Test.
5. **Coverage Quality Gate:** Chưa có bước chặn build khi coverage tụt dưới ngưỡng.
6. **Môi trường chuẩn hóa:** Chưa có `docker-compose.yml` đồng bộ local và CI.

---

## 3. Bạn ĐANG LÀM SAI những gì?

1. **Báo cáo CI Step Summary bị thiếu và sai logic (`.github/workflows/ci.yml` dòng 64–82):**
   - Bỏ sót `OrderServiceImpl` và `ShoppingCartFacadeImpl` khỏi bảng thống kê JaCoCo.
   - In cứng `✅ PASS` ngay cả khi job lỗi hoặc coverage chỉ có 5%.
2. **Chạy trùng lặp trong `api-tests`:** Cả `ApiSweepTest` (hardcode known-issues) và `ApiFullSweepTest` (đọc `known-issues.csv`) đều chạy cùng lúc trên CI -> dư thừa và dễ lệch dữ liệu. `LoginApiTest` không kế thừa `ApiBase`.
3. **Build thừa 2 lần trong CI:** Job `build` chạy `install` xong không truyền jar, job `api` lại phải `package` lại từ đầu.
4. **Không upload file `api-full-sweep.csv`** lên GitHub Actions Artifacts.
5. **Commit rác log vào Git:** 12+ file `.log`, `.csv`, `.txt` tạm (`cart.log`, `run1.log`, `sweep.log`, `run1.csv`, ...) và file trùng `docs/FACTS.md.txt`, `.circleci/config.yml` cũ của upstream vẫn nằm trong repo.
6. **Tài liệu ma trận bị lệch thực tế:** `docs/test_cases_sheet3.txt` vẫn ghi "Chưa làm" cho các Unit Test và `AT-CRT-01` đã hoàn thành.

---

## 4. Việc gì CẦN SỬA TRƯỚC? (Ưu tiên ngay lập tức)

1. **Sửa `.github/workflows/ci.yml`:** Bổ sung class thiếu vào bảng JaCoCo Summary, bỏ hardcode `✅ PASS`, upload thêm `api-full-sweep.csv`, bỏ build thừa 2 lần.
2. **Gộp `ApiSweepTest` vào `ApiFullSweepTest`** (chỉ giữ 1 nguồn `known-issues.csv`) và cho `LoginApiTest` kế thừa `ApiBase`.
3. **Dọn sạch repository:** Gỡ các file `.log`/`run*.csv` tạm khỏi git, thêm vào `.gitignore`, xóa `docs/FACTS.md.txt` và `.circleci/config.yml`.
4. **Cập nhật lại `docs/Ma_tran_truy_vet_va_test_case.xlsx`** cho khớp thực tế.

---

## 5. Cần làm thêm những gì để HOÀN THÀNH CHUYÊN ĐỀ?

1. **Hoàn thiện API Testing:** Viết `OrderCheckoutApiTest` (`AT-ORD-01` + kiểm chứng `P-08`), `CustomerApiTest`, và bổ sung `CatalogFixture` vào `CatalogApiTest`.
2. **Bổ sung Integration Testing vào CI:** Viết 2–3 Integration Test mới gắn `@Tag("integration")` ở `sm-core` (kiểm thử Service–Repository–DB thật) và thêm job `integration-tests` vào `ci.yml`.
3. **Triển khai E2E Testing:** Dựng `e2e-tests/` bằng **Playwright** + `docker-compose.e2e.yml` cho 3–5 luồng chính (`ET-PRD-01`, `ET-CRT-01`, `ET-ORD-01`, `ET-ADM-01`) và đưa vào job `e2e-tests` của CI.
4. **Hoàn thiện CD Pipeline:** Sửa `sm-shop/Dockerfile` (dùng `eclipse-temurin:11-jre-alpine`), thêm job CD tự động build & push Docker image lên `ghcr.io` (hoặc deploy staging + Smoke Test `/actuator/health`) sau khi cả 4 tầng test PASS.
5. **Tạo bằng chứng nghiệm thu:** Thử tạo 1 PR có lỗi để chứng minh CI chặn merge, sau đó chạy full pipeline xanh toàn bộ và lưu báo cáo tổng hợp (Surefire, JaCoCo, API Sweep CSV, Playwright HTML Report).

*(Xem phân tích chi tiết, số liệu từng class và roadmap 5 giai đoạn tại `reports/PROJECT_AUDIT_REPORT.md`.)*
