# BÁO CÁO RÀ SOÁT PHẢN BIỆN TOÀN DIỆN & BỘ CÂU HỎI HỘI ĐỒNG (SHOPIZER)

- **Đối tượng rà soát:** Repository `shopizer` — nhánh `do-an-kiem-thu` (HEAD: `8acaebac7`), đối chiếu với nhánh gốc `3.2.7` / commit nền `6a4a0a65a` (version khai báo trong `pom.xml`: `3.2.5`).
- **Vai trò đánh giá:** Giảng viên phản biện khó tính & Kiến trúc sư QA/DevOps cấp cao.
- **Nguyên tắc:** Kiểm tra trực tiếp mã nguồn, file cấu hình, kết quả CI thực tế trên GitHub Actions (`Run #10` & `Run #11`), không phỏng đoán, chỉ rõ mọi điểm yếu/lệch số liệu kèm đường dẫn file và số dòng cụ thể.

---

## PHẦN 1: KIỂM TRA ĐỘ SẠCH CỦA REPO & MÃ NGUỒN PRODUCTION

### 1.1. Các file Production (`src/main` và `pom.xml`) đã bị chạm so với nhánh gốc
Kết quả đối chiếu `git diff --name-status 6a4a0a65a..HEAD -- sm-core/src/main sm-shop/src/main sm-core-model/src/main sm-core-modules/src/main sm-shop-model/src/main`:

| Trạng thái | Đường dẫn file | Đánh giá chi tiết |
| :--- | :--- | :--- |
| **M (Modified)** | `sm-core/src/main/java/com/salesmanager/core/business/services/search/SearchServiceImpl.java` | Sửa `loadClassPathResource()` (dòng 513–518) từ `res.getFile()` sang `res.getInputStream()` + `StandardCharsets.UTF_8` để fat JAR (`shopizer.jar`) đọc được `search/MAPPINGS.json`. **Lỗi nhỏ cần biết:** dòng 3 và dòng 5 bị **trùng lặp import** `import java.nio.charset.StandardCharsets;` và còn thừa 2 unused imports (`java.io.File`, `java.nio.file.Files`). |
| **A (Added — LỖI NHẦM!)** | `sm-core/src/main/java/com/salesmanager/core/business/utils/com/salesmanager/core/business/utils/Productpriceutilstest.java` | **FILE RÁC RỖNG (0 bytes) BỊ COMMIT NHẦM VÀO `src/main/java`!** Đường dẫn package bị lặp 2 lần (`utils/com/salesmanager/core/business/utils/`) và tên file viết sai chữ hoa (`Productpriceutilstest.java`). Đây là sơ suất trong quá trình tạo file test lúc đầu — **cần `git rm` xóa ngay trước khi nộp/bảo vệ**. |
| **M (Modified)** | `pom.xml` | Xóa repository `spring-releases` đã ngừng hoạt động để Maven build được trên CI, cấu hình JaCoCo plugin. Không thay đổi logic nghiệp vụ ứng dụng. |

> **Kết luận Production Code:** Ngoài 1 bản vá hạ tầng bắt buộc tại `SearchServiceImpl.java` để chạy fat JAR, **không có bất kỳ dòng logic nghiệp vụ nào** của Shopizer bị sửa để "làm xanh test". Tuy nhiên, file rỗng `Productpriceutilstest.java` trong `sm-core/src/main/java/...` là điểm trừ độ sạch repo cần xử lý ngay.

### 1.2. File rác / file tạm / trạng thái Git
- **`git status --short` hiện tại:** chỉ còn 1 thư mục untracked là `?? reports/evidence/` (gói bằng chứng xuất ra để làm báo cáo Word — chưa commit và chưa ignore).
- **12 file log/dump cục bộ** (`cart.log`, `checkout-schema.txt`, `endpoints.txt`, `fixture.log`, `fullsweep.log`, `probe.log`, `product-schemas.txt`, `run1.log`, `run2.log`, `sweep.log`, `test.log`, `unit.log`): đã được bỏ theo dõi (`git rm --cached`) và chặn trong `.gitignore`. Chúng **không tồn tại trên GitHub**, chỉ còn nằm trên ổ đĩa máy cá nhân.
- **File database H2 trong repo gốc:** `sm-shop/SALESMANAGER.h2.db` và `sm-shop/SALESMANAGER.trace.db` vẫn đang được Git track — tuy nhiên đây là file có sẵn từ mã nguồn gốc của Shopizer 3.2.5/3.2.7, không phải do đồ án sinh ra.
- **`sm-shop/src/main/resources/database.properties` và `.env`:** đã được `.gitignore` chặn đúng chuẩn, không bị đẩy lên GitHub.

### 1.3. Quét lộ mật khẩu, token, đường dẫn cứng và cấu hình phụ thuộc máy cá nhân
Đã chạy `git grep` trên toàn bộ file tracked của dự án:
- **Đường dẫn cứng (`C:\Users\...`, `C:/Users/...`) và Secret Tokens (`ghp_`, `github_pat_`, `sk-`, `PRIVATE KEY`):** **0 phát hiện** trong mã nguồn, cấu hình và tài liệu (chỉ có 2 false-positive trong file nhị phân gốc `GeoLite2-City.mmdb` và `SALESMANAGER.h2.db`).
- **Quản lý mật khẩu trên CI (`.github/workflows/ci.yml`):**
  - Mật khẩu DB thật và mật khẩu Admin đều lấy từ **GitHub Secrets** (`${{ secrets.DB_PASSWORD }}`, `${{ secrets.ADMIN_PASSWORD }}`), token đẩy Docker Image dùng `${{ secrets.GITHUB_TOKEN }}` tự động cấp theo phiên.
  - **Điểm cần giải thích khéo khi bị hỏi:** Trong `ci.yml` (dòng 204, 311, 448) có chuỗi `MYSQL_ROOT_PASSWORD: ci_temp_password`. Lý do: GitHub Actions không cho truyền `secrets` vào healthcheck của `services` một cách an toàn trên mọi runner cũ, nên ở job `api` (dòng 237) và `e2e-tests` (dòng 344) pipeline chạy `ALTER USER` để đổi ngay sang `${{ secrets.DB_PASSWORD }}`. Riêng ở job `cd` Staging Smoke Test (dòng 501), container smoke test nối trực tiếp vào MySQL tạm bằng `ci_temp_password` vì cả container lẫn DB chỉ sống ~2 phút trên runner cô lập rồi bị hủy (`docker rm -f`).
