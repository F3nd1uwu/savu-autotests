package core;

import com.microsoft.playwright.*;
import io.qameta.allure.Allure;
import org.junit.jupiter.api.*;
import org.opentest4j.TestAbortedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.util.List;

public abstract class BrowserTest {
    private static final Logger LOG = LoggerFactory.getLogger(BrowserTest.class);
    private static Playwright playwright;
    private static Browser browser;
    protected static Config config;
    private BrowserContext context;
    protected Page page;

    @BeforeAll static void launch() {
        config = Config.load();
        playwright = Playwright.create();
        BrowserType type = switch (config.browser()) {
            case "chromium" -> playwright.chromium();
            case "firefox" -> playwright.firefox();
            case "webkit" -> playwright.webkit();
            default -> throw new IllegalArgumentException("Unsupported BROWSER");
        };
        browser = type.launch(new BrowserType.LaunchOptions()
                .setHeadless(!config.headed()).setSlowMo(config.slowMoMs()));
    }

    @AfterAll static void closeBrowser() {
        if (playwright != null) playwright.close();
    }

    @BeforeEach void createSession() {
        context = browser.newContext(new Browser.NewContextOptions().setServiceWorkers(com.microsoft.playwright.options.ServiceWorkerPolicy.BLOCK));
        page = context.newPage();
        page.setDefaultTimeout(config.timeout());
        page.setDefaultNavigationTimeout(config.timeout());
        com.microsoft.playwright.assertions.PlaywrightAssertions.setDefaultAssertionTimeout(config.timeout());
    }

    @AfterEach void closeSession() {
        if (context != null) context.close();
    }

    protected void scenario(String id, Runnable body) {
        Allure.parameter("Case ID", id);
        try {
            body.run();
        } catch (TestAbortedException skipped) {
            LOG.info("Case {} skipped", id);
            attachScreenshot("Skipped screenshot");
            throw skipped;
        } catch (RuntimeException | AssertionError failure) {
            LOG.error("Case {} failed ({})", id, failure.getClass().getSimpleName());
            attachScreenshot("Failure screenshot");
            throw failure;
        }
    }

    private void attachScreenshot(String title) {
        try {
            byte[] png = page.screenshot(new Page.ScreenshotOptions().setTimeout(5000).setMask(List.of(
                    page.locator("input, textarea, select, iframe, .woocommerce-error, .woocommerce-MyAccount-content"))));
            Allure.addAttachment(title, "image/png", new ByteArrayInputStream(png), ".png");
        } catch (RuntimeException failure) {
            LOG.warn("{} unavailable ({})", title, failure.getClass().getSimpleName());
            Allure.addAttachment(title + " unavailable", failure.getClass().getSimpleName());
        }
    }

    protected void step(String name, Runnable body) {
        LOG.info("{}", name);
        try {
            Allure.step(name, () -> body.run());
        } catch (RuntimeException | AssertionError failure) {
            LOG.error("Step failed: {}", name);
            throw failure;
        }
    }
}
