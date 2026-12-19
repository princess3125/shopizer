package vn.doan.shopizer.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Fixture độc lập cho E2E Testing: dùng Java 11 HttpClient gọi Shopizer Admin API
 * để tạo Category & Product thật trước khi kiểm thử giao diện, và tự động dọn dẹp (LIFO) sau khi chạy.
 */
public class E2EDataFixture implements AutoCloseable {

    private static final AtomicLong SEQ = new AtomicLong(0);
    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();
    private final ObjectMapper mapper = new ObjectMapper();

    private final String apiBaseUrl;
    private final String authHeader;

    private final Deque<Long> createdProductIds = new ArrayDeque<>();
    private final Deque<Long> createdCategoryIds = new ArrayDeque<>();

    public static final class SeedCategory {
        public final Long id;
        public final String code;
        public final String name;
        public final String friendlyUrl;

        public SeedCategory(Long id, String code, String name, String friendlyUrl) {
            this.id = id;
            this.code = code;
            this.name = name;
            this.friendlyUrl = friendlyUrl;
        }
    }

    public static final class SeedProduct {
        public final Long id;
        public final String sku;
        public final String name;
        public final String friendlyUrl;
        public final BigDecimal price;
        public final Long categoryId;

        public SeedProduct(Long id, String sku, String name, String friendlyUrl, BigDecimal price, Long categoryId) {
            this.id = id;
            this.sku = sku;
            this.name = name;
            this.friendlyUrl = friendlyUrl;
            this.price = price;
            this.categoryId = categoryId;
        }
    }

    public E2EDataFixture(String apiBaseUrl, String adminUser, String adminPassword) {
        this.apiBaseUrl = apiBaseUrl.endsWith("/") ? apiBaseUrl.substring(0, apiBaseUrl.length() - 1) : apiBaseUrl;
        this.authHeader = "Bearer " + loginAdmin(adminUser, adminPassword);
    }

    private String loginAdmin(String user, String password) {
        try {
            String json = mapper.writeValueAsString(Map.of("username", user, "password", password));
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(apiBaseUrl + "/api/v1/private/login"))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new IllegalStateException("Admin login failed (" + resp.statusCode() + "): " + resp.body());
            }
            JsonNode node = mapper.readTree(resp.body());
            return node.get("token").asText();
        } catch (Exception e) {
            throw new RuntimeException("Không thể đăng nhập Admin API để seed dữ liệu E2E", e);
        }
    }

    private String suffix() {
        return Long.toString(System.currentTimeMillis(), 36) + "-" + SEQ.incrementAndGet();
    }

    public SeedCategory createCategory() {
        String s = suffix();
        String code = "E2E-CAT-" + s;
        String name = "E2E Category " + s;
        String friendlyUrl = ("e2e-cat-" + s).toLowerCase(Locale.ROOT);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("visible", true);
        body.put("featured", true);
        body.put("sortOrder", 1);
        body.put("descriptions", List.of(
            Map.of(
                "language", "en",
                "name", name,
                "friendlyUrl", friendlyUrl,
                "title", name
            ),
            Map.of(
                "language", "fr",
                "name", name,
                "friendlyUrl", friendlyUrl,
                "title", name
            )
        ));

        try {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(apiBaseUrl + "/api/v1/private/category"))
                .header("Content-Type", "application/json")
                .header("Authorization", authHeader)
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200 && resp.statusCode() != 201) {
                throw new IllegalStateException("Create category failed (" + resp.statusCode() + "): " + resp.body());
            }
            long id = mapper.readTree(resp.body()).get("id").asLong();
            createdCategoryIds.push(id);
            return new SeedCategory(id, code, name, friendlyUrl);
        } catch (Exception e) {
            throw new RuntimeException("Lỗi tạo Category seed cho E2E", e);
        }
    }

    public SeedProduct createProduct(SeedCategory cat, BigDecimal price, int stock) {
        String s = suffix();
        String sku = "E2E-SKU-" + s;
        String name = "E2E Product " + s;
        String friendlyUrl = ("e2e-product-" + s).toLowerCase(Locale.ROOT);

        Map<String, Object> priceNode = new LinkedHashMap<>();
        priceNode.put("price", price);
        priceNode.put("defaultPrice", true);

        Map<String, Object> inventoryNode = new LinkedHashMap<>();
        inventoryNode.put("sku", sku);
        inventoryNode.put("quantity", stock);
        inventoryNode.put("price", priceNode);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sku", sku);
        body.put("price", price);
        body.put("quantity", stock);
        body.put("visible", true);
        body.put("available", true);
        body.put("productShipeable", false);
        body.put("dateAvailable", LocalDate.now().minusDays(1).toString());
        body.put("sortOrder", 1);
        body.put("type", "GENERAL");
        body.put("categories", List.of(Map.of("id", cat.id, "code", cat.code)));
        body.put("descriptions", List.of(
            Map.of(
                "language", "en",
                "name", name,
                "friendlyUrl", friendlyUrl,
                "title", name,
                "description", "Automated E2E test product " + sku
            ),
            Map.of(
                "language", "fr",
                "name", name,
                "friendlyUrl", friendlyUrl,
                "title", name,
                "description", "Produit de test E2E " + sku
            )
        ));
        body.put("inventory", inventoryNode);

        try {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(apiBaseUrl + "/api/v1/private/product"))
                .header("Content-Type", "application/json")
                .header("Authorization", authHeader)
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200 && resp.statusCode() != 201) {
                throw new IllegalStateException("Create product failed (" + resp.statusCode() + "): " + resp.body());
            }
            long id = mapper.readTree(resp.body()).get("id").asLong();
            createdProductIds.push(id);
            return new SeedProduct(id, sku, name, friendlyUrl, price, cat.id);
        } catch (Exception e) {
            throw new RuntimeException("Lỗi tạo Product seed cho E2E", e);
        }
    }

    public void cleanup() {
        while (!createdProductIds.isEmpty()) {
            Long id = createdProductIds.pop();
            try {
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(apiBaseUrl + "/api/v1/private/product/" + id))
                    .header("Authorization", authHeader)
                    .timeout(Duration.ofSeconds(15))
                    .DELETE()
                    .build();
                http.send(req, HttpResponse.BodyHandlers.ofString());
            } catch (Exception ignored) {
            }
        }
        while (!createdCategoryIds.isEmpty()) {
            Long id = createdCategoryIds.pop();
            try {
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(apiBaseUrl + "/api/v1/private/category/" + id))
                    .header("Authorization", authHeader)
                    .timeout(Duration.ofSeconds(15))
                    .DELETE()
                    .build();
                http.send(req, HttpResponse.BodyHandlers.ofString());
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void close() {
        cleanup();
    }
}
