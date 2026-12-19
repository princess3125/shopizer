# BÁO CÁO AUDIT TOÀN DIỆN PROJECT KIỂM THỬ SHOPIZER

- **Chuyên đề:** Kiểm thử đa tầng kết hợp CI/CD
- **Dự án kiểm toán:** `shopizer` (nhánh hiện tại: `do-an-kiem-thu`, commit `289ed1279`)
- **Ngày thực hiện audit:** 2026-12-08
- **Vai trò đánh giá:** Technical Lead / Senior QA Engineer / DevOps Engineer
- **Nguyên tắc:** Đánh giá dựa trên bằng chứng mã nguồn, file cấu hình, lịch sử git và kết quả thực thi thực tế; không sửa đổi mã nguồn ứng dụng.

---

## 1. Tổng quan Project

Dự án được fork/phát triển từ nền tảng thương mại điện tử mã nguồn mở **Shopizer (v3.2.5 / nhánh gốc 3.2.7)** để xây dựng hệ thống **Kiểm thử đa tầng kết hợp CI/CD** trên nhánh `do-an-kiem-thu`.

Tại thời điểm audit, dự án đã đạt được bước tiến rất đáng kể ở **Tầng 1 (Pure Unit Testing + JaCoCo)** và đặt được nền móng tốt ở **Tầng 3 (API Testing độc lập bằng RestAssured + API Sweep + CI trên GitHub Actions)**. Tuy nhiên, dự án hiện **chưa hoàn chỉnh để bảo vệ/nghiệm thu chuyên đề "Kiểm thử đa tầng kết hợp CI/CD"** vì còn thiếu hoàn toàn **Tầng E2E**, bỏ ngỏ **Tầng Integration Testing trong CI**, thiếu **API Order/Checkout (`AT-ORD-01`)**, chưa có **CD Pipeline**, chưa có **Coverage Quality Gate**, và tồn tại một số lỗi cấu hình/báo cáo trong CI cũng như rác log trong repository.

---

## 2. Công nghệ và Kiến trúc

### 2.1. Công nghệ sử dụng
| Thành phần | Công nghệ / Phiên bản | Bằng chứng |
| :--- | :--- | :--- |
| Ngôn ngữ | Java 11 (Temurin) | `pom.xml` (`<java.version>11</java.version>`), `.github/workflows/ci.yml` |
| Framework Backend | Spring Boot `2.5.12`, Spring Data JPA, Spring Security, Spring Actuator | `pom.xml`, `sm-core/pom.xml`, `sm-shop/pom.xml` |
| Build Tool | Apache Maven + Maven Wrapper (`mvnw`, `mvnw.cmd`) | `pom.xml`, `.mvn/wrapper/` |
| Cơ sở dữ liệu | MySQL 8 (chạy runtime & API test), H2 In-Memory (unit/integration test có sẵn) | `sm-shop/src/main/resources/database.properties`, `sm-core/src/test/resources/database.properties`, `.github/workflows/ci.yml` |
| API Docs & Auth | Swagger 2 (`springfox-swagger2 2.9.2`), JWT (`io.jsonwebtoken:jjwt 0.8.0`) | `pom.xml`, `sm-shop/pom.xml` |
| Unit Test Stack | JUnit 5 (Jupiter) + JUnit Vintage Engine (cho test cũ JUnit 4), Mockito, AssertJ | `pom.xml`, `sm-core/pom.xml`, `sm-shop/pom.xml` |
| API Test Stack | RestAssured `5.4.0`, JUnit 5 `5.10.2`, AssertJ `3.25.3`, Jackson `2.17.0` | `api-tests/pom.xml` |
| Code Coverage | JaCoCo Maven Plugin `0.8.8` | `pom.xml` (dòng 486–505) |
| CI/CD | GitHub Actions (`.github/workflows/ci.yml`), còn sót CircleCI upstream (`.circleci/config.yml`) | `.github/workflows/ci.yml`, `.circleci/config.yml` |
| Containerization | Dockerfile cũ của upstream (`adoptopenjdk/openjdk11-openj9:alpine`) | `sm-shop/Dockerfile` |

### 2.2. Cấu trúc thư mục và Kiến trúc tổng thể
```text
shopizer/
├── pom.xml                      # Root POM (5 modules backend + JaCoCo plugin)
├── sm-core-model/               # JPA Entities & Domain Models (không có test)
├── sm-core-modules/             # Interface mở rộng (Payment, Shipping, CMS - không có test)
├── sm-core/                     # Business Services, Repositories, Utils + 8 Unit Tests mới + 21 Legacy Integration Tests
├── sm-shop-model/               # DTOs (Persistable/Readable models - không có test)
├── sm-shop/                     # REST Controllers, Facades, Security/JWT + 5 Unit Tests mới + 13 Legacy Integration Tests
├── api-tests/                   # Project Maven ĐỘC LẬP cho API Black-box Testing (RestAssured)
├── .github/workflows/ci.yml     # Pipeline CI đa tầng trên GitHub Actions
├── .circleci/config.yml         # File CI/CD cũ của Shopizer upstream (không còn phù hợp)
├── docs/                        # Tài liệu chuyên đề (FACTS.md, Ma_tran_truy_vet_va_test_case.xlsx, ...)
├── sql/test_data/               # Bản sao script SQL dữ liệu test (chưa tích hợp vào CI)
└── *.log, *.csv, *.txt          # Nhiều file log/tạm bị commit trực tiếp vào root repo
```

### 2.3. Đánh giá mức độ phù hợp với chuyên đề
- **Điểm mạnh:**
  - Tách biệt rõ ràng giữa **White-box Pure Unit Test** (nằm trong `sm-core` và `sm-shop`, chạy độc lập trong bộ nhớ, không phụ thuộc DB/Spring) và **Black-box API Test** (project Maven độc lập `api-tests/`, gọi HTTP thật qua `RestAssured` tới server đang chạy).
  - Kiến trúc phân tầng rõ ràng (`Controller -> Facade -> Service -> Repository -> DB`), rất lý tưởng để minh họa mô hình tháp kiểm thử (Test Pyramid).
