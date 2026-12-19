# BÁO CÁO TRIỂN KHAI GIAI ĐOẠN 3 – HOÀN THIỆN CI/CD ĐA TẦNG, QUALITY GATE & BẢO MẬT

- **Dự án:** `shopizer` (nhánh `do-an-kiem-thu`, Java 11 + Spring Boot 2.5.12 + Maven)
- **Chuyên đề:** Kiểm thử đa tầng kết hợp CI/CD
- **Ngày hoàn thành:** 2026-12-19

---

## 1. Kiến trúc Pipeline CI/CD hoàn chỉnh (`.github/workflows/ci.yml`)

```mermaid
flowchart TD
    TRIG["Trigger: push / pull_request / workflow_dispatch"] --> T1
    TRIG --> T2
    TRIG --> BLD

    T1["Tier 1: unit-tests<br/>421 Pure Unit Tests + JaCoCo Quality Gate<br/>+ SpotBugs Static Analysis"]
    T2["Tier 2: integration-tests<br/>sm-core @Tag('integration') (JPA + H2)"]
    BLD["Build & Security: build<br/>Build shopizer.jar 1 lần duy nhất<br/>+ Upload Artifact shopizer-jar<br/>+ Trivy Filesystem Scan"]

    T1 --> T3
    T2 --> T3
    BLD --> T3

    T1 --> T4
    T2 --> T4
    BLD --> T4

    T3["Tier 3: api (RestAssured)<br/>MySQL 8.0 + Download shopizer.jar<br/>+ Runtime -Dspring.profiles.active=mysql<br/>+ API Tests + Upload Surefire & Sweep CSV"]
    T4["Tier 4: e2e-tests (Playwright Java)<br/>MySQL 8.0 + Download shopizer.jar<br/>+ Storefront (:3000) & Admin UI (:82)<br/>+ 5 E2E Tests + Upload Screenshots/Traces"]

    T3 --> CD
    T4 --> CD

    CD["Tier 5: CD Pipeline (push / dispatch)<br/>Build Docker (Eclipse Temurin 11 JRE Alpine)<br/>+ Trivy Container Image Scan<br/>+ Staging Smoke Test (/v2/api-docs & /api/v1/category)<br/>+ Push ghcr.io/&lt;owner&gt;/shopizer"]
```

---

## 2. Chi tiết các thay đổi đã thực hiện

### 2.1. Bổ sung Tier 2 (`integration-tests`) và Tier 4 (`e2e-tests`)
- **Job `integration-tests` (Tier 2):**
  - Chạy `./mvnw -B test -pl sm-core -am -Dgroups=integration -DfailIfNoTests=false` để thực thi bộ Integration Test mới (`CategoryIntegrationTest`, `ProductIntegrationTest`, `OrderIntegrationTest`) trên Spring Boot Test + JPA + H2 In-Memory.
  - Upload Surefire report (`tier2-integration-surefire-reports`) và xuất tóm tắt lên `$GITHUB_STEP_SUMMARY`.
- **Job `e2e-tests` (Tier 4):**
  - Khởi động dịch vụ `mysql:8.0`, tải `shopizer.jar` từ artifact chung, chạy backend bằng profile `mysql` lúc runtime, khởi chạy 2 container frontend thật (`shopizerecomm/shopizer-shop-reactjs` cổng `3000` và `shopizerecomm/shopizer-admin` cổng `82`), cài đặt Playwright Chromium và chạy toàn bộ 5 kịch bản E2E Playwright Java (`e2e-tests/pom.xml`).
  - Upload đầy đủ Surefire report cùng ảnh chụp màn hình và Playwright Trace (`tier4-e2e-reports-and-artifacts`).

### 2.2. Tối ưu loại bỏ build lặp lại (Build Once, Run Everywhere)
- **Trước đây:** Job `build` chạy `./mvnw -B -DskipTests install` nhưng không lưu artifact; sang job `api` lại phải tạo `database.properties` rồi chạy `./mvnw -B -DskipTests -pl sm-shop -am package` để đóng gói lại `shopizer.jar` từ đầu.
- **Hiện tại:**
  - Job `build` biên dịch & đóng gói `sm-shop/target/shopizer.jar` **đúng 1 lần duy nhất** (`./mvnw -B -DskipTests package -pl sm-shop -am`) và upload thành artifact `shopizer-jar`.
  - Cả 3 job downstream (`api`, `e2e-tests`, `cd`) đều tải trực tiếp `shopizer-jar` và truyền thông số kết nối MySQL qua JVM system properties kết hợp profile `-Dspring.profiles.active=mysql` (đọc `classpath:profiles/mysql/database.properties`, vốn để trống `db.jdbcUrl`/`db.user`/`db.password` để nạp từ runtime). Không nhúng mật khẩu vào file JAR hay Docker image.

