package vn.doan.shopizer.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.LoadState;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * ET-ORD-01: Kiểm thử E2E luồng từ chọn sản phẩm -> thêm vào giỏ hàng -> chuyển sang trang Checkout
 * và xác minh tóm tắt đơn hàng + biểu mẫu thông tin khách hàng.
 */
@Tag("e2e")
@Tag("checkout")
class CheckoutE2ETest extends BaseE2ETest {

    @Test
    @Tag("ET-ORD-01")
    @DisplayName("ET-ORD-01: Thêm sản phẩm vào giỏ, chuyển tới trang Checkout và xác minh tóm tắt đơn hàng")
    void checkoutFlow_displaysOrderSummaryAndBillingForm() {
        assumeFrontendAvailable("Shopizer Storefront", STOREFRONT_URL);

        try (E2EDataFixture fixture = newDataFixture()) {
            var cat = fixture.createCategory();
            var prod = fixture.createProduct(cat, BigDecimal.valueOf(55.00), 10);

            // 1. Truy cập Storefront -> vào danh mục -> thêm sản phẩm vào giỏ
            page.navigate(STOREFRONT_URL);
            page.waitForLoadState(LoadState.NETWORKIDLE);
            page.locator("a[href='/category/" + cat.friendlyUrl + "']").first().click();

            page.locator("a[href='/product/" + prod.friendlyUrl + "']")
                .filter(new Locator.FilterOptions().setHasText(prod.name))
                .first().waitFor();

            // Chuyển sang List View để nút "Add to cart" hiển thị trực tiếp
            Locator listViewBtn = page.locator(".shop-tab button").nth(2);
            listViewBtn.waitFor();
            listViewBtn.click();

            Locator addToCartBtn = page.locator("button:visible").filter(new Locator.FilterOptions().setHasText("Add to cart")).first();
            addToCartBtn.waitFor();
            page.waitForResponse(
                resp -> resp.url().contains("/api/v1/cart") && "POST".equalsIgnoreCase(resp.request().method()),
                addToCartBtn::click
            );

            // 2. Mở mini-cart và chuyển sang trang Checkout
            page.locator("button.icon-cart").first().click();
            Locator checkoutLink = page.locator("a[href='/checkout']").first();
            checkoutLink.waitFor();
            checkoutLink.click();

            page.waitForURL("**/checkout**");
            page.getByText(prod.name).first().waitFor();

            // 3. Xác minh trang Checkout hiển thị đúng sản phẩm, tổng tiền và các ô nhập thông tin đặt hàng
            String checkoutBody = page.locator("body").innerText();
            assertThat(page.url()).contains("/checkout");
            assertThat(checkoutBody)
                .as("Trang Checkout phải hiển thị tên sản phẩm trong tóm tắt đơn hàng")
                .contains(prod.name);
            assertThat(checkoutBody)
                .as("Trang Checkout phải hiển thị giá 55.00")
                .contains("55.00");
            assertThat(page.locator("input").count())
                .as("Trang Checkout phải có form nhập thông tin thanh toán/giao hàng")
                .isGreaterThan(0);

            saveEvidenceScreenshot("ET-ORD-01_checkout_page");
        }
    }
}