- **Điểm yếu:**
  - Shopizer là headless backend (không có mã nguồn Frontend UI trong repo này). Nếu chuyên đề có yêu cầu E2E trên giao diện web (như `ET-PRD-01..ET-ADM-02` trong `docs/test_cases_sheet3.txt`), repo hiện thiếu hoàn toàn frontend/docker-compose hoặc giải pháp chạy `shopizer-shop-reactjs` / `shopizer-admin` để thực thi E2E.
  - Thư mục gốc bị ô nhiễm bởi 12+ file log/output tạm được track trong git (`cart.log`, `run1.log`, `run2.log`, `sweep.log`, `fullsweep.log`, `probe.log`, `fixture.log`, `test.log`, `run1.csv`, `endpoints.txt`, ...).

---

## 3. Tổng hợp hiện trạng: Đã làm – Đang dở – Chưa làm

### 3.1. Những gì ĐÃ thực hiện được (Có bằng chứng xác minh)
1. **Bộ Pure Unit Tests chất lượng cao (421/421 tests PASS xác minh trực tiếp):**
   - `sm-core` (317 tests): `ProductPriceUtilsTest` (43), `CategoryServiceUnitTest` (66), `InventoryServiceUnitTest` (30), `ProductServiceUnitTest` (52), `CustomerServiceUnitTest` (46), `OrderServiceUnitTest` (32), `PaymentServiceUnitTest` (39), `DataUtilsTest` (9).
   - `sm-shop` (104 tests): `ShoppingCartFacadeImplUnitTest` (15), `CustomerFacadeImplUnitTest` (25), `ProductInventoryFacadeImplUnitTest` (17), `PaymentFacadeImplUnitTest` (7), `SecurityAuthenticationUnitTest` (40).
2. **Tích hợp JaCoCo sinh báo cáo coverage tự động** khi chạy Maven `test` cho `sm-core` và `sm-shop`.
3. **Module `api-tests/` độc lập bằng RestAssured + JUnit 5:**
   - Xác thực đăng nhập (`LoginApiTest` - 4 cases), phân quyền Private API (`PrivateAccessApiTest` - 2 cases), Catalog cơ bản (`CatalogApiTest` - 2 cases), Cart (`CartApiTest` - 4 cases `AT-CRT-01..04` kèm baseline known-issue `P-08`).
   - Cơ chế tạo và dọn dẹp dữ liệu tự động LIFO (`CatalogFixture` + `CatalogFixtureTest` - 3 cases).
   - Cơ chế quét toàn bộ 309 endpoint từ Swagger (`/v2/api-docs`) kiểm tra Auth & 5xx dựa trên baseline `known-issues.csv` (`ApiFullSweepTest` - 241 tests, `ApiSweepTest` - 51 tests theo surefire report gần nhất).
4. **GitHub Actions CI Multi-tier (`ci.yml`)** gồm 3 job: `unit-tests` (Tier 1), `build` (Tier 2), `api` (Tier 3 chạy MySQL 8 service + khởi động `shopizer.jar` + chạy `api-tests`).

### 3.2. Những gì ĐANG thực hiện dở
1. **API Testing nghiệp vụ:** Mới xong Auth (`AT-AUT-01..06`), Catalog rỗng (`AT-CAT-01`, `AT-PRD-01`), và Cart (`AT-CRT-01..04`). Chưa kiểm tra nội dung Catalog có dữ liệu thực; chưa triển khai Order/Checkout (`AT-ORD-01`), Customer registration/login API, Update/Delete cart item, Payment API.
2. **Test Coverage & Quality Gate:** Có sinh báo cáo JaCoCo và tóm tắt trên GitHub Step Summary, nhưng chưa có `jacoco:check` để chặn build khi coverage dưới ngưỡng; script awk trong CI bỏ sót `OrderServiceImpl` và `ShoppingCartFacadeImpl` và luôn in cứng `✅ PASS`.
3. **Tài liệu & Ma trận truy vết (`docs/test_cases_sheet3.txt`):** Trạng thái các test case Unit (`UT-PRC-*`, `UT-CRT-*`, `UT-ORD-*`, `UT-AUT-*`) và `AT-CRT-01` vẫn ghi là `"Chưa làm"` dù code đã được viết và chạy pass.
4. **Dữ liệu kiểm thử SQL (`sql/test_data/` và `sm-core/src/test/resources/sql/test_data/`):** Đã viết bộ 3 script insert/verify/cleanup nhưng chưa được kết nối vào bất kỳ bài test hay bước CI nào, và bị nhân đôi ở 2 thư mục.

### 3.3. Những gì CHƯA thực hiện
1. **Tầng Integration Testing trong CI:** Chưa tích hợp bất kỳ bài Integration Test nào (`sm-core` JPA/Repository hay `sm-shop` `@SpringBootTest`) vào pipeline CI; chưa có bài Integration Test mới do tác giả thiết kế riêng cho chuyên đề.
2. **Tầng End-to-End (E2E) Testing:** Hoàn toàn chưa triển khai (`ET-PRD-01`, `ET-CRT-01`, `ET-ORD-01`, `ET-ADM-01`, `ET-ADM-02` đều chưa có code; chưa có Playwright/Cypress/Selenium).
3. **CD Pipeline (Continuous Deployment / Delivery):** Chưa có job deploy (build Docker image mới, push registry, hoặc deploy staging/healthcheck).
4. **Kiểm thử bổ sung:** Chưa có Performance Testing (k6/JMeter), chưa có Security Scan tự động trong CI (OWASP Dependency-Check / Trivy / SpotBugs chưa được gọi dù `spotbugs-maven-plugin` có khai báo trong `pom.xml`).

---

## 4. Đánh giá chi tiết từng tầng kiểm thử