- **Cấu hình chạy độc lập (Local vs CI):**
  - `ApiBase.java:11-16` và `BaseE2ETest.java:32-37` đều đọc cấu hình qua `System.getProperty(...)` với giá trị mặc định cho môi trường local (`http://localhost:8080`, `:3000`, `:82`, `admin@shopizer.com` / `password` — tài khoản mặc định công khai trong tài liệu gốc Shopizer). Không có cổng cứng cục bộ như `3307` trong mã nguồn test; `docker-compose.yml` dùng biến môi trường `${MYSQL_PORT:-3306}` từ `.env`.

---

## PHẦN 2: BÓC TÁCH TỪNG TẦNG KIỂM THỬ (TÌM LỖI & ĐIỂM YẾU)

### 2.1. Tier 1 — Unit Tests + JaCoCo + SpotBugs

#### A. Đánh giá chất lượng 421 Unit Tests (13 class: `sm-core` 317, `sm-shop` 104)
- **Điểm mạnh:** Phân tách tốt khỏi Spring Context và DB; trung bình ~2.0 câu lệnh `assert*`/`verify*` trên mỗi test method; kiểm thử đầy đủ nhánh rẽ, dữ liệu null/biên và ngoại lệ (`assertThatThrownBy`).
- **Điểm yếu bị soi trực tiếp trong code (7 hàm thiếu câu lệnh `assert` tường minh):**
  1. **5 hàm kiểm thử phương thức `void` happy-path** chỉ gọi hàm mà không bọc `assertThatCode(...).doesNotThrowAnyException()`:
     - `PaymentServiceUnitTest.java`: dòng 702 (`testValidateCreditCard_Visa_Valid_Success`), dòng 710 (`testValidateCreditCard_Mastercard_Valid_Success`), dòng 718 (`testValidateCreditCard_Amex_Valid_Success`).
     - `CustomerFacadeImplUnitTest.java`: dòng 159 (`testAuthorize_Success_WhenPrincipalMatchesNick`), dòng 233 (`testVerifyPasswordRequestToken_Success_ValidTokenAndNotExpired`).
     - *Nhận xét:* Các test này vẫn có giá trị (nếu logic sai sẽ ném `ServiceException` / `UnauthorizedException` làm fail test), nhưng về chuẩn Clean Test nên dùng `assertThatCode(...).doesNotThrowAnyException()` để rõ ý đồ.
  2. **2 hàm test thực sự yếu / mang tính hình thức:**
     - `PaymentFacadeImplUnitTest.java`: dòng 167 (`testSaveConfiguration_DoesNotThrow`) và dòng 173 (`testDeleteConfiguration_DoesNotThrow`).
     - *Nguyên nhân:* Trong Shopizer 3.2.5, hai method `saveConfiguration` và `deleteConfiguration` của `PaymentConfigurationFacadeImpl` vốn là **stub rỗng chưa cài đặt**, nên test chỉ gọi cho không ném lỗi mà không có `assert` hay `verify` nào. Đây là điểm yếu thật cần thừa nhận thẳng nếu hội đồng hỏi.

#### B. Giải thích độ phủ JaCoCo thấp ở mức toàn module và 2 lớp dưới 30%
- **Tại sao tổng coverage toàn module thấp (`sm-core` ~11.47%–11.53% và `sm-shop` 4.12% trên CI Pure Unit)?**
  - Shopizer 3.2.5 là một mã nguồn e-commerce đồ sộ gồm **9,907 dòng code thực thi ở `sm-core`** và **13,836 dòng ở `sm-shop`** (tổng gần 24,000 dòng), bao gồm hàng trăm lớp phụ trợ ngoài phạm vi chuyên đề: CMS/Content, Elasticsearch, Email/Freemarker, các module shipping/tax/payment bên thứ ba, hàng trăm Populator và REST Controller mỏng.
  - Đồ án tập trung kiểm thử sâu vào **nhóm lớp nghiệp vụ cốt lõi (Core Business Logic & Security)** nên các lớp trọng tâm đạt độ phủ rất cao: `JWTTokenUtil` (**100%**), `CustomerServiceImpl` (**100%**), `PaymentConfigurationFacadeImpl` (**100%**), `CategoryServiceImpl` (**99.3%**), `ProductServiceImpl` (**97.8%**), `DataUtils` (**96.8%**), `PaymentServiceImpl` (**81.9%**), `ProductInventoryFacadeImpl` (**82.9%**), `ProductPriceUtils` (**74.2%**), `OrderServiceImpl` (**49.1%**).
- **Tại sao `ShoppingCartFacadeImpl` (24.3%) và `CustomerFacadeImpl (facade)` (5.1%) chưa đạt 30%?**
  1. `com.salesmanager.shop.store.controller.shoppingCart.facade.ShoppingCartFacadeImpl` (**122/503 dòng = 24.3%**): là một **God Class 503 dòng** có độ kết dính cao, gọi nhiều Populator và phụ thuộc sâu vào cấu trúc entity lồng nhau của Shopizer nên rất khó cô lập toàn bộ nhánh bằng pure unit test (cần kết hợp Tier 2/Tier 3).
  2. `sm-shop` tồn tại **2 lớp trùng tên `CustomerFacadeImpl` ở 2 package khác nhau**:
     - `com.salesmanager.shop.store.facade.customer.CustomerFacadeImpl` (lớp mới): đạt **97.5%** (77/79 dòng).
     - `com.salesmanager.shop.store.controller.customer.facade.CustomerFacadeImpl` (lớp legacy 448 dòng): chỉ đạt **5.1%** (23/448 dòng) vì phần lớn là code thừa kế cho giao diện JSP/Session cũ không còn dùng trong kiến trúc Headless REST API.

