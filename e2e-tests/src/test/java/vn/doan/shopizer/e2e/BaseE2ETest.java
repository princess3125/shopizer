package vn.doan.shopizer.e2e;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Tracing;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestWatcher;

/**
 * Lớp nền cho E2E Testing sử dụng Playwright Java + JUnit 5.
 * Quản lý vòng đời Playwright, Browser (dùng chung theo class), BrowserContext, Page,
 * và tự động lưu Screenshot + Playwright Trace khi test thất bại (trước khi đóng context).
 */
public abstract class BaseE2ETest {

    protected static final String STOREFRONT_URL = resolveProp("e2e.storefrontUrl", "http://localhost:3000");
    protected static final String ADMIN_URL = resolveProp("e2e.adminUrl", "http://localhost:82");
    protected static final String API_BASE_URL = resolveProp("e2e.apiBaseUrl", "http://localhost:8080");
    protected static final boolean HEADLESS = Boolean.parseBoolean(resolveProp("e2e.headless", "true"));
    protected static final String ADMIN_USER = resolveProp("e2e.adminUser", "admin@shopizer.com");
    protected static final String ADMIN_PASSWORD = resolveProp("e2e.adminPassword", "password");

    protected static final Path ARTIFACTS_DIR = Paths.get("target", "e2e-artifacts");

    protected static Playwright playwright;
    protected static Browser browser;

    protected BrowserContext context;
    protected Page page;

    @RegisterExtension
    final TestWatcher lifecycleWatcher = new TestWatcher() {
        @Override
        public void testFailed(ExtensionContext ctx, Throwable cause) {
            captureFailureArtifacts(ctx.getRequiredTestClass().getSimpleName() + "_" + ctx.getRequiredTestMethod().getName());
            closeContextSafely(false);
        }

        @Override
        public void testSuccessful(ExtensionContext ctx) {
            closeContextSafely(true);
        }

        @Override
        public void testAborted(ExtensionContext ctx, Throwable cause) {
            closeContextSafely(true);
        }

        @Override
        public void testDisabled(ExtensionContext ctx, Optional<String> reason) {
            closeContextSafely(true);
        }
    };

    private static String resolveProp(String key, String defaultVal) {
        String val = System.getProperty(key);
        return (val == null || val.isBlank()) ? defaultVal : val.trim();
    }

    protected static boolean isUrlReachable(String rawUrl) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(rawUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(2000);
            conn.setReadTimeout(2000);
            int code = conn.getResponseCode();
            return code >= 200 && code < 500;
        } catch (Exception e) {
            return false;
        }
    }

    protected static void assumeFrontendAvailable(String name, String url) {
        Assumptions.assumeTrue(
            isUrlReachable(url),
            String.format(
                "BLOCKER: Không phát hiện frontend thực tế '%s' tại %s. "
                    + "Hãy khởi chạy Shopizer Storefront (shopizerecomm/shopizer-shop-reactjs) "
                    + "hoặc Admin UI (shopizerecomm/shopizer-admin) trước khi chạy E2E.",
                name, url
            )
        );
    }

    protected static E2EDataFixture newDataFixture() {
        return new E2EDataFixture(API_BASE_URL, ADMIN_USER, ADMIN_PASSWORD);
    }

    @BeforeAll
    static void launchBrowser() {
        if (isUrlReachable(STOREFRONT_URL) || isUrlReachable(ADMIN_URL)) {
            playwright = Playwright.create();
            browser = playwright.chromium().launch(
                new BrowserType.LaunchOptions().setHeadless(HEADLESS)
            );
        }
    }

    @AfterAll
    static void closeBrowser() {
        if (browser != null) {
            browser.close();
            browser = null;
        }
        if (playwright != null) {
            playwright.close();
            playwright = null;
        }
    }

    @BeforeEach
    void createContextAndPage(TestInfo testInfo) {
        if (browser == null) {
            return;
        }
        context = browser.newContext(new Browser.NewContextOptions().setViewportSize(1440, 900));
        context.setDefaultTimeout(20_000);
        context.tracing().start(
            new Tracing.StartOptions()
                .setScreenshots(true)
                .setSnapshots(true)
                .setSources(true)
        );
        page = context.newPage();
    }

    protected void saveEvidenceScreenshot(String name) {
        if (page == null) {
            return;
        }
        try {
            Path dir = ARTIFACTS_DIR.resolve("screenshots");
            Files.createDirectories(dir);
            page.screenshot(new Page.ScreenshotOptions()
                .setPath(dir.resolve(name + ".png"))
                .setFullPage(true));
        } catch (IOException e) {
            System.err.println(">>> [E2E] Không thể lưu screenshot: " + e.getMessage());
        }
    }

    private void captureFailureArtifacts(String testName) {
        String safeName = testName.replaceAll("[^a-zA-Z0-9._-]", "_");
        try {
            Path screenshotsDir = ARTIFACTS_DIR.resolve("screenshots");
            Path tracesDir = ARTIFACTS_DIR.resolve("traces");
            Files.createDirectories(screenshotsDir);
            Files.createDirectories(tracesDir);

            if (page != null) {
                page.screenshot(new Page.ScreenshotOptions()
                    .setPath(screenshotsDir.resolve("FAIL_" + safeName + ".png"))
                    .setFullPage(true));
            }
            if (context != null) {
                context.tracing().stop(new Tracing.StopOptions()
                    .setPath(tracesDir.resolve("FAIL_" + safeName + "-trace.zip")));
            }
        } catch (IOException e) {
            System.err.println(">>> [E2E] Không thể lưu screenshot/trace: " + e.getMessage());
        }
    }

    private void closeContextSafely(boolean stopTracingWithoutSaving) {
        if (context != null) {
            if (stopTracingWithoutSaving) {
                try {
                    context.tracing().stop();
                } catch (Exception ignored) {
                }
            }
            try {
                context.close();
            } catch (Exception ignored) {
            }
            context = null;
            page = null;
        }
    }
}
