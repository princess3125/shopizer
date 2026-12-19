package vn.doan.shopizer.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.LoadState;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * ET-PRD-01: Kiểm thử E2E xem danh sách danh mục, sản phẩm và mở chi tiết sản phẩm trên Shopizer Storefront.
 * Dữ liệu được seed độc lập qua Admin API (E2EDataFixture) và tự động dọn dẹp sau khi chạy.
 */
@Tag("e2e")
@Tag("product")
class ProductE2ETest extends BaseE2ETest {

    @Test
    @Tag("ET-PRD-01")
    @DisplayName("ET-PRD-01: Truy cập Storefront, mở danh mục, kiểm tra tên & giá và mở chi tiết sản phẩm")
    void viewProductDetail_displaysNameAndPrice() {
        assumeFrontendAvailable("Shopizer Storefront", STOREFRONT_URL);

        try (E2EDataFixture fixture = newDataFixture()) {
            var cat = fixture.createCategory();
            var prod = fixture.createProduct(cat, BigDecimal.valueOf(39.99), 15);

            // 1. Truy cập trang chủ Storefront và chờ danh mục mới xuất hiện
            page.navigate(STOREFRONT_URL);
            page.waitForLoadState(LoadState.NETWORKIDLE);
            Locator catLink = page.locator("a[href='/category/" + cat.friendlyUrl + "']").first();
            catLink.waitFor();
            assertThat(page.title()).isEqualTo("Shopizer");

            // 2. Điều hướng vào danh mục và xác minh tên + giá sản phẩm hiển thị đúng
            catLink.click();
            Locator productLink = page.locator("a[href='/product/" + prod.friendlyUrl + "']")
                .filter(new Locator.FilterOptions().setHasText(prod.name))
                .first();
            productLink.waitFor();

            String categoryBody = page.locator("body").innerText();
            assertThat(categoryBody)
                .as("Trang danh mục phải hiển thị đúng tên sản phẩm đã seed")
                .contains(prod.name);
            assertThat(categoryBody)
                .as("Trang danh mục phải hiển thị đúng giá sản phẩm 39.99")
                .contains("39.99");

            saveEvidenceScreenshot("ET-PRD-01_category_product");

            // 3. Mở trang chi tiết sản phẩm qua SPA router
            productLink.click();
            page.waitForURL("**/product/" + prod.friendlyUrl + "**");
            assertThat(page.url()).contains("/product/" + prod.friendlyUrl);
            saveEvidenceScreenshot("ET-PRD-01_product_detail");
        }
    }
}