#### C. Sự thật về SpotBugs trên CI (PHÁT HIỆN QUAN TRỌNG!)
- Trong `.github/workflows/ci.yml:50-53`, bước `Run SpotBugs Static Security & Bug Analysis (Report Only)` chạy `./mvnw -B spotbugs:spotbugs -pl sm-core,sm-shop` với `continue-on-error: true`.
- **Thực tế kiểm tra artifact của cả Run `#10` (`50452717227`) và Run `#11` (`50455514968`):** Trong danh sách 10 artifacts được upload, **KHÔNG TỒN TẠI `tier1-spotbugs-reports`**!
- **Nguyên nhân:** `pom.xml` chưa khai báo phiên bản `spotbugs-maven-plugin` `4.x` tương thích Java 11, khiến Maven tự resolve bản cũ (`3.1.8`) và thất bại ở bước tải/phân tích; do `continue-on-error: true` và `if-no-files-found: ignore`, lỗi bị bỏ qua âm thầm và **không có file `spotbugsXml.xml`** nào được tạo ra.
- **Kết luận trung thực:** Hiện tại **chưa xác minh được số lượng cảnh báo High/Medium/Low của SpotBugs** do thiếu khai báo version plugin `4.8.x` trong `pom.xml`. Tuyệt đối không được bịa số liệu SpotBugs trong báo cáo hay khi trả lời hội đồng!

---

### 2.2. Tier 2 — Integration Tests (`sm-core`, Spring Boot Test + JPA + H2)
Kiểm tra trực tiếp 3 file trong `sm-core/src/test/java/com/salesmanager/test/integration/`:
- `CategoryIntegrationTest.java` (1 test method, **14 assertions, 0 mocks**)
- `ProductIntegrationTest.java` (1 test method, **12 assertions, 0 mocks**)
- `OrderIntegrationTest.java` (2 test methods, **17 assertions, 0 mocks**)

**Đánh giá:**
- **100% kiểm thử thật với H2 In-Memory Database**, hoàn toàn **không sử dụng `@Mock` hay `@MockBean`**.
- Cả 3 class dùng `@SpringBootTest(classes = ConfigurationTest.class)` + `@Tag("integration")`, chạy xuyên suốt luồng thật `Service → Repository (Spring Data JPA) → Hibernate ORM → H2 DB`, kiểm chứng CRUD đầy đủ, quan hệ thực thể (`Product–Category`, `Order–Customer–OrderProduct`) và cơ chế **Transaction Rollback thật** bằng `TransactionTemplate` (xác nhận dữ liệu không bị lưu khi có ngoại lệ).
- **Điểm yếu cần thừa nhận:** Số lượng còn khiêm tốn (**4 test methods**), mới tập trung ở `sm-core` (chưa có Integration Test cho tầng Controller/WebMvc của `sm-shop`), và chạy trên H2 In-Memory thay vì MySQL 8 thật (Testcontainers).

---

### 2.3. Tier 3 — API Tests (`api-tests/`, RestAssured 5.4.0 + MySQL 8)

#### A. Bóc tách 267 tests (266 PASS, 1 SKIPPED)
- **Functional API Tests (26 tests = 25 PASS + 1 SKIPPED):**
  - `LoginApiTest` (4), `PrivateAccessApiTest` (2), `CatalogApiTest` (2), `CatalogFixtureTest` (3), `CartApiTest` (4), `CustomerApiTest` (7), `OrderCheckoutApiTest` (3 PASS + **1 SKIPPED là `AT-ORD-01`**).
- **Automated Security & Stability Sweep (241 tests PASS):**
  - `ApiFullSweepTest` đọc động toàn bộ **309 endpoints** từ `/v2/api-docs`, sinh 240 dynamic test kiểm tra truy cập không token trên các endpoint `/private/` và `/auth/` + 1 full sweep kiểm tra 5xx, đối chiếu với `api-tests/src/test/resources/known-issues.csv` (**52 dòng baseline**).
- **3 file Probe (`CartFlowProbeTest`, `CatalogCartProbeTest`, `ProductProbeTest`):** Đều đã gắn `@Tag("probe")` và bị `api-tests/pom.xml:15,52` (`<excludedGroups>probe</excludedGroups>`) loại trừ khỏi Surefire nên **không tạo pass giả** trên CI.

#### B. Lý do dùng `@Disabled` + `@Tag("known-issue")` cho `AT-ORD-01` thay vì sửa `OrderServiceImpl.java:197`
1. **Nguyên tắc kiểm thử độc lập (QA Boundary):** `OrderServiceImpl.java:197` gọi `productService.getById(orderProduct.getId())` (truyền nhầm ID của bản ghi `OrderProduct` thay vì ID/SKU của `Product` → ném `EntityNotFoundException: Unable to find Product with id 1`, HTTP 400). Trong đồ án kiểm thử hệ thống bên thứ ba (Shopizer 3.2.5), QA không tự ý sửa logic nghiệp vụ lõi của SUT để ép test xanh; bug được ghi nhận minh bạch kèm stacktrace và bằng chứng Run `#9` (`50447480908`) chặn CD thành công.
2. **Lý do kỹ thuật phải gắn `@Disabled` bên cạnh `@Tag("known-issue")`:** Do `api-tests/pom.xml:52` cấu hình `<excludedGroups>${test.excluded.groups}</excludedGroups>`, việc truyền `-DexcludedGroups=known-issue` qua dòng lệnh Maven không ghi đè được property `test.excluded.groups`. Gắn `@Disabled("Known bug Shopizer 3.2.5: Unable to find Product with id 1 (OrderServiceImpl:197)")` đảm bảo cả local lẫn CI đều hiển thị rõ ràng **`Skipped: 1`** thay vì giấu mất test case.

#### C. Kiểm chứng cách Assert `P-02` và `P-08` (Không phải "làm yếu test cho xanh")
- **Lỗ hổng bảo mật `P-02` (`GET /api/v1/sec/private/groups`, `GET /api/v1/sec/private/permissions`):**
  - Trong `ApiFullSweepTest.java:170-175`, các endpoint có trong `known-issues.csv` bị assert **chính xác mã lỗi hiện tại** (`assertThat(status).isEqualTo(200)`) kèm thông báo `"KNOWN ISSUE - xóa khỏi known-issues.csv khi đã sửa"`.
  - Đây là kỹ thuật **Known-Issue Regression Pinning**: không dùng điều kiện lỏng như `isIn(200, 401)` — ngay khi nhà phát triển vá lỗ hổng (trả 401), test sẽ tự động báo đỏ nhắc QA gỡ baseline và kích hoạt kiểm tra 401/403 chuẩn.