### 2.3. Hiện đại hóa `sm-shop/Dockerfile` & Bổ sung Job CD (`cd`)
- **`sm-shop/Dockerfile` mới:**
  - Nâng cấp base image từ `adoptopenjdk/openjdk11-openj9:alpine` (đã ngừng bảo trì) lên **`eclipse-temurin:11-jre-alpine`**.
  - Bỏ các dòng copy lỗi thời (`COPY SALESMANAGER.h2.db /`, `COPY ./files /files`).
  - Tạo non-root user `shopizer`, cài `curl` và bổ sung `HEALTHCHECK` kiểm tra `/actuator/health/ping` hoặc `/v2/api-docs`.
  - Hỗ trợ tùy biến runtime qua `SPRING_PROFILES_ACTIVE` và `JAVA_OPTS`.
- **Job `cd` (Continuous Delivery):**
  - Chỉ chạy sau khi toàn bộ cả 4 tầng kiểm thử (`unit-tests`, `integration-tests`, `api`, `e2e-tests`) đều PASS trên sự kiện `push` hoặc `workflow_dispatch`.
  - Thực hiện: Build Docker image → **Trivy Container Image Scan** → **CD Staging Smoke Test** (khởi chạy chính Docker image vừa build nối với MySQL 8.0, xác minh `HTTP 200` cho `/v2/api-docs` và `/api/v1/category`) → Đăng nhập và đẩy image lên **GitHub Container Registry (`ghcr.io`)** với tag `:${{ github.sha }}` và `:latest`.

### 2.4. JaCoCo Quality Gate & Quét bảo mật (SpotBugs + Trivy)
- **JaCoCo Quality Gate (Tier 1):** Gọi `.github/scripts/check-coverage.sh` ngay sau bước Unit Test — chặn pipeline (`exit 1`) nếu module không đạt ngưỡng `pom.xml` hoặc thiếu/rỗng file `jacoco.csv`, đồng thời xuất bảng báo cáo đầy đủ lên GitHub Step Summary.
- **SpotBugs Static Analysis (Tier 1):** Chạy `./mvnw -B spotbugs:spotbugs -pl sm-core,sm-shop` và upload `spotbugsXml.xml` (`tier1-spotbugs-reports`).
- **Trivy Vulnerability Scanner:** Quét 2 lớp bằng `aquasecurity/trivy-action@0.28.0` (`CRITICAL,HIGH`):
  1. Quét mã nguồn & dependency ở job `build` (`security-trivy-fs-report`).
  2. Quét container image ở job `cd` (`security-trivy-image-report`).

---

## 3. Kết quả xác minh cục bộ

| Hạng mục kiểm tra | Lệnh xác minh | Kết quả |
| :--- | :--- | :---: |
| Cú pháp YAML & DAG của `.github/workflows/ci.yml` | `python -c "import yaml; yaml.safe_load(...)"` | **PASS** (`YAML_OK`, đủ 6 job: `unit-tests`, `integration-tests`, `build`, `api`, `e2e-tests`, `cd`) |
| Build Docker Image `sm-shop/Dockerfile` (Temurin 11) | `docker build -f sm-shop/Dockerfile -t shopizer-temurin11:verify sm-shop` | **PASS** (build thành công `eclipse-temurin:11-jre-alpine` + non-root user + `curl` + `shopizer.jar`) |

> **Lưu ý quan trọng trước khi push kích hoạt CI trên GitHub:**
> - Đảm bảo repository đã bật `Settings → Actions → General → Workflow permissions → Read and write permissions` để job `cd` push được image lên `ghcr.io`.
> - Đảm bảo 2 GitHub Secrets `DB_PASSWORD` và `ADMIN_PASSWORD` đã được cấu hình.
> - Lưu ý ở Tier 3 (`api`), test `AT-ORD-01` (`OrderCheckoutApiTest`) đang phát hiện bug thật của Shopizer 3.2.5 tại `OrderServiceImpl.java:197` (sẽ làm job `api` báo đỏ đúng bản chất quality gate để chặn phát hành, trừ khi bạn sửa bug hoặc gắn `@Tag("known-issue")`).