### 4.1. Unit Testing (`HOÀN THÀNH` - cho phạm vi các module trọng tâm)
- **Trạng thái xác minh thực tế:** Chạy lệnh `.\mvnw.cmd -B test -Dtest="*UnitTest,ProductPriceUtilsTest,DataUtilsTest" -DfailIfNoTests=false` -> **421/421 PASS** (317 ở `sm-core`, 104 ở `sm-shop`), 0 Failures, 0 Errors, 0 Skipped, tổng thời gian ~2 phút 04 giây.
- **Framework:** JUnit 5 (Jupiter) + Mockito (`@ExtendWith(MockitoExtension.class)`) + AssertJ; riêng `DataUtilsTest` (test có sẵn của upstream) dùng JUnit 4 (`junit-vintage-engine`).
- **Chất lượng kiểm thử:**
  - Cô lập hoàn toàn khỏi Spring Context và Database (sử dụng `@Mock`, `@InjectMocks`, reflection field injection khi class dùng `@Inject` field).
  - Kiểm thử sâu logic nghiệp vụ thực tế: tính giá khuyến mãi/biên/làm tròn (`ProductPriceUtilsTest`), tính tổng đơn/thuế/ship/trạng thái (`OrderServiceUnitTest`), thao tác giỏ hàng (`ShoppingCartFacadeImplUnitTest`), vòng đời JWT/RBAC/mật khẩu (`SecurityAuthenticationUnitTest`), quản lý danh mục/sản phẩm/tồn kho/khách hàng/thanh toán.
  - Có kiểm tra biên, dữ liệu null/rỗng, exception (`assertThatThrownBy`), xác minh tương tác mock (`verify`, `never`, `times`).
  - Không phát hiện test `@Disabled`/`@Ignore` hay assertion giả (`assertTrue(true)`).
- **Hạn chế / Điểm cần lưu ý:**
  - `ShoppingCartFacadeImpl` mới đạt **24.3% Line Coverage** (122/503) và **19.9% Branch Coverage** (53/266).
  - `OrderServiceImpl` đạt **49.1% Line Coverage** (140/285) và **28.1% Branch Coverage** (32/114).
  - `CustomerFacadeImpl` bản chính (`sm-shop`) mới chỉ được phủ **5.1% Line Coverage** (23/448), trong khi bản `v1.CustomerFacadeImpl` đạt 97.5% (77/79).
  - Tổng độ phủ toàn module còn thấp do codebase Shopizer rất lớn: `sm-core` **11.53% lines / 12.99% branches**, `sm-shop` **4.12% lines / 3.00% branches**.

### 4.2. Integration Testing (`HOÀN THÀNH MỘT PHẦN`)
- **Hiện trạng mã nguồn:**
  - Toàn bộ 21 file test tích hợp ở `sm-core` (kế thừa `AbstractSalesManagerCoreTestCase`, chạy với H2 in-memory `jdbc:h2:mem:SALESMANAGER-TEST`) và 13 file ở `sm-shop/src/test/java/com/salesmanager/test/shop/integration/` (dùng `@SpringBootTest` + `TestRestTemplate` + H2) đều là **code có sẵn từ Shopizer upstream**, không phải do chuyên đề phát triển mới.
  - Nhiều bài test bị `@Ignore` hoặc viết dở dang: ví dụ `OrderApiIntegrationTest.java` (dòng 11–24) bị `@Ignore` và thân hàm chỉ có comment `//create order`; `ProductManagementAPIIntegrationTest.java` có 6 `@Ignore`; `InvoiceTest.java`, `ContentFolderTest.java`, `ShippingDistanceProcessorTest.java` bị `@Ignore`.
  - **Lỗi phụ thuộc thứ tự chạy:** `ShoppingCartAPIIntegrationTest.java` (dòng 35–41) dùng `@TestMethodOrder(OrderAnnotation.class)` và chia sẻ biến `private static CartTestBean data` giữa các test -> không thể chạy độc lập từng test method.
  - **Lẫn lộn JUnit 4 và JUnit 5:** `ServicesTestSupport.java` (dòng 48) dùng `@ExtendWith(SpringExtension.class)` (JUnit 5), trong khi lớp con `CustomerRegistrationIntegrationTest.java` (dòng 7, 25) lại dùng `@RunWith(SpringRunner.class)` + `org.junit.Test` (JUnit 4).
- **Xác minh thực tế:**
  - `.\mvnw.cmd -B test -pl sm-core -Dtest=CategoryTest` -> **PASS** (1/1 test, 54.9s trên H2 in-memory).
  - `.\mvnw.cmd -B test -pl sm-shop -Dtest=ActuatorTest` -> **CHƯA XÁC MINH** trong sandbox do Embedded Tomcat bị chặn mở loopback socket (`java.net.SocketException: Permission denied: connect`), đồng thời cho thấy khởi động context `sm-shop` mất ~108 giây.
- **CI/CD:** Không có bất kỳ bài Integration Test nào của `sm-core` hay `sm-shop` được chạy trong `.github/workflows/ci.yml`.

### 4.3. API Testing (`HOÀN THÀNH MỘT PHẦN`)
- **Kiến trúc:** Tách thành module Maven riêng `api-tests/` (RestAssured 5.4.0 + JUnit 5 + AssertJ).
- **Các API đã được kiểm thử nghiệp vụ:**
  - `POST /api/v1/private/login` (`LoginApiTest`: valid, sai mật khẩu, sai user, body rỗng `{}`).
  - `GET /api/v1/private/product/types` (`PrivateAccessApiTest`: không token -> 401, có token -> 200).
  - `GET /api/v1/category`, `GET /api/v1/products` (`CatalogApiTest`: chỉ kiểm tra status 200, JSON, `recordsTotal >= 0` — chưa kiểm tra dữ liệu thực).
  - `POST/DELETE /api/v1/private/category`, `POST/DELETE /api/v1/private/product` (`CatalogFixtureTest`: tạo -> verify tồn tại -> cleanup -> verify đã xóa).
  - `POST /api/v1/cart`, `GET /api/v1/cart/{code}`, `DELETE /api/v1/cart/{code}/product/{sku}` (`CartApiTest`: `AT-CRT-01` hợp lệ, `AT-CRT-02` SKU không tồn tại 400, `AT-CRT-03` SL=0 và `AT-CRT-04` SL=-1 xác nhận known-issue `P-08`).