- **Lỗi validation giỏ hàng `P-08` (số lượng $\le 0$):**
  - `CartApiTest.java:105-162` (`AT-CRT-03`, `AT-CRT-04`): pin chính xác hành vi lỗi hiện tại (`201`, `total = 0.00` và `-25.50`, `quantity = 0` và `-1`) kèm `@Tag("known-issue")`, `@Tag("P-08")`.
  - `OrderCheckoutApiTest.java:170-196` (`AT-ORD-03`): assert **đúng đặc tả nghiệp vụ** (`statusCode >= 400`, không cho đặt hàng với SL `-1`), đồng thời ghi nhận rõ trong `docs/FACTS.md:30` rằng Shopizer vẫn tính tổng tiền âm `-25.00` và chỉ chặn gián tiếp ở bước đối chiếu `Payment.amount`.

---

### 2.4. Tier 4 — E2E Tests (`e2e-tests/`, Playwright Java `1.45.1`)

| Test ID | Class & Ứng dụng | Hành vi thực tế kiểm thử trên trình duyệt | Assertion trên UI/API |
| :--- | :--- | :--- | :--- |
| **ET-PRD-01** | `ProductE2ETest` (Storefront `:3000`) | Seed danh mục + SP giá `39.99` qua API → mở trang chủ → click danh mục → mở trang chi tiết SP | Assert `page.title() == "Shopizer"`, `body` chứa tên SP & `"39.99"`, URL khớp `/product/<friendlyUrl>` + chụp 2 ảnh bằng chứng. |
| **ET-CRT-01** | `CartE2ETest` (Storefront `:3000`) | Seed SP giá `45.50` → vào danh mục → bật List View → click `Add to cart` và chờ API `POST /api/v1/cart` → mở mini-cart → click `View Cart` | Chờ `table` hiển thị tên SP, assert `body` chứa tên SP & `"45.50"` + chụp ảnh `/cart`. |
| **ET-ORD-01** | `CheckoutE2ETest` (Storefront `:3000`) | Seed SP giá `55.00` → thêm vào giỏ (chờ `POST /api/v1/cart`) → mở mini-cart → click `Checkout` | Assert URL chứa `/checkout`, `body` chứa tên SP & `"55.00"`, `input.count() > 0` + chụp ảnh `/checkout`. |
| **ET-ADM-01** | `AdminE2ETest` (Admin UI `:82`) | Mở `#/auth` → điền `username`, `password` → bấm Submit → chờ điều hướng `#/pages/home` | Assert title chứa `"Shopizer"`, URL chứa `#/pages/home`, `"Administrator User"` visible + chụp ảnh Dashboard. |
| **ET-ADM-02** | `AdminE2ETest` (Admin UI `:82`) | Seed SP song ngữ `en`/`fr` giá `69.99` → đăng nhập Admin → mở `#/pages/catalogue/products/products-list` | Chờ cell SKU xuất hiện, assert trang hiển thị đúng `prod.sku`, `prod.name`, `"69.99"` + chụp ảnh bảng sản phẩm. |

**Đánh giá trung thực điểm mạnh & điểm yếu của Tier 4:**
- **Điểm mạnh:** Tất cả 5 kịch bản đều chạy trình duyệt Chromium thật, gọi API backend thật, seed/dọn dữ liệu độc lập qua `E2EDataFixture` (LIFO cleanup) và assert đúng dữ liệu nghiệp vụ trên DOM — **không phải test chỉ mở trang cho có**.
- **3 điểm yếu cần chuẩn bị trước khi hội đồng hỏi:**
  1. `ET-ORD-01` mới kiểm tra đến màn hình `/checkout` (tóm tắt đơn hàng + form), **chưa bấm nút đặt hàng cuối cùng** (vì vướng bug `OrderServiceImpl:197` và cấu hình cổng thanh toán trên giao diện React).
  2. Một số assertion đang kiểm tra trên `page.locator("body").innerText()` (khá rộng, có thể thu hẹp về `table` hoặc container sản phẩm cụ thể hơn).
  3. Chưa có kịch bản E2E negative (ví dụ đăng nhập Admin sai mật khẩu kiểm tra thông báo lỗi trên UI).

---

## PHẦN 3: RÀ SOÁT PIPELINE CI/CD & BẢO MẬT

### 3.1. Rà soát `.github/workflows/ci.yml` (567 dòng, 7 jobs) và `sm-shop/Dockerfile` (26 dòng)

| Hạng mục | Vị trí | Đánh giá & Vấn đề phát hiện |
| :--- | :--- | :--- |
| **Trivy action dùng `@master`** | `ci.yml:174, 479` | Dùng mutable branch `aquasecurity/trivy-action@master` thay vì pin version/commit SHA (vd `@0.28.0`) — tiềm ẩn rủi ro supply-chain nếu upstream thay đổi. |
| **SpotBugs fail âm thầm** | `ci.yml:50-53` | Thiếu khai báo `spotbugs-maven-plugin` 4.x trong `pom.xml`, dẫn đến `spotbugsXml.xml` không được sinh ra và artifact bị bỏ qua (`if-no-files-found: ignore`). |
| **Playwright không cache browser** | `ci.yml:386-392` | Mỗi lần chạy job `e2e-tests` đều tải lại Chromium + system deps (~150MB), làm tốn thêm ~30–40 giây. |
| **Frontend image dùng `:latest`** | `ci.yml:362, 367` | Kéo `shopizer-shop-reactjs:latest` và `shopizer-admin:latest` — nên pin tag/digest để tránh test vỡ đột ngột nếu upstream cập nhật UI. |
| **CD Smoke Test dùng `ci_temp_password`** | `ci.yml:448, 501` | Dùng mật khẩu tạm cục bộ cho MySQL service trong job `cd` (khác với `api`/`e2e-tests` có bước `ALTER USER` sang `secrets.DB_PASSWORD`). Dù chỉ là container sống ~2 phút, nên đồng nhất để tăng tính kỷ luật bảo mật. |
| **`dorny/test-reporter` trên PR từ fork** | `ci.yml:57, 119, 274, 410` | Hoạt động tốt với PR cùng repo (như `demo/ci-block-pr-test`), nhưng với PR từ fork ngoài thì `GITHUB_TOKEN` chỉ có quyền read-only nên `checks: write` sẽ bị từ chối. |
| **`sm-shop/Dockerfile`** | `Dockerfile:1-26` | Hiện đại và gọn: `eclipse-temurin:11-jre-alpine`, chạy bằng non-root user `shopizer`, cài `curl` cho `HEALTHCHECK`, không nhúng secret vào image, dùng `exec java` để nhận tín hiệu `SIGTERM` chuẩn PID 1. |

