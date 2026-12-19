# Shopizer — Chuyên đề: Kiểm thử đa tầng kết hợp CI/CD

Dự án phát triển trên nền **Shopizer 3.2.5** (Java 11, Spring Boot 2.5.12, Maven, MySQL 8 / H2), triển khai đầy đủ mô hình **Tháp kiểm thử 4 tầng (Test Pyramid)** tích hợp **CI/CD đa tầng, Quality Gate và Quét bảo mật** trên GitHub Actions.

---

## Kiến trúc kiểm thử đa tầng & CI/CD

```text
                        ┌────────────────────────────────────┐
                        │  Tier 4: E2E Tests (Playwright)    │  e2e-tests/ (5 tests)
                        │  Storefront (:3000) & Admin (:82)  │
                        ├────────────────────────────────────┤
                        │  Tier 3: API Tests (RestAssured)   │  api-tests/ (267 tests)
                        │  Auth, Customer, Catalog, Cart,    │
                        │  Checkout & 309-endpoint Sweep     │
                        ├────────────────────────────────────┤
                        │  Tier 2: Integration Tests         │  sm-core/ @Tag("integration")
                        │  Spring Boot Test + JPA + H2       │  (Category, Product, Order)
                        ├────────────────────────────────────┤
                        │  Tier 1: Pure Unit Tests + JaCoCo  │  sm-core & sm-shop (421 tests)
                        │  JUnit 5 + Mockito + AssertJ       │  Isolated In-Memory, No DB
                        └────────────────────────────────────┘
                                          │
                                          ▼ (All 4 Tiers PASS)
                        ┌────────────────────────────────────┐
                        │  Tier 5: CD Pipeline               │  sm-shop/Dockerfile (Temurin 11)
                        │  Docker Build + Trivy Scan +       │  + Staging Smoke Test + GHCR
                        │  Push ghcr.io/<owner>/shopizer     │
                        └────────────────────────────────────┘
```

### Cấu trúc các module kiểm thử
- `sm-core/src/test/java/` & `sm-shop/src/test/java/`: **Tier 1 (Unit Tests — 421 tests)** và **Tier 2 (Integration Tests — `@Tag("integration")`)**.
- `api-tests/`: Module Maven độc lập cho **Tier 3 (Black-box API Testing)** bằng RestAssured 5.4.0 + JUnit 5 + `CatalogFixture` + `known-issues.csv`.
- `e2e-tests/`: Module Maven độc lập cho **Tier 4 (E2E Testing)** bằng **Playwright Java 1.45.1** + `E2EDataFixture` (seed/cleanup song ngữ `en`/`fr`).
- `.github/workflows/ci.yml`: Pipeline CI/CD hoàn chỉnh 7 job (`unit-tests`, `integration-tests`, `build`, `api`, `e2e-tests`, `cd`, `summary`), tích hợp **JaCoCo Quality Gate**, **SpotBugs**, **Trivy**, **dorny/test-reporter** và **Unified 4-Tier Dashboard Summary**.
- `docker-compose.yml` & `.env.example`: Chuẩn hóa môi trường MySQL 8.0 đồng bộ với CI.
- `docs/`: Tài liệu chuyên đề (`FACTS.md`, `Ma_tran_truy_vet_va_test_case.xlsx`, `test_cases_sheet3.txt`).
- `reports/`: Báo cáo Audit và kết quả triển khai từng giai đoạn (`PROJECT_AUDIT_REPORT.md`, `PHASE_1..3_REPORT.md`).

---

## Hướng dẫn chạy kiểm thử cục bộ (Local)

### 1. Tier 1 — Pure Unit Tests & JaCoCo Coverage
```bash
# Linux/macOS
./mvnw -B test -Dtest="*UnitTest,ProductPriceUtilsTest,DataUtilsTest" -DfailIfNoTests=false

# Windows PowerShell
.\mvnw.cmd -B test "-Dtest=*UnitTest,ProductPriceUtilsTest,DataUtilsTest" -DfailIfNoTests=false
```
- Xem báo cáo JaCoCo HTML tại: `sm-core/target/site/jacoco/index.html` và `sm-shop/target/site/jacoco/index.html`.

### 2. Tier 2 — Integration Tests (`sm-core` JPA + H2 In-Memory)
```bash
./mvnw -B test -pl sm-core -am -Dgroups=integration -DfailIfNoTests=false
```

### 3. Khởi động hạ tầng MySQL 8 + Backend (cho Tier 3 & Tier 4)
```bash
# 1. Tạo file biến môi trường và khởi động MySQL 8
cp .env.example .env
docker compose up -d

# 2. Build 1 lần duy nhất
./mvnw -B -DskipTests package -pl sm-shop -am

# 3. Khởi chạy Shopizer backend bằng runtime profile mysql
java -Dspring.profiles.active=mysql \
  -Ddb.jdbcUrl="jdbc:mysql://127.0.0.1:3306/SALESMANAGER?useSSL=false&allowPublicKeyRetrieval=true&autoReconnect=true&serverTimezone=UTC&useUnicode=true&characterEncoding=UTF-8" \
  -Ddb.user=root -Ddb.password="<YOUR_PASSWORD>" \
  -jar sm-shop/target/shopizer.jar
```