- **Kiểm thử quét toàn diện (`ApiSweepTest` & `ApiFullSweepTest`):**
  - Đọc động 309 endpoint từ `/v2/api-docs`, kiểm tra từ chối thiếu token và phát hiện lỗi 5xx dựa trên `api-tests/src/test/resources/known-issues.csv` (50 known issues).
- **Thiếu sót nghiêm trọng về độ bao phủ nghiệp vụ:**
  - **Chưa có `AT-ORD-01`** (`POST /api/v1/cart/{code}/checkout` — luồng đặt hàng cốt lõi của e-commerce).
  - **Chưa có API test cho Customer** (đăng ký, đăng nhập customer, phân quyền customer vs admin, xem hồ sơ).
  - **Chưa có API test cập nhật số lượng giỏ hàng (`PUT /api/v1/cart/{code}`)** và xóa item riêng lẻ.
  - **Trạng thái chạy thực tế tại thời điểm audit:** `CHƯA XÁC MINH TRỰC TIẾP` (vì không có MySQL + `shopizer.jar` đang chạy ở local trong sandbox; tuy nhiên `api-tests/target/surefire-reports/` lưu bằng chứng lần chạy gần nhất: 309 tests gồm cả probe đều PASS).

### 4.4. End-to-End Testing (`CHƯA TRIỂN KHAI`)
- Không có bất kỳ thư mục, cấu hình hay mã nguồn nào cho Playwright, Cypress, Selenium hay kiểm thử giao diện Frontend (`package.json`, `playwright.config.*`, `cypress.config.*` đều không tồn tại).
- Toàn bộ 5 kịch bản E2E trong ma trận (`ET-PRD-01`, `ET-CRT-01`, `ET-ORD-01`, `ET-ADM-01`, `ET-ADM-02` tại `docs/test_cases_sheet3.txt` dòng 47–51) đều ở trạng thái **Chưa làm**.

### 4.5. Các loại kiểm thử bổ sung
| Loại kiểm thử | Trạng thái | Đánh giá mức độ phù hợp với chuyên đề |
| :--- | :--- | :--- |
| **Test Coverage (JaCoCo)** | `HOÀN THÀNH MỘT PHẦN` | **Rất phù hợp & bắt buộc.** Đã có plugin + HTML/CSV report, nhưng thiếu Quality Gate (`jacoco:check`) và thiếu gộp báo cáo. |
| **Smoke Testing** | `HOÀN THÀNH MỘT PHẦN` | **Phù hợp.** CI có bước curl `/v2/api-docs` chờ backend sống, nhưng chưa có `@Tag("smoke")` tách riêng cho kiểm thử nhanh sau deploy. |
| **Regression Testing** | `HOÀN THÀNH MỘT PHẦN` | **Phù hợp.** `ApiFullSweepTest` + `known-issues.csv` là cơ chế regression baseline rất tốt để phát hiện lỗi 5xx/Auth mới. |
| **Security Testing** | `HOÀN THÀNH MỘT PHẦN` | **Phù hợp ở mức cơ bản.** Có test JWT/RBAC (Unit) và quét no-token toàn bộ endpoint secured (API Sweep — đã phát hiện lỗ hổng `/api/v1/sec/private/groups` và `/permissions` trả 200 khi không có token!). Chưa có SAST/SCA tự động (Dependency-Check/Trivy). |
| **Performance Testing** | `CHƯA TRIỂN KHAI` | **Tùy chọn (Nice-to-have).** Có thể bổ sung 1 kịch bản k6/JMeter nhẹ cho API đọc sản phẩm/giỏ hàng nếu đủ thời gian, không bắt buộc bằng E2E & Integration. |

---

## 5. Audit CI/CD

### 5.1. Đánh giá `.github/workflows/ci.yml`
Pipeline hiện tại chạy trên `ubuntu-latest` (Java 11 Temurin), trigger khi `push` / `pull_request` vào `do-an-kiem-thu`, `main`, `master` và `workflow_dispatch`:
1. **Job `unit-tests` (Tier 1):** Chạy `./mvnw -B test -Dtest="*UnitTest,ProductPriceUtilsTest,DataUtilsTest" -DfailIfNoTests=false`, upload Surefire & JaCoCo artifacts, xuất bảng tóm tắt ra `$GITHUB_STEP_SUMMARY`.
2. **Job `build` (Tier 2):** Chạy song song với `unit-tests`, build toàn bộ repo (`./mvnw -B -DskipTests install`).
3. **Job `api` (Tier 3):** Chạy sau `[build, unit-tests]`, bật container `mysql:8`, đổi mật khẩu root theo `secrets.DB_PASSWORD`, tạo `sm-shop/src/main/resources/database.properties`, đóng gói lại `sm-shop` (`./mvnw -B -DskipTests -pl sm-shop -am package`), chạy `shopizer.jar` nền, chờ `/v2/api-docs` tối đa 5 phút, chạy `api-tests`, upload Surefire reports & `backend.log`.

### 5.2. Các lỗi và hạn chế thực tế trong CI/CD
1. **Bỏ sót tầng Integration Testing và E2E Testing:** Pipeline chỉ chạy Tier 1 (Unit) và Tier 3 (API), hoàn toàn thiếu Tier 2 (Integration Test) và Tier 4 (E2E Test).
2. **Build lặp dư thừa gây tốn thời gian CI:** Job `build` chạy `./mvnw -B -DskipTests install` nhưng không upload artifact `shopizer.jar`; sang job `api` lại phải chạy `./mvnw -B -DskipTests -pl sm-shop -am package` build lại từ đầu.
3. **Sai sót trong Step Summary của Tier 1 (`.github/workflows/ci.yml` dòng 65–81):**
   - Thiếu `OrderServiceImpl` (sm-core) và `ShoppingCartFacadeImpl`, `SecurityFacadeImpl`, `AuthenticateUserApi`, `AuthorizationUtils` (sm-shop) trong biểu thức `awk`.
   - In cứng trạng thái `| ✅ PASS |` ngay cả khi job thất bại (`if: always()`) hoặc coverage rất thấp (5%).