### 3.2. Giải thích kỹ thuật 3 quyết định thiết kế trong Pipeline
1. **Tại sao `SpotBugs` để `continue-on-error: true` và `Trivy` để `exit-code: '0'` (Report-Only)?**
   - Shopizer 3.2.5 là codebase legacy xây trên Spring Boot `2.5.12` (đã hết vòng đời hỗ trợ OSS) với nhiều thư viện transitive chứa CVE cũ (CRITICAL/HIGH) và hàng trăm cảnh báo static analysis có sẵn.
   - Nếu bật chế độ chặn build (`exit-code: '1'`) ngay lập tức, 100% pipeline sẽ luôn đỏ trừ khi nâng cấp toàn bộ hệ thống lên Spring Boot 3.x / Java 17 (nằm ngoài phạm vi chuyên đề kiểm thử).
   - Trong thực tế DevSecOps, quy trình chuẩn cho dự án legacy là chạy ở **Audit / Visibility Mode** trước để thu thập báo cáo (`trivy-fs-report.txt`, `trivy-image-report.txt`), thiết lập baseline rủi ro, sau đó mới siết chặt dần theo chính sách tổ chức.
2. **Tại sao `build` chỉ đóng gói `shopizer.jar` 1 lần rồi dùng `upload-artifact` / `download-artifact`?**
   - Tuân thủ nguyên tắc vàng của CI/CD: **"Build Once, Test & Deploy Everywhere"**.
   - Giúp tiết kiệm 2–3 lần biên dịch Maven (~3–5 phút tổng thời gian runner), đồng thời **đảm bảo tính bất biến (artifact immutability)**: đúng file `shopizer.jar` đã vượt qua Tier 3 API và Tier 4 E2E sẽ là file được đóng gói vào Docker image ở job `cd` và đẩy lên `ghcr.io`.
3. **Bước Staging Smoke Test trong job `cd` (`ci.yml:496-518`) kiểm tra những gì trước khi push `ghcr.io`?**
   - Khởi chạy container thật từ image vừa build (`${IMAGE_LOWER}:${github.sha}`) kết nối với MySQL 8 thật (`SPRING_PROFILES_ACTIVE=mysql`).
   - Xác minh 4 điều kiện sống còn: (1) container non-root `shopizer` khởi động thành công không lỗi quyền file, (2) đọc được `search/MAPPINGS.json` từ fat JAR, (3) kết nối và khởi tạo schema MySQL 8 thành công, (4) hai endpoint `GET /v2/api-docs` và `GET /api/v1/category` trả về HTTP `200 OK` (chứng minh cả web layer lẫn DB query đều sống) rồi mới cấp phép `docker push` lên `ghcr.io`.

---

## PHẦN 4: ĐỐI CHIẾU SỐ LIỆU GIỮA CODE THẬT – CI – BÁO CÁO WORD

> **Lưu ý kiểm tra file Word (`.docx`):** Đã quét đệ quy toàn bộ repository `shopizer/`, **không có file `.docx` nào nằm bên trong repo** (báo cáo Word đang nằm ngoài thư mục dự án). Do đó bảng dưới đây đối chiếu chéo giữa **Mã nguồn thật** ↔ **CI Run `#10` (`50452717227`)** ↔ **CI Run `#11` (`50455514968` — mới nhất, XANH 100%)** ↔ **Tài liệu repo (`README.md`, `docs/FACTS.md`, `reports/evidence/`)** và **các con số bạn nêu trong báo cáo Word**.

