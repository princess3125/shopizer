package vn.doan.shopizer.api;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * API Testing cho luồng đặt hàng (Checkout): POST /api/v1/cart/{code}/checkout.
 * Kiểm chứng AT-ORD-01 -> AT-ORD-04 và điểm quan sát lỗi P-08 (giỏ hàng số lượng âm).
 */
@Tag("api")
@Tag("order")
class OrderCheckoutApiTest extends ApiBase {

    @BeforeAll
    static void ensureMoneyOrderPaymentModuleConfigured() {
        Map<String, Object> paymentConfig = new LinkedHashMap<>();
        paymentConfig.put("code", "moneyorder");
        paymentConfig.put("active", true);
        paymentConfig.put("defaultSelected", true);
        paymentConfig.put("integrationKeys", Map.of("address", "123 Autotest Street, Montreal, QC"));

        Response r = given()
            .contentType(ContentType.JSON)
            .header("Authorization", "Bearer " + adminToken())
            .body(paymentConfig)
        .when()
            .post("/api/v1/private/modules/payment");

        System.out.println(">>> Configure moneyorder payment module: status=" + r.statusCode());
        assertThat(r.statusCode())
            .as("Cấu hình module thanh toán moneyorder phải thành công (200/201)")
            .isIn(200, 201);
    }

    private Response postCart(String sku, int quantity) {
        return given()
            .contentType(ContentType.JSON)
            .body(Map.of("product", sku, "quantity", quantity))
        .when()
            .post("/api/v1/cart");
    }

    private Map<String, Object> buildAnonymousOrderPayload(String email, BigDecimal amount) {
        Map<String, Object> billing = new LinkedHashMap<>();
        billing.put("firstName", "Auto");
        billing.put("lastName", "Tester");
        billing.put("address", "123 Test Street");
        billing.put("city", "Montreal");
        billing.put("postalCode", "H2H2H2");
        billing.put("country", "CA");
        billing.put("zone", "QC");
        billing.put("phone", "5145551234");
        billing.put("billingAddress", true);

        Map<String, Object> customer = new LinkedHashMap<>();
        customer.put("emailAddress", email);
        customer.put("language", "en");
        customer.put("billing", billing);
        customer.put("delivery", billing);

        Map<String, Object> payment = new LinkedHashMap<>();
        payment.put("paymentType", "MONEYORDER");
        payment.put("transactionType", "INIT");
        payment.put("paymentModule", "moneyorder");
        payment.put("amount", amount.toPlainString());

        Map<String, Object> order = new LinkedHashMap<>();
        order.put("currency", "CAD");
        order.put("customerAgreement", true);
        order.put("customer", customer);
        order.put("payment", payment);
        return order;
    }

    private Response postCheckout(String cartCode, Map<String, Object> orderPayload) {
        return given()
            .contentType(ContentType.JSON)
            .body(orderPayload)
        .when()
            .post("/api/v1/cart/" + cartCode + "/checkout");
    }

    @Test
    @Tag("AT-ORD-01")
    @Tag("known-issue")
    @Disabled("Known bug Shopizer 3.2.5: Unable to find Product with id 1 (OrderServiceImpl:197)")
    @DisplayName("AT-ORD-01: Checkout giỏ hàng hợp lệ trả về mã đơn hàng và thông tin xác nhận")
    void checkout_validCart_createsOrderSuccessfully() {
        CatalogFixture fixture = new CatalogFixture(adminToken());
        try {
            var cat = fixture.createCategory();
            var prod = fixture.createProduct(cat.id, cat.code, BigDecimal.valueOf(30.00), 10);

            Response cartResp = postCart(prod.sku, 2);
            assertThat(cartResp.statusCode()).isEqualTo(201);
            String cartCode = cartResp.jsonPath().getString("code");
            assertThat(cartCode).isNotBlank();
            fixture.registerCartItem(cartCode, prod.sku);

            String uniqueEmail = "autotest.ord1." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
            Response checkoutResp = postCheckout(cartCode, buildAnonymousOrderPayload(uniqueEmail, BigDecimal.valueOf(60.00)));

            System.out.println(">>> AT-ORD-01 status=" + checkoutResp.statusCode()
                + " body=" + preview(checkoutResp.asString()));

            assertThat(checkoutResp.statusCode())
                .as("Checkout giỏ hàng hợp lệ phải trả về HTTP 200. Body: %s", preview(checkoutResp.asString()))
                .isEqualTo(200);

            Long orderId = checkoutResp.jsonPath().getLong("id");
            assertThat(orderId)
                .as("Response checkout phải có mã đơn hàng (id > 0)")
                .isNotNull()
                .isGreaterThan(0L);
        } finally {
            fixture.cleanup();
        }
    }