4. **Thiếu Upload Artifact báo cáo Sweep CSV:** `ApiFullSweepTest` tạo `api-tests/target/api-full-sweep.csv` và `ApiSweepTest` tạo `api-tests/target/api-sweep.csv`, nhưng `ci.yml` (dòng 187–193) chỉ upload `api-tests/target/surefire-reports/`.
5. **Chạy trùng lặp `ApiSweepTest` và `ApiFullSweepTest` trong CI:** `api-tests/pom.xml` chỉ loại trừ `@Tag("probe")`, nên cả 2 lớp `@Tag("sweep")` cùng chạy, gây trùng lặp kiểm tra không cần thiết và có 2 nguồn known-issues riêng biệt (hardcode trong `ApiSweepTest.java` vs CSV trong `ApiFullSweepTest.java`).
6. **Không có CD Pipeline:** Hoàn toàn chưa có bước đóng gói Docker image chuẩn (hiện `sm-shop/Dockerfile` còn copy cứng `SALESMANAGER.h2.db` và dùng image cũ `adoptopenjdk/openjdk11-openj9:alpine` đã ngừng hỗ trợ) hay triển khai tự động.
7. **Tồn tại file CI cũ gây nhiễu:** `.circleci/config.yml` là file của Shopizer upstream (gọi `/home/shopizer/tools/shopizer.sh tests` và push lên `shopizerecomm/shopizer:3.2.7`), không thuộc dự án chuyên đề.
8. **Không nhất quán môi trường Local vs CI:** Local `sm-shop/src/main/resources/database.properties` trỏ cổng MySQL `3307` (`password`), trong khi CI dùng cổng `3306` và `secrets.DB_PASSWORD`. Chưa có `docker-compose.yml` chuẩn hóa để chạy giống hệt nhau giữa local và CI.

---

## 6. Bảng tổng hợp mức độ hoàn thành

| Hạng mục | Trạng thái | Bằng chứng | Vấn đề | Mức độ ưu tiên |
| :--- | :--- | :--- | :--- | :---: |
| **Unit Testing** | `HOÀN THÀNH` | 421/421 pure unit tests PASS (`sm-core`: 317, `sm-shop`: 104) xác minh qua Maven; Mockito + JUnit 5 + AssertJ. | Độ phủ nhánh của `OrderServiceImpl` (28.1%), `ShoppingCartFacadeImpl` (19.9%), `CustomerFacadeImpl` chính (5.1%) còn thấp. | Medium |
| **Integration Testing** | `HOÀN THÀNH MỘT PHẦN` | `sm-core` (`CategoryTest` PASS trên H2) & `sm-shop/integration` có sẵn từ upstream. | Không chạy trong CI; nhiều test bị `@Ignore` (`OrderApiIntegrationTest` rỗng); lẫn JUnit 4/5; phụ thuộc thứ tự chạy (`ShoppingCartAPIIntegrationTest`). | High |
| **API Testing** | `HOÀN THÀNH MỘT PHẦN` | `api-tests/` có 11 file test (Auth, Private, Catalog, Cart `AT-CRT-01..04`, Fixture, Sweep 309 endpoints); lịch sử surefire 309 PASS. | Thiếu `AT-ORD-01` (Checkout/Order), Customer API, Update Cart; `CatalogApiTest` chưa test với dữ liệu thật; trùng lặp `ApiSweepTest` & `ApiFullSweepTest`; chưa xác minh live do không có server chạy nền. | Critical |
| **E2E Testing** | `CHƯA TRIỂN KHAI` | Không có Playwright/Cypress/Selenium; 5/5 case `ET-*` trong `docs/test_cases_sheet3.txt` đều "Chưa làm". | Thiếu hoàn toàn 1 tầng quan trọng trong chuyên đề "Kiểm thử đa tầng". | Critical |
| **Test Coverage** | `HOÀN THÀNH MỘT PHẦN` | JaCoCo 0.8.8 chạy và xuất `jacoco.csv`/HTML (`sm-core`: 11.53% lines, `sm-shop`: 4.12% lines). | Không có `jacoco:check` quality gate; property `<coverage.lines>` trong `pom.xml` không có tác dụng; CI summary bỏ sót class và hardcode `✅ PASS`. | High |
| **CI Pipeline** | `HOÀN THÀNH MỘT PHẦN` | `.github/workflows/ci.yml` chạy tự động 3 tier (Unit, Build, API + MySQL 8). | Thiếu Integration & E2E job; build thừa 2 lần; không upload CSV sweep; còn sót `.circleci/config.yml` cũ. | High |
| **CD Pipeline** | `CHƯA TRIỂN KHAI` | Không có workflow CD; `sm-shop/Dockerfile` là bản cũ của upstream dùng `adoptopenjdk` & `SALESMANAGER.h2.db`. | Chưa khép kín chữ "CD" trong chuyên đề "CI/CD". | High |
| **Test Report** | `HOÀN THÀNH MỘT PHẦN` | CI upload Surefire XML/TXT, JaCoCo HTML và xuất Markdown Step Summary. | Chưa có báo cáo tổng hợp trực quan (Allure / Test Summary Reporter cho tất cả tầng); chưa upload `api-full-sweep.csv`; tài liệu Excel/txt chưa đồng bộ kết quả thực tế. | Medium |
| **Environment** | `HOÀN THÀNH MỘT PHẦN` | `sm-shop/src/main/resources/database.properties` đã có trong `.gitignore`; CI dùng GitHub Secrets. | Lệch cổng MySQL local (3307) vs CI (3306); thiếu `docker-compose.yml` chuẩn hóa môi trường local; 12+ file `.log`/`.csv` tạm bị commit vào root repo. | Medium |

