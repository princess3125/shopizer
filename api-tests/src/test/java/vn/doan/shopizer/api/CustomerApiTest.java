package vn.doan.shopizer.api;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * API Testing cho nghiệp vụ Customer (AuthenticateCustomerApi & CustomerApi):
 * Đăng ký, đăng nhập, lấy token, xem hồ sơ cá nhân, phân quyền Customer/Admin và truy cập trái phép.
 */
@Tag("api")
@Tag("customer")
class CustomerApiTest extends ApiBase {

    private static final String REGISTER_PATH = "/api/v1/customer/register";
    private static final String LOGIN_PATH = "/api/v1/customer/login";
    private static final String PROFILE_PATH = "/api/v1/auth/customer/profile";
    private static final String DELETE_CUSTOMER_PATH = "/api/v1/private/customer/";

    private final List<Long> createdCustomerIds = new ArrayList<>();

    @AfterEach
    void cleanupCustomers() {
        String bearer = "Bearer " + adminToken();
        for (Long id : createdCustomerIds) {
            try {
                given()
                    .header("Authorization", bearer)
                .when()
                    .delete(DELETE_CUSTOMER_PATH + id);
            } catch (Exception e) {
                System.err.println(">>> [WARNING] Cleanup customer " + id + " failed: " + e.getMessage());
            }
        }
        createdCustomerIds.clear();
    }