| Chỉ số | Mã nguồn thật | CI Run `#10` (`980cd94`) | CI Run `#11` (`8acaeba`, mới nhất) | Tài liệu repo / Báo cáo Word | Tình trạng khớp |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Tier 1 — Unit Tests** | 421 (`sm-core`: 317, `sm-shop`: 104) | 421 PASS | 421 PASS | 421 (`README.md`, `EVIDENCE_INDEX.md`) | **KHỚP** |
| **Tier 2 — Integration Tests** | 4 tests (3 classes, H2/JPA) | 4 PASS | 4 PASS | 4 (`FACTS.md`, `EVIDENCE_INDEX.md`) | **KHỚP** |
| **Tier 3 — API Tests** | 267 (266 PASS, 1 SKIPPED `AT-ORD-01`; 3 Probe excluded) | 266 PASS, 1 SKIPPED | 266 PASS, 1 SKIPPED | 266 PASS, 1 SKIPPED (`README.md`, `EVIDENCE_INDEX.md`) | **KHỚP** |
| **Endpoints quét (`ApiFullSweepTest`)** | 309 endpoints, 52 `known-issues.csv` | 309 / 52 | 309 / 52 | 309 / 52 (`FACTS.md`, `EVIDENCE_INDEX.md`) | **KHỚP** |
| **Tier 4 — E2E Tests** | 5 tests (4 classes, Playwright Java) | 5 PASS | 5 PASS | 5 (`README.md`, `EVIDENCE_INDEX.md`) | **KHỚP** |
| **JaCoCo `sm-core` (Total Line)** | Local CSV: **20.46%** (gộp Unit + Integration!) | CI Pure Unit (~11.5%) | CI Pure Unit (~11.5%) | Word ghi **11.47%**; `EVIDENCE_INDEX.md:61` ghi **11.53%**; file `reports/evidence/jacoco/sm-core-jacoco.csv` lại là **20.46%**! | **LỆCH (CẦN SỬA!)** |
| **JaCoCo `sm-shop` (Total Line)** | Local CSV: **7.92%** | CI Pure Unit (**4.12%**) | CI Pure Unit (**4.12%**) | Word & `EVIDENCE_INDEX.md:62` ghi **4.12%**; file `reports/evidence/jacoco/sm-shop-jacoco.csv` lại là **7.92%**! | **LỆCH (CẦN SỬA!)** |
| **Số lượng Job CI** | `.github/workflows/ci.yml`: **7 jobs** | **6 jobs** (6m 14s, 10 artifacts) | **7 jobs** (6m 58s, 10 artifacts — thêm `summary`) | `README.md:37` ghi 7 jobs; nếu Word đang dẫn Run `#10` thì chỉ có 6 jobs | **LỆCH NHẸ (NÊN CẬP NHẬT SANG #11)** |
| **SpotBugs Artifact** | `ci.yml:84-92` có step upload | **Không có** trong 10 artifacts | **Không có** trong 10 artifacts | Nếu Word ghi đã xuất báo cáo SpotBugs thì **không khớp thực tế** | **LỆCH (CẦN LƯU Ý)** |
| **Phiên bản Shopizer** | `pom.xml`: `3.2.5`; nhánh gốc: `3.2.7` | `3.2.5` | `3.2.5` | `README.md:3` ghi `3.2.5`, nhưng `README.md:108-112` (nội dung gốc cũ) còn ghi `3.2.7` | **LỆCH NHẸ** |

### Các chỗ cần sửa ngay trước khi chốt báo cáo Word:
1. **Thống nhất số liệu JaCoCo:** Tải trực tiếp artifact `tier1-jacoco-coverage-reports` từ **CI Run `#11` (`50455514968`)** để thay cho 2 file CSV/HTML trong `reports/evidence/jacoco/` (hiện đang là bản local bị cộng dồn Integration Test nên ra `20.46%` và `7.92%`), sau đó dùng **1 con số chính xác duy nhất** từ CI trong cả Word lẫn `reports/evidence/EVIDENCE_INDEX.md:61-62`.
2. **Cập nhật ảnh & số liệu CI sang Run `#11` (`50455514968`):** Run `#11` đã chạy XANH 100% cả **7 jobs** (có `Unified 4-Tier Test & CI/CD Summary` và `dorny/test-reporter`), khớp hoàn toàn với `README.md:37` và `ci.yml`.
3. **Không khẳng định SpotBugs đã xuất báo cáo XML thành công** nếu chưa thêm khai báo `spotbugs-maven-plugin` `4.8.x` vào `pom.xml`.
4. **Xóa file rác rỗng** `sm-core/src/main/java/com/salesmanager/core/business/utils/com/salesmanager/core/business/utils/Productpriceutilstest.java` và xóa dòng import trùng trong `SearchServiceImpl.java:5`.

---

## PHẦN 5: 15 CÂU HỎI PHẢN BIỆN KHÓ NHẤT & GỢI Ý CÁCH TRẢ LỜI

### Câu 1: Em nói không sửa mã nguồn ứng dụng, vậy tại sao `git diff` lại sửa `SearchServiceImpl.java`?
- **Trả lời mẫu:** Dạ, em chỉ sửa duy nhất phương thức `loadClassPathResource()` tại `SearchServiceImpl.java:513-518` (đổi `res.getFile()` sang `res.getInputStream()`) vì đây là lỗi hạ tầng đóng gói fat JAR của Spring Boot — khi chạy `java -jar sm-shop/target/shopizer.jar` trên CI/Docker, tệp `search/MAPPINGS.json` nằm bên trong JAR không thể đọc như `File` trên ổ đĩa. Em hoàn toàn không thay đổi bất kỳ logic nghiệp vụ nào của Shopizer để làm xanh test.

### Câu 2: Tại sao tỉ lệ tháp kiểm thử thực tế của em (421 Unit : 4 Integration : 267 API : 5 E2E ≈ 60.4% : 0.6% : 38.3% : 0.7%) lại lệch so với tỉ lệ lý thuyết 70/20/10?
- **Trả lời mẫu:** Dạ, tỉ lệ 70/20/10 là hướng dẫn định tính cho dự án phát triển mới từ đầu. Với Shopizer 3.2.5 là hệ thống **Headless REST API** có sẵn **309 endpoints**, rủi ro lớn nhất nằm ở tầng hợp đồng API và phân quyền. Vì vậy em kết hợp Tier 2 (4 bài Integration JPA/H2 trọng tâm CRUD + Rollback) với Tier 3 (267 bài API, trong đó 241 bài là `ApiFullSweepTest` tự động sinh từ Swagger `/v2/api-docs`). Nếu gộp tầng giữa (Integration + API) thì tầng Unit vẫn chiếm đa số (~60.4%), tầng E2E giữ ở mức tối thiểu (~0.7%, 5 kịch bản cốt lõi) đúng tinh thần tốc độ và chi phí bảo trì của tháp kiểm thử.

### Câu 3: Em phát hiện lỗi thật ở `OrderServiceImpl.java:197` (`AT-ORD-01`), tại sao lại gắn `@Disabled` cho CI xanh thay vì sửa luôn bug đó?
- **Trả lời mẫu:** Dạ, mục tiêu chuyên đề của em là xây dựng hệ thống kiểm thử tự động để **phát hiện và chứng minh lỗi của SUT nguyên bản**, không can thiệp sửa logic nghiệp vụ của Shopizer. Trước khi gắn `@Disabled`, em đã giữ test ở trạng thái fail trên **CI Run `#9` (`50447480908`)** để chứng minh pipeline chặn CD thành công. Sau đó em gắn `@Tag("known-issue")` + `@Disabled("Known bug Shopizer 3.2.5: Unable to find Product with id 1 (OrderServiceImpl:197)")` để đánh dấu minh bạch `1 Skipped` (không xóa test, không sửa assertion) nhằm cho phép kiểm chứng tiếp luồng CD đến cuối pipeline.

### Câu 4: Tại sao độ phủ JaCoCo tổng toàn module chỉ ~11.5% (`sm-core`) và 4.12% (`sm-shop`)? Như vậy có quá thấp không?
- **Trả lời mẫu:** Dạ, Shopizer 3.2.5 có gần 24,000 dòng lệnh ở `sm-core` (9,907 dòng) và `sm-shop` (13,836 dòng), bao gồm rất nhiều module ngoài phạm vi như CMS, Elasticsearch, email, shipping/tax plugins và các Populator/DTO. Nếu chỉ nhìn % tổng toàn repo thì thấp, nhưng nếu nhìn vào **các lớp nghiệp vụ lõi có rủi ro cao** trong phạm vi kiểm thử thì độ phủ rất cao: `JWTTokenUtil` 100%, `CustomerServiceImpl` 100%, `CategoryServiceImpl` 99.3%, `ProductServiceImpl` 97.8%, `DataUtils` 96.8%, `PaymentServiceImpl` 81.9%, `ProductPriceUtils` 74.2%. Ngoài ra, các lớp Controller và tầng DB còn được bao phủ bổ sung ở Tier 2 và Tier 3.

### Câu 5: Cụ thể tại sao 2 lớp `ShoppingCartFacadeImpl` (24.3%) và `CustomerFacadeImpl` (5.1%) lại dưới ngưỡng 30%?
- **Trả lời mẫu:** Dạ, có 2 nguyên nhân kỹ thuật rõ ràng. Thứ nhất, `ShoppingCartFacadeImpl` là một God Class dài 503 dòng phụ thuộc chặt nhiều Populator và service nên việc cô lập hoàn toàn bằng Unit Test rất tốn chi phí và dễ gãy; em đã bù đắp phần còn lại bằng `CartApiTest` (Tier 3) và `CartE2ETest` (Tier 4). Thứ hai, trong `sm-shop` có **2 lớp trùng tên `CustomerFacadeImpl`**: lớp mới (`store.facade.customer.CustomerFacadeImpl`) đã đạt **97.5%**, còn con số **5.1%** thuộc về lớp legacy (`store.controller.customer.facade.CustomerFacadeImpl`, 448 dòng) vốn phục vụ giao diện JSP cũ.

### Câu 6: Trong `ApiFullSweepTest` (P-02) và `CartApiTest` (P-08), em lại assert `200` và `201` cho hành vi lỗi — có phải em đang "làm yếu test để CI xanh"?
- **Trả lời mẫu:** Dạ không ạ. Đó là kỹ thuật **Known-Issue Regression Pinning** (ghim chính xác trạng thái lỗi hiện tại). Cụ thể, với P-02 (`/api/v1/sec/private/groups`), `ApiFullSweepTest.java:172` assert chính xác `status == 200` đối chiếu từ `known-issues.csv` (không dùng điều kiện lỏng `200 hoặc 401`). Ngay khi lập trình viên vá lỗi (trả 401), test sẽ lập tức fail để nhắc QA xóa dòng đó khỏi `known-issues.csv` và chuyển sang kiểm tra 401 chuẩn. Tương tự, ở `OrderCheckoutApiTest.java:192` (`AT-ORD-03`), em vẫn giữ đúng assertion nghiệp vụ bắt buộc từ chối (`status >= 400`).

### Câu 7: Em chứng minh bằng cách nào rằng CI thực sự chặn được code lỗi trước khi merge hoặc deploy?
- **Trả lời mẫu:** Dạ, em có **2 bằng chứng độc lập**. Thứ nhất là bằng chứng thực chiến trên **Run `#9` (`50447480908`)**: khi Tier 3 API phát hiện lỗi thật `AT-ORD-01`, job `api` báo đỏ và job `cd` tự động chuyển sang `skipped`, chặn đứng việc build và push Docker image lỗi lên `ghcr.io`. Thứ hai, em đã tạo sẵn nhánh **`demo/ci-block-pr-test`** (commit `a021387`) cố tình làm sai assertion trong `DataUtilsTest.java` để có thể mở Pull Request trực tiếp và demo CI chặn ngay ở Tier 1 trong chưa đầy 1 phút.

### Câu 8: Tier 2 Integration Test dùng H2 In-Memory, còn Tier 3 API Test dùng MySQL 8 — sự khác biệt là gì và tại sao không dùng MySQL cho cả Tier 2?
- **Trả lời mẫu:** Dạ, Tier 2 chạy trắng-hộp (white-box) trong JVM thông qua `@SpringBootTest` + Spring Data JPA để kiểm tra ánh xạ Entity, Repository và Transaction Rollback thật với tốc độ rất nhanh (~45 giây trên CI, không cần khởi động container DB). Tuy nhiên H2 khác MySQL về SQL dialect, charset `utf8mb4` và khóa ngoại chặt, nên em bù lại bằng việc chạy **Tier 3 API và Tier 4 E2E trên MySQL 8.0 thật**. Hướng nâng cấp tiếp theo là dùng **Testcontainers (MySQL 8)** cho Tier 2 để thu hẹp hoàn toàn khoảng cách môi trường.

### Câu 9: Khi chạy API Test và E2E Test nhiều lần liên tiếp trên cùng một DB, em xử lý dữ liệu test như thế nào để không bị đụng độ hay để lại dữ liệu rác?
- **Trả lời mẫu:** Dạ, em thiết kế 2 lớp Fixture chuyên biệt là `CatalogFixture` (Tier 3) và `E2EDataFixture` (Tier 4, triển khai `AutoCloseable`). Mỗi test đều tự tạo dữ liệu độc lập với mã định danh duy nhất (UUID/timestamp) thông qua Admin API, ghi nhận lại các ID đã tạo và tự động xóa ngược theo thứ tự **LIFO** (xóa giỏ hàng → xóa sản phẩm → xóa danh mục) trong khối `finally` / `try-with-resources`. Riêng `CartApiTest` còn assert `fixture.leftovers().isEmpty()` để đảm bảo không sót dữ liệu rác.

### Câu 10: Tại sao em chọn Playwright Java thay vì Selenium WebDriver hay Cypress cho Tier 4?
- **Trả lời mẫu:** Dạ có 3 lý do kỹ thuật: (1) **Đồng nhất hệ sinh thái Java 11 + Maven + JUnit 5** với 3 tầng trước, giúp chung một quy trình build, Surefire XML report và `dorny/test-reporter` (Cypress chỉ hỗ trợ JS/TS); (2) **Auto-waiting tích hợp sẵn** và hỗ trợ chặn/chờ network (`page.waitForResponse`) giúp xử lý SPA React/Angular của Shopizer ổn định, giảm mạnh flaky test so với Selenium vốn dễ lệ thuộc `Thread.sleep` hoặc WebDriverManager; (3) Hỗ trợ xuất Trace & Screenshot gốc rất thuận tiện khi debug lỗi trên CI headless.

### Câu 11: Tại sao `CheckoutE2ETest` (`ET-ORD-01`) mới dừng ở màn hình `/checkout` mà chưa bấm nút đặt hàng hoàn tất?
- **Trả lời mẫu:** Dạ em xin thừa nhận đây là giới hạn có chủ đích của Tier 4 hiện tại do 2 nguyên nhân đã xác minh ở Tier 3: (1) backend Shopizer 3.2.5 có bug thật tại `OrderServiceImpl.java:197` khiến checkout giỏ hàng hợp lệ luôn trả HTTP 400 (`Unable to find Product with id 1`), và (2) DB sạch chưa bật sẵn cổng thanh toán trên giao diện Storefront. Vì vậy `ET-ORD-01` tập trung xác minh trọn vẹn luồng UI từ chọn sản phẩm → gọi `POST /api/v1/cart` → điều hướng `/checkout` → hiển thị đúng sản phẩm, giá tiền `55.00` và biểu mẫu thanh toán.

### Câu 12: Trong `ci.yml`, `SpotBugs` để `continue-on-error: true` và `Trivy` để `exit-code: '0'` — vậy bước bảo mật có bị xem là hình thức không?
- **Trả lời mẫu:** Dạ không hẳn là hình thức, mà là chiến lược **Audit Mode** cho mã nguồn legacy. Shopizer 3.2.5 chạy trên Spring Boot 2.5.12 nên tồn tại sẵn nhiều CVE ở thư viện nền; nếu đặt `exit-code: '1'` thì pipeline sẽ tắc hoàn toàn khi chưa nâng cấp framework. Trivy hiện vẫn quét thật cả filesystem lẫn Docker image và xuất 2 artifact (`security-trivy-fs-report`, `security-trivy-image-report`) làm bằng chứng đánh giá rủi ro. Riêng với SpotBugs, qua rà soát thực tế em nhận thấy cần bổ sung khai báo `spotbugs-maven-plugin` `4.8.x` vào `pom.xml` để sinh file XML ổn định trên Java 11 thay vì để plugin mặc định bị lỗi.

### Câu 13: Em giải thích cơ chế bảo mật token/password trên CI và Docker như thế nào? Tại sao trong `ci.yml` vẫn thấy chữ `ci_temp_password`?
- **Trả lời mẫu:** Dạ, không có bất kỳ mật khẩu thật hay token nào bị hardcode trong mã nguồn hay Docker image (`sm-shop/Dockerfile` nhận cấu hình hoàn toàn qua biến môi trường runtime và chạy bằng non-root user `shopizer`). Trên CI, mật khẩu DB thật và Admin lấy từ GitHub Secrets (`DB_PASSWORD`, `ADMIN_PASSWORD`), quyền push GHCR dùng `GITHUB_TOKEN` tự động hết hạn sau job. Chuỗi `ci_temp_password` chỉ là mật khẩu khởi tạo tạm của service container MySQL 8 trong runner cô lập, và ngay ở bước tiếp theo trong job `api` (`ci.yml:237`) và `e2e-tests` (`ci.yml:344`), pipeline chạy `ALTER USER` đổi sang `secrets.DB_PASSWORD`.

### Câu 14: Qua kiểm tra mã nguồn, có 7 hàm Unit Test không có câu lệnh `assert` tường minh (trong đó 2 hàm ở `PaymentFacadeImplUnitTest`) — em giải thích sao?
- **Trả lời mẫu:** Dạ em xin nhận thiếu sót này rất thẳng thắn. Trong 7 hàm đó, 5 hàm (`PaymentServiceUnitTest` dòng 702/710/718 và `CustomerFacadeImplUnitTest` dòng 159/233) kiểm thử phương thức `void` ở kịch bản hợp lệ (nếu sai logic sẽ ném exception làm fail test), nhưng về chuẩn Clean Test em nên bọc rõ bằng `assertThatCode(...).doesNotThrowAnyException()`. Còn 2 hàm `testSaveConfiguration_DoesNotThrow` và `testDeleteConfiguration_DoesNotThrow` trong `PaymentFacadeImplUnitTest.java:167-177` thực sự còn yếu vì 2 hàm tương ứng trong Shopizer 3.2.5 là stub rỗng; hướng cải thiện là loại bỏ hoặc gắn chú thích rõ thay vì giữ test hình thức.

### Câu 15: Pipeline hiện chạy mất gần 7 phút (`6m 58s` ở Run `#11`). Nếu áp dụng cho nhóm phát triển đông người, em sẽ tối ưu những điểm nghẽn nào?
- **Trả lời mẫu:** Dạ có 4 điểm tối ưu hiệu quả nhất ngay trong `ci.yml`: (1) **Cache trình duyệt Playwright** (`~/.cache/ms-playwright`) để không tải lại Chromium mỗi lần chạy job `e2e-tests` (giảm ~30–40 giây); (2) **Pin version cố định** cho `trivy-action` (thay `@master`) và Docker image Storefront/Admin (thay `:latest`) để tránh bất ổn; (3) **Tách chiến lược trigger**: trên Pull Request chạy nhanh Tier 1 + Tier 2 + API Smoke, còn Full Sweep 309 endpoints + E2E + CD chỉ chạy khi merge vào nhánh chính hoặc chạy định kỳ ban đêm (nightly); (4) Khai báo rõ `spotbugs-maven-plugin` 4.x trong `pom.xml` để kích hoạt đầy đủ phân tích tĩnh.
