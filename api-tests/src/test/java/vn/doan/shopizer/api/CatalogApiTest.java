package vn.doan.shopizer.api;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("api")
@Tag("catalog")
class CatalogApiTest extends ApiBase {

    @Test
    @Tag("AT-CAT-01")
    @DisplayName("AT-CAT-01: Tạo danh mục thật qua CatalogFixture và xác minh dữ liệu trả về từ GET /api/v1/category")
    void categoryList_withSeededData_returnsCreatedCategoryDetails() {
        CatalogFixture fixture = new CatalogFixture(adminToken());
        try {
            var cat = fixture.createCategory();

            Response r = given().when().get("/api/v1/category");
            System.out.println(">>> category: status=" + r.statusCode() + " body=" + preview(r.asString()));

            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(r.contentType()).contains("application/json");
            assertThat(r.jsonPath().getInt("recordsTotal")).isGreaterThanOrEqualTo(1);

            List<Map<String, Object>> categories = r.jsonPath().getList("categories");
            assertThat(categories).isNotNull().isNotEmpty();

            Map<String, Object> matched = categories.stream()
                .filter(c -> cat.code.equals(c.get("code")))
                .findFirst()
                .orElse(null);

            assertThat(matched)
                .as("Danh mục vừa tạo với code '%s' phải xuất hiện trong danh sách GET /api/v1/category", cat.code)
                .isNotNull();
            assertThat(((Number) matched.get("id")).longValue()).isEqualTo(cat.id);
            @SuppressWarnings("unchecked")
            Map<String, Object> desc = (Map<String, Object>) matched.get("description");
            assertThat(desc).isNotNull();
            assertThat(String.valueOf(desc.get("name"))).startsWith("Autotest Category");
        } finally {
            fixture.cleanup();
            assertThat(fixture.leftovers()).isEmpty();
        }
    }

    @Test
    @Tag("AT-PRD-01")
    @DisplayName("AT-PRD-01: Tạo sản phẩm thật qua CatalogFixture và xác minh SKU, tên, giá, danh mục từ GET /api/v1/products")
    void productList_withSeededData_returnsCreatedProductDetails() {
        CatalogFixture fixture = new CatalogFixture(adminToken());
        try {
            var cat = fixture.createCategory();
            BigDecimal expectedPrice = BigDecimal.valueOf(49.99);
            var prod = fixture.createProduct(cat.id, cat.code, expectedPrice, 12);

            Response r = given().when().get("/api/v1/products");
            System.out.println(">>> products: status=" + r.statusCode() + " body=" + preview(r.asString()));

            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(r.contentType()).contains("application/json");
            assertThat(r.jsonPath().getInt("recordsTotal")).isGreaterThanOrEqualTo(1);

            List<Map<String, Object>> products = r.jsonPath().getList("products");
            assertThat(products).isNotNull().isNotEmpty();

            Map<String, Object> matched = products.stream()
                .filter(p -> prod.sku.equals(p.get("sku")))
                .findFirst()
                .orElse(null);

            assertThat(matched)
                .as("Sản phẩm vừa tạo với SKU '%s' phải xuất hiện trong GET /api/v1/products", prod.sku)
                .isNotNull();
            assertThat(((Number) matched.get("id")).longValue()).isEqualTo(prod.id);
            assertThat(String.valueOf(matched.get("sku"))).isEqualTo(prod.sku);

            // Kiểm tra tên sản phẩm (description.name)
            @SuppressWarnings("unchecked")
            Map<String, Object> desc = (Map<String, Object>) matched.get("description");
            assertThat(desc).isNotNull();
            assertThat(String.valueOf(desc.get("name"))).startsWith("Autotest Product");

            // Kiểm tra giá sản phẩm (price / originalPrice)
            Object priceObj = matched.get("price");
            assertThat(priceObj).as("Giá sản phẩm không được null").isNotNull();
            assertThat(String.valueOf(priceObj)).contains("49.99");

            // Kiểm tra quan hệ danh mục qua lọc sản phẩm theo category: GET /api/v1/products?category={catId}
            Response byCatResp = given().queryParam("category", cat.id).when().get("/api/v1/products");
            assertThat(byCatResp.statusCode()).isEqualTo(200);
            List<String> skusInCat = byCatResp.jsonPath().getList("products.sku");
            assertThat(skusInCat)
                .as("Sản phẩm '%s' phải xuất hiện khi lọc theo danh mục id=%d (code=%s)", prod.sku, cat.id, cat.code)
                .contains(prod.sku);
        } finally {
            fixture.cleanup();
            assertThat(fixture.leftovers()).isEmpty();
        }
    }
}