    private String uniqueEmail(String prefix) {
        return "autotest." + prefix + "." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    private Map<String, Object> buildRegisterPayload(String email, String password) {
        Map<String, Object> billing = new LinkedHashMap<>();
        billing.put("firstName", "Auto");
        billing.put("lastName", "Customer");
        billing.put("country", "CA");
        billing.put("zone", "QC");
        billing.put("city", "Montreal");
        billing.put("address", "100 Main St");
        billing.put("postalCode", "H2H2H2");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("emailAddress", email);
        body.put("userName", email);
        body.put("password", password);
        body.put("gender", "M");
        body.put("language", "en");
        body.put("storeCode", "DEFAULT");
        body.put("billing", billing);
        return body;
    }

    private Response registerCustomer(String email, String password) {
        Response r = given()
            .contentType(ContentType.JSON)
            .body(buildRegisterPayload(email, password))
        .when()
            .post(REGISTER_PATH);
        if (r.statusCode() == 200 || r.statusCode() == 201) {
            try {
                Long id = r.jsonPath().getLong("id");
                if (id != null && id > 0) {
                    createdCustomerIds.add(id);
                }
            } catch (Exception ignored) {
            }
        }
        return r;
    }

    @Test
    @Tag("AT-CUS-01")
    @DisplayName("AT-CUS-01: Đăng ký Customer hợp lệ trả về ID và JWT token")
    void register_validCustomer_returns200AndToken() {
        String email = uniqueEmail("cus01");
        Response r = registerCustomer(email, "ClearPass123!");

        System.out.println(">>> AT-CUS-01 status=" + r.statusCode() + " body=" + preview(r.asString()));
        assertThat(r.statusCode()).isIn(200, 201);
        assertThat(r.jsonPath().getLong("id")).isGreaterThan(0L);
        assertThat(r.jsonPath().getString("token")).isNotBlank();
    }

    @Test
    @Tag("AT-CUS-02")
    @Tag("negative")
    @DisplayName("AT-CUS-02: Đăng ký email đã tồn tại bị từ chối")
    void register_duplicateEmail_isRejected() {
        String email = uniqueEmail("cus02");
        Response first = registerCustomer(email, "ClearPass123!");
        assertThat(first.statusCode()).isIn(200, 201);

        Response second = registerCustomer(email, "ClearPass123!");
        System.out.println(">>> AT-CUS-02 duplicate status=" + second.statusCode() + " body=" + preview(second.asString()));

        assertThat(second.statusCode())
            .as("Đăng ký trùng email phải bị từ chối (>= 400). Lưu ý: Shopizer 3.2.5 trả 500 thay vì 409.")
            .isGreaterThanOrEqualTo(400);
        assertThat(second.asString())
            .as("Phản hồi đăng ký trùng email không được cấp JWT token")
            .doesNotContain("token");
    }

    @Test
    @Tag("AT-CUS-03")
    @DisplayName("AT-CUS-03: Đăng nhập Customer hợp lệ trả về 200 và JWT token")
    void login_validCustomer_returns200AndToken() {
        String email = uniqueEmail("cus03");
        String password = "ClearPass123!";
        assertThat(registerCustomer(email, password).statusCode()).isIn(200, 201);

        Response loginResp = given()
            .contentType(ContentType.JSON)
            .body(Map.of("username", email, "password", password))
        .when()
            .post(LOGIN_PATH);

        System.out.println(">>> AT-CUS-03 login status=" + loginResp.statusCode() + " body=" + preview(loginResp.asString()));
        assertThat(loginResp.statusCode()).isEqualTo(200);
        assertThat(loginResp.jsonPath().getLong("id")).isGreaterThan(0L);
        assertThat(loginResp.jsonPath().getString("token")).isNotBlank();
    }

    @Test
    @Tag("AT-CUS-04")
    @Tag("negative")
    @DisplayName("AT-CUS-04: Đăng nhập Customer sai mật khẩu bị từ chối 401")
    void login_wrongPassword_isRejected401() {
        String email = uniqueEmail("cus04");
        assertThat(registerCustomer(email, "ClearPass123!").statusCode()).isIn(200, 201);

        Response loginResp = given()
            .contentType(ContentType.JSON)
            .body(Map.of("username", email, "password", "WrongPassword!"))
        .when()
            .post(LOGIN_PATH);

        System.out.println(">>> AT-CUS-04 wrong pass status=" + loginResp.statusCode() + " body=" + preview(loginResp.asString()));
        assertThat(loginResp.statusCode()).isEqualTo(401);
        assertThat(loginResp.asString()).doesNotContain("token");
    }

    @Test
    @Tag("AT-CUS-05")
    @DisplayName("AT-CUS-05: Customer xem hồ sơ cá nhân bằng Customer token hợp lệ")
    void getProfile_withCustomerToken_returnsCustomerDetails() {
        String email = uniqueEmail("cus05");
        Response reg = registerCustomer(email, "ClearPass123!");
        assertThat(reg.statusCode()).isIn(200, 201);
        String customerToken = reg.jsonPath().getString("token");

        Response profileResp = given()
            .header("Authorization", "Bearer " + customerToken)
        .when()
            .get(PROFILE_PATH);

        System.out.println(">>> AT-CUS-05 profile status=" + profileResp.statusCode() + " body=" + preview(profileResp.asString()));
        assertThat(profileResp.statusCode()).isEqualTo(200);
        assertThat(profileResp.jsonPath().getString("emailAddress")).isEqualTo(email);
        assertThat(profileResp.jsonPath().getString("billing.firstName")).isEqualTo("Auto");
        assertThat(profileResp.jsonPath().getString("billing.lastName")).isEqualTo("Customer");
    }

    @Test
    @Tag("AT-CUS-06")
    @Tag("negative")
    @DisplayName("AT-CUS-06: Truy cập API hồ sơ Customer không có token bị từ chối 401")
    void getProfile_withoutToken_returns401() {
        Response r = given().when().get(PROFILE_PATH);
        System.out.println(">>> AT-CUS-06 no token status=" + r.statusCode() + " body=" + preview(r.asString()));
        assertThat(r.statusCode()).isEqualTo(401);
    }

    @Test
    @Tag("AT-CUS-07")
    @Tag("negative")
    @DisplayName("AT-CUS-07: Dùng Admin token truy cập Customer API (/api/v1/auth/customer/profile) bị từ chối 401")
    void getProfile_withAdminToken_isRejected401() {
        Response r = given()
            .header("Authorization", "Bearer " + adminToken())
        .when()
            .get(PROFILE_PATH);

        System.out.println(">>> AT-CUS-07 admin token on customer API status=" + r.statusCode() + " body=" + preview(r.asString()));
        assertThat(r.statusCode())
            .as("Admin token không được phép truy cập endpoint dành riêng cho Customer (/api/v1/auth/customer/*)")
            .isIn(401, 403);
    }
}