---

## 7. Danh sách vấn đề cần khắc phục chi tiết

### Vấn đề 1: Chưa triển khai tầng E2E Testing (Thiếu tầng cao nhất của Test Pyramid)
- **File / Thành phần liên quan:** Toàn dự án, `docs/test_cases_sheet3.txt` (dòng 47–51: `ET-PRD-01`, `ET-CRT-01`, `ET-ORD-01`, `ET-ADM-01`, `ET-ADM-02`).
- **Nguyên nhân:** Shopizer là headless backend; chưa dựng frontend container (`shopizer-shop-reactjs` / `shopizer-admin`) hoặc bộ test Playwright/Cypress.
- **Ảnh hưởng:** Chuyên đề "Kiểm thử đa tầng kết hợp CI/CD" mất hẳn tầng E2E — dễ bị hội đồng đánh giá thiếu toàn diện.
- **Cách khắc phục cụ thể:**
  - Tạo thư mục `e2e-tests/` dùng **Playwright** (TypeScript hoặc Java).
  - Tạo `docker-compose.e2e.yml` khởi chạy `mysql:8` + `shopizer` backend + `shopizer-shop-reactjs` (hoặc `shopizer-admin`) để chạy được cả local và CI.
  - Triển khai tối thiểu 3–5 luồng E2E cốt lõi (`ET-PRD-01`, `ET-CRT-01`, `ET-ORD-01`, `ET-ADM-01`) có cơ chế chờ thông minh (auto-waiting), retry=1 trên CI và lưu screenshot/trace khi fail.
- **Mức độ ưu tiên:** **Critical**
- **Điều kiện xác nhận:** Playwright chạy tự động thành công trên local và trong job `e2e-tests` của GitHub Actions, có artifact report/trace.

### Vấn đề 2: Thiếu API Test cho luồng Order/Checkout (`AT-ORD-01`) và Customer
- **File / Thành phần liên quan:** `api-tests/src/test/java/vn/doan/shopizer/api/`, `docs/FACTS.md` (dòng 14–15), `docs/test_cases_sheet3.txt` (dòng 45–46).
- **Nguyên nhân:** Mới dừng ở bước khảo sát `checkout-schema.txt`, chưa viết test thực thi đặt hàng (`POST /api/v1/cart/{code}/checkout`) và kiểm chứng xem `P-08` (giỏ SL <= 0) có bị chặn ở bước checkout hay không.
- **Ảnh hưởng:** Chưa kiểm thử được luồng nghiệp vụ quan trọng nhất của sàn thương mại điện tử ở tầng API.
- **Cách khắc phục cụ thể:**
  - Viết `OrderCheckoutApiTest.java` (`AT-ORD-01` hợp lệ + negative case checkout giỏ rỗng / giỏ SL âm P-08 + cleanup).
  - Viết `CustomerApiTest.java` (đăng ký customer -> đăng nhập lấy customer token -> truy cập `/api/v1/auth/customer/profile` -> verify admin token bị từ chối 401).
  - Bổ sung dùng `CatalogFixture` trong `CatalogApiTest.java` để xác minh dữ liệu trả về thực sự có `code`, `sku`, `price` thay vì chỉ check `>= 0`.
- **Mức độ ưu tiên:** **Critical**
- **Điều kiện xác nhận:** Toàn bộ `OrderCheckoutApiTest`, `CustomerApiTest`, `CatalogApiTest` chạy PASS trong CI Tier 3.

### Vấn đề 3: Tầng Integration Testing bị bỏ quên khỏi CI và có lỗi cấu trúc từ upstream
- **File / Thành phần liên quan:** `.github/workflows/ci.yml`, `sm-core/src/test/java/com/salesmanager/test/**`, `sm-shop/src/test/java/com/salesmanager/test/shop/integration/**`.
- **Nguyên nhân:** CI chỉ lọc `-Dtest="*UnitTest,..."` ở Tier 1 và nhảy thẳng sang `api-tests` ở Tier 3; các test tích hợp có sẵn bị `@Ignore` nhiều và lẫn JUnit 4/5.
- **Ảnh hưởng:** Thiếu mắt xích giữa Unit Test (mock) và API Black-box Test (đặc biệt là kiểm thử JPA Repository, Transaction, Query thực sự với DB).
- **Cách khắc phục cụ thể:**
  - Thiết kế 2–3 bài **Integration Test mới** gắn `@Tag("integration")` ở `sm-core` (kiểm thử Repository + Service + Transaction thật với H2/Testcontainers cho Category, Product, Order) có dọn dẹp (`@Transactional` rollback hoặc cleanup rõ ràng).
  - Thêm job `integration-tests` vào `.github/workflows/ci.yml` chạy riêng `@Tag("integration")`.
- **Mức độ ưu tiên:** **High**
- **Điều kiện xác nhận:** Job `integration-tests` chạy độc lập và PASS trên GitHub Actions, xác minh tương tác Service–Repository–Database.

### Vấn đề 4: Thiếu CD Pipeline và Dockerfile đã lỗi thời
- **File / Thành phần liên quan:** `.github/workflows/ci.yml`, `sm-shop/Dockerfile` (dòng 1–7), `.circleci/config.yml`.
- **Nguyên nhân:** Chưa xây dựng giai đoạn Continuous Delivery/Deployment; `sm-shop/Dockerfile` vẫn là bản cũ của upstream (`adoptopenjdk/openjdk11-openj9:alpine` + copy `SALESMANAGER.h2.db`).
- **Ảnh hưởng:** Chưa đáp ứng vế **CD** của chuyên đề "Kiểm thử đa tầng kết hợp CI/CD".
- **Cách khắc phục cụ thể:**
  - Cập nhật `sm-shop/Dockerfile` dùng base image `eclipse-temurin:11-jre-alpine`, nhận cấu hình DB qua biến môi trường.
  - Thêm job `cd-package` (hoặc workflow `cd.yml`) chạy khi tất cả tầng test PASS trên nhánh chính: build & push Docker image lên GitHub Container Registry (`ghcr.io`), hoặc deploy staging + chạy Smoke Test kiểm tra `/actuator/health`.
  - Xóa hoặc vô hiệu hóa `.circleci/config.yml` để tránh nhầm lẫn.
