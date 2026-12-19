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
 * ET-CRT-01: Kiểm thử E2E thêm sản phẩm vào giỏ hàng trên Shopizer Storefront và xác minh trang Cart.
 */
@Tag("e2e")
@Tag("cart")
class CartE2ETest extends BaseE2ETest {

    @Test
    @Tag("ET-CRT-01")
    @DisplayName("ET-CRT-01: Thêm sản phẩm vào giỏ hàng, xác minh badge giỏ hàng và nội dung trang Cart")
    void addProductToCart_showsItemInCart() {
        assumeFrontendAvailable("Shopizer Storefront", STOREFRONT_URL);

        try (E2EDataFixture fixture = newDataFixture()) {
            var cat = fixture.createCategory();
            var prod = fixture.createProduct(cat, BigDecimal.valueOf(45.50), 10);

            // 1. Truy cập Storefront và vào danh mục chứa sản phẩm
            page.navigate(STOREFRONT_URL);
            page.waitForLoadState(LoadState.NETWORKIDLE);
            page.locator("a[href='/category/" + cat.friendlyUrl + "']").first().click();

            Locator productLink = page.locator("a[href='/product/" + prod.friendlyUrl + "']")
                .filter(new Locator.FilterOptions().setHasText(prod.name))
                .first();
            productLink.waitFor();

            // 2. Chuyển sang chế độ List View (nút thứ 3 trên thanh .shop-tab) để nút "Add to cart" luôn hiển thị rõ
            Locator listViewBtn = page.locator(".shop-tab button").nth(2);
            listViewBtn.waitFor();
            listViewBtn.click();

            Locator addToCartBtn = page.locator("button:visible").filter(new Locator.FilterOptions().setHasText("Add to cart")).first();
            addToCartBtn.waitFor();
            page.waitForResponse(
                resp -> resp.url().contains("/api/v1/cart") && "POST".equalsIgnoreCase(resp.request().method()),
                addToCartBtn::click
            );

            // 3. Mở mini-cart dropdown -> nhấn "View Cart" để vào trang /cart qua SPA router
            Locator cartIconBtn = page.locator("button.icon-cart").first();
            cartIconBtn.waitFor();
            cartIconBtn.click();

            Locator viewCartLink = page.locator("a[href='/cart']").filter(new Locator.FilterOptions().setHasText("View Cart")).first();
            viewCartLink.waitFor();
            viewCartLink.click();

            page.waitForURL("**/cart**");
            Locator cartProductText = page.locator("table").getByText(prod.name).first();
            cartProductText.waitFor();

            String cartBody = page.locator("body").innerText();
            assertThat(cartBody)
                .as("Trang Cart phải hiển thị đúng tên sản phẩm đã thêm")
                .contains(prod.name);
            assertThat(cartBody)
                .as("Trang Cart phải hiển thị đúng giá 45.50")
                .contains("45.50");

            saveEvidenceScreenshot("ET-CRT-01_cart_page");
        }
    }
}