### 4. Tier 3 — API Tests (RestAssured)
```bash
./mvnw -B -f api-tests/pom.xml test \
  -Dapi.baseUrl=http://localhost:8080 \
  -Dapi.user=admin@shopizer.com \
  -Dapi.password=password
```
- Báo cáo quét 309 endpoint xuất tại: `api-tests/target/api-full-sweep.csv`.

### 5. Tier 4 — E2E Tests (Playwright Java)
```bash
# 1. Khởi chạy Storefront (:3000) & Admin UI (:82)
docker run -d --name shopizer-storefront-e2e -e APP_MERCHANT=DEFAULT -e APP_BASE_URL=http://localhost:8080 -p 3000:80 shopizerecomm/shopizer-shop-reactjs:latest
docker run -d --name shopizer-admin-e2e -e APP_BASE_URL=http://localhost:8080/api -p 82:80 shopizerecomm/shopizer-admin:latest

# 2. Chạy toàn bộ 5 kịch bản E2E Playwright Java
./mvnw -B -f e2e-tests/pom.xml test \
  -De2e.storefrontUrl=http://localhost:3000 \
  -De2e.adminUrl=http://localhost:82 \
  -De2e.apiBaseUrl=http://localhost:8080 \
  -De2e.headless=true

# 3. Sinh báo cáo HTML E2E kèm ảnh chụp màn hình
python3 .github/scripts/generate-e2e-html-report.py
```
- Báo cáo HTML & ảnh chụp bằng chứng lưu tại: `e2e-tests/target/e2e-artifacts/playwright-report.html` và `e2e-tests/target/e2e-artifacts/screenshots/`.

---

# Shopizer 3 (for java 17 +) (tested with Java 11, 17)

3.2.7



[![last_version](https://img.shields.io/badge/last_version-v3.2.7-blue.svg?style=flat)](https://github.com/shopizer-ecommerce/shopizer/tree/3.2.7)
[![Official site](https://img.shields.io/website-up-down-green-red/https/shields.io.svg?label=official%20site)](http://www.shopizer.com/)
[![Docker Pulls](https://img.shields.io/docker/pulls/shopizerecomm/shopizer.svg)](https://hub.docker.com/r/shopizerecomm/shopizer)
[![stackoverflow](https://img.shields.io/badge/shopizer-stackoverflow-orange.svg?style=flat)](http://stackoverflow.com/questions/tagged/shopizer)


Java open source e-commerce software

Headless commerce and Rest api for ecommerce

- Catalog
- Shopping cart
- Checkout
- Merchant
- Order
- Customer
- User

Shopizer Headless commerce consists of the following components:


Access the headless api: http://localhost:8080/swagger-ui.html


See the demo: [**New demo on the way 2025]
-------------------
Headless demo Available soon

1.  Run from Docker images:

From the command line:

```
docker run -p 8080:8080 shopizerecomm/shopizer:latest
```
       
2. Run the administration tool

⋅⋅⋅ Requires the java backend to be running

```
docker run \
 -e "APP_BASE_URL=http://localhost:8080/api" \
 -p 82:80 shopizerecomm/shopizer-admin
```


3. Run react shop sample site

⋅⋅⋅ Requires the java backend to be running

```
docker run \
 -e "APP_MERCHANT=DEFAULT"
 -e "APP_BASE_URL=http://localhost:8080"
 -p 80:80 shopizerecomm/shopizer-shop-reactjs
```

API documentation:
-------------------


Get the source code:
-------------------
Clone the repository:
     
	 $ git clone git://github.com/shopizer-ecommerce/shopizer.git
	 

To build the application:
-------------------

1. Shopizer backend


From the command line:

	$ cd shopizer
	$ mvnw clean install
	$ cd sm-shop
	$ mvnw spring-boot:run

2. Shopizer admin

Form compiling and running Shopizer admin consult the repo README file

3. Shop sample site

Form compiling and running Shopizer admin consult the repo README file


### Access the application:
-------------------

Access the headless web application at: http://localhost:8080/swagger-ui.html


The instructions above will let you run the application with default settings and configurations.
Please read the instructions on how to connect to MySQL, configure an email server and configure other subsystems


### Documentation:
-------------------

Documentation available [<https://shopizer-ecommerce.github.io/documentation/>](http://localhost:8080/swagger-ui/index.html)

ChatOps <https://shopizer.slack.com>  - Join our Slack channel <https://communityinviter.com/apps/shopizer/shopizer>

More information is available on shopizer web site here <http://www.shopizer.com>

### Participation:
-------------------

If you have interest in giving feedback or for participating to Shopizer project in any way
Feel to use the contact form <http://www.shopizer.com/contact.html> and share your email address
so we can send an invite to our Slack channel

### How to Contribute:
-------------------
Fork the repository to your GitHub account

Clone from fork repository
-------------------

       $ git clone https://github.com/yourusername/shopizer.git

Build application according to steps provided above


Create new branch in your repository
-------------------

	   $ git checkout -b branch-name


Push your changes to Shopizer
-------------------

Please open a PR (pull request) in order to have your changes merged to the upstream