    @Test
    @Tag("AT-ORD-02")
    @Tag("negative")
    @DisplayName("AT-ORD-02: Checkout giỏ hàng rỗng (đã xóa hết sản phẩm) phải bị từ chối")
    void checkout_emptyCart_isRejected() {
        CatalogFixture fixture = new CatalogFixture(adminToken());
        try {
            var cat = fixture.createCategory();
            var prod = fixture.createProduct(cat.id, cat.code, BigDecimal.valueOf(20.00), 10);

            // Tạo giỏ hàng có 1 sản phẩm rồi xóa sản phẩm đó để có giỏ rỗng
            Response cartResp = postCart(prod.sku, 1);
            assertThat(cartResp.statusCode()).isEqualTo(201);
            String cartCode = cartResp.jsonPath().getString("code");
            assertThat(cartCode).isNotBlank();

            Response delResp = given().when().delete("/api/v1/cart/" + cartCode + "/product/" + prod.sku);
            assertThat(delResp.statusCode()).isIn(200, 204);

            String uniqueEmail = "autotest.ord2." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
            Response checkoutResp = postCheckout(cartCode, buildAnonymousOrderPayload(uniqueEmail, BigDecimal.ZERO));

            System.out.println(">>> AT-ORD-02 status=" + checkoutResp.statusCode()
                + " body=" + preview(checkoutResp.asString()));

            assertThat(checkoutResp.statusCode())
                .as("Checkout giỏ hàng rỗng phải bị từ chối (không được trả 2xx). Body: %s", preview(checkoutResp.asString()))
                .isGreaterThanOrEqualTo(400);
        } finally {
            fixture.cleanup();
        }
    }

    @Test
    @Tag("AT-ORD-03")
    @Tag("negative")
    @Tag("P-08")
    @DisplayName("AT-ORD-03: Checkout giỏ hàng có số lượng âm không được phép đặt hàng (Kiểm chứng lỗi P-08)")
    void checkout_negativeQuantityCart_mustBeRejected() {
        CatalogFixture fixture = new CatalogFixture(adminToken());
        try {
            var cat = fixture.createCategory();
            var prod = fixture.createProduct(cat.id, cat.code, BigDecimal.valueOf(25.00), 10);

            // Tạo giỏ hàng với số lượng âm (-1) — Shopizer hiện chấp nhận ở bước tạo giỏ (P-08)
            Response cartResp = postCart(prod.sku, -1);
            assertThat(cartResp.statusCode()).isEqualTo(201);
            String cartCode = cartResp.jsonPath().getString("code");
            assertThat(cartCode).isNotBlank();
            fixture.registerCartItem(cartCode, prod.sku);

            String uniqueEmail = "autotest.ord3." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
            // Truyền chuỗi amount hợp lệ để kiểm chứng thực sự logic từ chối giỏ hàng SL âm (không bị chặn sớm bởi lỗi parse số âm)
            Response checkoutResp = postCheckout(cartCode, buildAnonymousOrderPayload(uniqueEmail, BigDecimal.valueOf(25.00)));

            System.out.println(">>> AT-ORD-03 (P-08) status=" + checkoutResp.statusCode()
                + " body=" + preview(checkoutResp.asString()));

            // Không sửa expected result để biến lỗi thật thành PASS:
            // Nghiệp vụ đúng bắt buộc từ chối đơn hàng có số lượng âm (>= 400).
            assertThat(checkoutResp.statusCode())
                .as("BUG P-08: Hệ thống không được phép checkout thành công cho giỏ hàng có số lượng âm (-1)! Body: %s",
                    preview(checkoutResp.asString()))
                .isGreaterThanOrEqualTo(400);
        } finally {
            fixture.cleanup();
        }
    }

    @Test
    @Tag("AT-ORD-04")
    @Tag("negative")
    @DisplayName("AT-ORD-04: Checkout với cart code không tồn tại phải trả về lỗi phù hợp")
    void checkout_nonExistentCartCode_returnsError() {
        String fakeCartCode = "AUTOTEST-NONEXISTENT-CART-" + UUID.randomUUID().toString().substring(0, 8);
        String uniqueEmail = "autotest.ord4." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";

        Response checkoutResp = postCheckout(fakeCartCode, buildAnonymousOrderPayload(uniqueEmail, BigDecimal.valueOf(10.00)));

        System.out.println(">>> AT-ORD-04 status=" + checkoutResp.statusCode()
            + " body=" + preview(checkoutResp.asString()));

        assertThat(checkoutResp.statusCode())
            .as("Checkout với cart code không tồn tại phải trả lỗi (>= 400). Body: %s", preview(checkoutResp.asString()))
            .isGreaterThanOrEqualTo(400);
        assertThat(checkoutResp.asString())
            .as("Phản hồi phải chứa thông báo lỗi checkout và không chứa mã đơn hàng")
            .contains("Error during checkout");
    }
}