- **Mức độ ưu tiên:** **High**
- **Điều kiện xác nhận:** Sau khi mọi tầng test PASS, pipeline tự động build và publish Docker image (hoặc release artifact) thành công.

### Vấn đề 5: Sai sót trong báo cáo JaCoCo Step Summary và thiếu Quality Gate
- **File / Thành phần liên quan:** `.github/workflows/ci.yml` (dòng 64–82), `pom.xml` (dòng 78–80, 486–505).
- **Nguyên nhân:** Biểu thức `awk` trong `ci.yml` không được cập nhật khi thêm `OrderServiceUnitTest` và `ShoppingCartFacadeImplUnitTest`; hardcode `✅ PASS`; `pom.xml` không cấu hình goal `jacoco:check`.
- **Ảnh hưởng:** Báo cáo CI thiếu trung thực (bỏ sót class đã test, luôn hiện xanh `✅ PASS` dù có thể fail), không có cơ chế tự động chặn PR khi coverage giảm.
- **Cách khắc phục cụ thể:**
  - Cập nhật regex `awk` trong `ci.yml` bổ sung `OrderServiceImpl`, `ShoppingCartFacadeImpl`, `SecurityFacadeImpl`, `AuthenticateUserApi`, `AuthorizationUtils` và đánh giá trạng thái theo ngưỡng thực tế (ví dụ `>= 70%` là ✅, dưới ngưỡng là ⚠️).
  - Bổ sung `<execution><id>check</id><goals><goal>check</goal></goals>...</execution>` hoặc script kiểm tra ngưỡng coverage cho các target class trọng tâm.
- **Mức độ ưu tiên:** **High**
- **Điều kiện xác nhận:** GitHub Step Summary hiển thị đủ mọi class đã viết Unit Test với trạng thái phản ánh đúng ngưỡng coverage.

### Vấn đề 6: Trùng lặp giữa `ApiSweepTest` và `ApiFullSweepTest` & thiếu upload CSV artifact
- **File / Thành phần liên quan:** `api-tests/src/test/java/vn/doan/shopizer/api/ApiSweepTest.java`, `ApiFullSweepTest.java`, `.github/workflows/ci.yml` (dòng 187–193), `LoginApiTest.java`.
- **Nguyên nhân:** `ApiSweepTest` là phiên bản đầu (hardcode known issues), sau đó viết `ApiFullSweepTest` đọc từ `known-issues.csv`, nhưng vẫn giữ cả hai chạy cùng lúc trong CI. `LoginApiTest` không kế thừa `ApiBase`.
- **Ảnh hưởng:** Tốn thêm ~12s chạy trùng lặp mỗi lần CI, dễ lệch danh sách known-issues giữa 2 file, mất báo cáo `api-full-sweep.csv` trên CI.
- **Cách khắc phục cụ thể:**
  - Hợp nhất hoặc gắn `@Tag("legacy-sweep")` / bỏ `ApiSweepTest` vì `ApiFullSweepTest` đã bao trùm toàn bộ.
  - Cho `LoginApiTest` kế thừa `ApiBase`.
  - Bổ sung `api-tests/target/api-full-sweep.csv` vào step `Upload Surefire Reports` trong `ci.yml`.
- **Mức độ ưu tiên:** **Medium**
- **Điều kiện xác nhận:** Chỉ chạy 1 nguồn sweep duy nhất dựa trên `known-issues.csv` và file CSV xuất hiện trong GitHub Actions Artifacts.

### Vấn đề 7: Build lặp lại 2 lần trong CI Pipeline
- **File / Thành phần liên quan:** `.github/workflows/ci.yml` (job `build` dòng 84–103 và job `api` dòng 155–156).
- **Nguyên nhân:** Job `build` chạy `./mvnw -B -DskipTests install` nhưng không truyền artifact sang job `api`; job `api` lại compile & package lại từ đầu.
- **Ảnh hưởng:** Tăng thời gian chạy CI và lãng phí tài nguyên runner.
- **Cách khắc phục cụ thể:** Truyền `sm-shop/target/shopizer.jar` từ job `build` sang `api` (dùng `actions/upload-artifact` / `download-artifact`), truyền cấu hình DB lúc runtime qua spring properties (`--spring.datasource...` hoặc `SPRING_CONFIG_ADDITIONAL_LOCATION` / `database.properties` ngoài jar) thay vì đóng gói lại jar.
- **Mức độ ưu tiên:** **Medium**
- **Điều kiện xác nhận:** Toàn bộ pipeline chỉ build/package `shopizer.jar` đúng 1 lần.

### Vấn đề 8: Rác log/file tạm trong Git và tài liệu truy vết chưa đồng bộ
- **File / Thành phần liên quan:** Root repo (`cart.log`, `fixture.log`, `fullsweep.log`, `probe.log`, `run1.log`, `run2.log`, `sweep.log`, `test.log`, `unit.log`, `run1.csv`, `endpoints.txt`), `docs/FACTS.md.txt` (trùng `docs/FACTS.md`), `docs/test_cases_sheet3.txt`, `.gitignore`.
- **Nguyên nhân:** Các file log sinh ra khi debug local bị `git add` và commit; `.gitignore` chưa chặn `*.log`.
- **Ảnh hưởng:** Giảm tính chuyên nghiệp của repository khi trình bày/chấm điểm đồ án; tài liệu ma trận kiểm thử bị sai lệch trạng thái so với code thực tế.
- **Cách khắc phục cụ thể:**
  - Thêm `*.log`, `run*.csv` vào `.gitignore` và gỡ các file log tạm khỏi git index (`git rm --cached ...`).
  - Xóa file trùng `docs/FACTS.md.txt`.
  - Cập nhật lại `docs/Ma_tran_truy_vet_va_test_case.xlsx` và `docs/test_cases_sheet3.txt` khớp 100% với số lượng test case thực tế.
