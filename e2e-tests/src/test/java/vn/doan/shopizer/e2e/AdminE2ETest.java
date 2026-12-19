package vn.doan.shopizer.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.LoadState;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * ET-ADM-01 & ET-ADM-02: Kiểm thử E2E trang quản trị Shopizer Admin UI (http://localhost:82).
 * Các selector dựa trên DOM thực tế: input[name='username'], input[name='password'], button[type='submit'].
 */
@Tag("e2e")
@Tag("admin")
class AdminE2ETest extends BaseE2ETest {

    private void loginAsAdmin() {
        page.navigate(ADMIN_URL);
        page.waitForLoadState(LoadState.NETWORKIDLE);

        Locator userInput = page.locator("input[name='username']");
        Locator passInput = page.locator("input[name='password']");
        Locator submitBtn = page.locator("button[type='submit']");

        userInput.waitFor();
        userInput.fill(ADMIN_USER);
        passInput.fill(ADMIN_PASSWORD);
        submitBtn.click();

        page.waitForURL("**/pages/home**");
    }

    @Test
    @Tag("ET-ADM-01")
    @DisplayName("ET-ADM-01: Admin đăng nhập hợp lệ và chuyển tới Dashboard (#/pages/home)")
    void adminLogin_withValidCredentials_navigatesToDashboard() {
        assumeFrontendAvailable("Shopizer Admin UI", ADMIN_URL);

        loginAsAdmin();

        assertThat(page.title()).containsIgnoringCase("Shopizer");
        assertThat(page.url()).contains("#/pages/home");
        Locator adminUserText = page.getByText("Administrator User").first();
        adminUserText.waitFor();
        assertThat(adminUserText.isVisible()).isTrue();

        saveEvidenceScreenshot("ET-ADM-01_admin_dashboard");
    }

    @Test
    @Tag("ET-ADM-02")
    @DisplayName("ET-ADM-02: Admin đăng nhập, mở trang quản lý sản phẩm và xác minh sản phẩm đã seed hiển thị đúng")
    void adminProductManagement_listsSeededProduct() {
        assumeFrontendAvailable("Shopizer Admin UI", ADMIN_URL);

        try (E2EDataFixture fixture = newDataFixture()) {
            var cat = fixture.createCategory();
            var prod = fixture.createProduct(cat, BigDecimal.valueOf(69.99), 25);

            loginAsAdmin();

            // Mở trang danh sách sản phẩm trong Admin
            page.navigate(ADMIN_URL + "/#/pages/catalogue/products/products-list");
            Locator skuCell = page.getByText(prod.sku).first();
            skuCell.waitFor();

            String pageText = page.locator("body").innerText();
            assertThat(pageText)
                .as("Danh sách sản phẩm Admin phải hiển thị đúng SKU đã tạo")
                .contains(prod.sku);
            assertThat(pageText)
                .as("Danh sách sản phẩm Admin phải hiển thị đúng tên sản phẩm")
                .contains(prod.name);
            assertThat(pageText)
                .as("Danh sách sản phẩm Admin phải hiển thị đúng giá 69.99")
                .contains("69.99");

            saveEvidenceScreenshot("ET-ADM-02_admin_products");
        }
    }
}