- **Mức độ ưu tiên:** **Medium**
- **Điều kiện xác nhận:** `git status` sạch, không còn file log tạm trong repo, ma trận truy vết khớp với kết quả chạy thực tế.

---

## 8. Roadmap hoàn thiện Project (Theo thứ tự ưu tiên)

### Giai đoạn 1: Sửa lỗi hiện tại & Dọn dẹp nền tảng (1–2 ngày)
1. Dọn dẹp 12+ file log/tạm khỏi git, cập nhật `.gitignore`, xóa `docs/FACTS.md.txt` và `.circleci/config.yml`.
2. Sửa `awk` và trạng thái trong `.github/workflows/ci.yml` để hiển thị đủ `OrderServiceImpl`, `ShoppingCartFacadeImpl` và đánh giá ngưỡng đúng thực tế.
3. Gộp/loại bỏ trùng lặp giữa `ApiSweepTest` và `ApiFullSweepTest`; cho `LoginApiTest` kế thừa `ApiBase`.
4. Tạo `docker-compose.yml` chuẩn hóa MySQL 8 cho môi trường local (khớp cấu hình với CI).

### Giai đoạn 2: Hoàn thiện các tầng kiểm thử (4–6 ngày)
1. **API Testing:** Triển khai `OrderCheckoutApiTest` (`AT-ORD-01` + kiểm chứng `P-08` khi checkout), `CustomerApiTest`, cập nhật `CatalogApiTest` dùng `CatalogFixture`.
2. **Integration Testing:** Viết 2–3 bài Integration Test chuẩn (`@Tag("integration")`) kiểm thử luồng Service -> JPA Repository -> DB (H2/MySQL) có cleanup sạch sẽ.
3. **E2E Testing:** Dựng `e2e-tests/` bằng Playwright chạy với `docker-compose.e2e.yml` (Backend + Storefront/Admin) cho 3–5 kịch bản `ET-PRD-01`, `ET-CRT-01`, `ET-ORD-01`, `ET-ADM-01`.
4. **Unit Testing (tùy chọn nâng cao):** Bổ sung test case để đẩy branch coverage của `OrderServiceImpl` và `ShoppingCartFacadeImpl` lên trên 60%.

### Giai đoạn 3: Hoàn thiện CI/CD (2–3 ngày)
1. Bổ sung job `integration-tests` (Tier 2) và `e2e-tests` (Tier 4) vào `.github/workflows/ci.yml`.
2. Tối ưu bỏ bước build lặp lại giữa job `build` và job `api`.
3. Cập nhật `sm-shop/Dockerfile` hiện đại (Temurin 11) và thêm job **CD** (build + push image lên `ghcr.io` hoặc deploy staging + chạy Smoke Test).
4. Thêm Quality Gate cho JaCoCo và (tùy chọn) chạy `spotbugs` / `Trivy` quét bảo mật cơ bản.

### Giai đoạn 4: Bổ sung báo cáo, Coverage và Bằng chứng (1–2 ngày)
1. Upload đầy đủ artifact của mọi tầng: Surefire Unit, Surefire Integration, Surefire API + `api-full-sweep.csv`, Playwright HTML Report/Traces, JaCoCo HTML.
2. Tích hợp báo cáo tổng hợp trên GitHub Actions Summary (hoặc Allure Report / `dorny/test-reporter`) để nhìn rõ PASS/FAIL của cả 4 tầng trên 1 màn hình.
3. Đồng bộ lại `docs/Ma_tran_truy_vet_va_test_case.xlsx`, `docs/FACTS.md` và cập nhật `README.md` mô tả kiến trúc kiểm thử đa tầng & hướng dẫn chạy.

### Giai đoạn 5: Kiểm thử tổng thể và Nghiệm thu (1–2 ngày)
1. Chạy thử luồng PR thực tế: cố tình tạo 1 lỗi (fail unit/API/E2E) để chụp bằng chứng CI **chặn merge** thành công.
2. Sửa lỗi, chạy full pipeline xanh toàn bộ 4 tầng + CD thành công.
3. Xuất toàn bộ bằng chứng (screenshot CI pipeline, JaCoCo report, Playwright report, `known-issues.csv` phát hiện bug thật của Shopizer như lỗ hổng `/sec/private/groups` và `P-08`) để đưa vào báo cáo chuyên đề.

---

## 9. Kết luận về mức độ sẵn sàng

- **Mức độ hoàn thành tổng thể hiện tại:** **~55% – 60%** so với mục tiêu của chuyên đề *"Kiểm thử đa tầng kết hợp CI/CD"*.
- **Đánh giá thẳng thắn:**
  - Tầng **Unit Testing** và **API Sweep / Fixture** được làm rất nghiêm túc, có tư duy kỹ thuật QA thực tế (không làm cho có, biết phát hiện và ghi nhận lỗi thật của Shopizer như `P-08` và lỗ hổng thiếu auth ở `/api/v1/sec/private/groups`).
  - Tuy nhiên, nếu dừng ở trạng thái hiện tại để bảo vệ chuyên đề thì **chưa đạt yêu cầu**, vì thiếu 2 mảng cốt lõi là **E2E Testing** và **CD Pipeline**, đồng thời **Integration Testing** chưa được đưa vào CI và luồng API **Order/Checkout** còn bỏ trống.
  - Chỉ cần hoàn thành đúng theo Roadmap 5 giai đoạn ở trên (ước tính ~10–14 ngày công), dự án sẽ đạt chất lượng rất cao và hoàn toàn thuyết phục cả về mặt kỹ thuật QA lẫn DevOps.
