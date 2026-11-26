package autotest;

import core.BrowserTest;
import io.qameta.allure.Allure;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ui.Shop;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ShopTest extends BrowserTest {
    private Shop shop() { return new Shop(page, config.url()); }

    @Test @DisplayName("JAVA-A01 | Successful login")
    void login() {
        scenario("JAVA-A01", () -> {
            assumeTrue(!config.username().isBlank() && !config.password().isBlank(),
                    "Set TEST_USER and TEST_PASSWORD for the dedicated account");
            step("Sign in and verify account identity", () -> {
                shop().login(config.username(), config.password());
                shop().signedInAs(config.username());
            });
        });
    }

    @ParameterizedTest(name = "{0} | {1}")
    @CsvSource({
        "JAVA-A02,Empty identifier,empty-user",
        "JAVA-A03,Empty password,empty-password",
        "JAVA-A04,Malformed email,malformed",
        "JAVA-A05,Unknown account,unknown",
        "JAVA-A06,Wrong password,wrong-password"
    })
    void rejected(String id, String title, String type) {
        scenario(id, () -> {
            Allure.getLifecycle().updateTestCase(result -> result.setName(id + " | " + title));
            if (type.equals("wrong-password")) {
                assumeTrue(!config.username().isBlank(), "Set TEST_USER for the dedicated account");
            }
            String user = switch (type) {
                case "empty-user" -> "";
                case "malformed" -> "invalid@@example.invalid";
                case "wrong-password" -> config.username();
                default -> "savu-ui-check@example.invalid";
            };
            String password = type.equals("empty-password") ? "" : "Invalid-QA-2026!";
            step("Submit invalid sign-in and verify rejection", () -> {
                shop().login(user, password);
                shop().verifyRejected(type);
            });
        });
    }

    @Test @DisplayName("JAVA-C01 | Catalog displays SAVU Solo and Duo")
    void catalog() {
        scenario("JAVA-C01", () -> step("Verify two products in the catalog", () -> shop().catalog()));
    }

    @Test @DisplayName("JAVA-C02 | Product details and price")
    void product() {
        scenario("JAVA-C02", () -> step("Open SAVU Solo and verify price and availability", () -> shop().product()));
    }

    @Test @DisplayName("JAVA-D01 | Deliberate failure for Allure screenshot")
    void demoFailure() {
        scenario("JAVA-D01", () -> step("Compare the live price with a deliberately incorrect value", () -> {
            BigDecimal actualPrice = shop().product();
            assertEquals(0, actualPrice.compareTo(BigDecimal.ZERO),
                    "Deliberate failure: expected a free product, but the displayed price was " + actualPrice);
        }));
    }

    @Test @DisplayName("JAVA-B01 | Add product to cart")
    void add() {
        scenario("JAVA-B01", () -> step("Verify the new cart line and price", () -> shop().add()));
    }

    @Test @DisplayName("JAVA-B02 | Change cart quantity")
    void quantity() {
        scenario("JAVA-B02", () -> step("Change quantity to two and check line total", () -> {
            shop().add();
            shop().updateQuantity();
        }));
    }

    @Test @DisplayName("JAVA-B03 | Remove cart item")
    void remove() {
        scenario("JAVA-B03", () -> step("Remove the only item and verify empty cart", () -> {
            shop().add();
            shop().remove();
        }));
    }

    @Test @DisplayName("JAVA-E01 | Checkout with mocked order response")
    void order() {
        scenario("JAVA-E01", () -> {
            Allure.parameter("Order backend", "Playwright mock");
            step("Add SAVU Solo and verify live cart", () -> shop().add());
            step("Open live checkout and verify order summary", () -> shop().openCheckout());
            step("Intercept order POST, validate its fields and show simulated confirmation",
                    () -> shop().mockOrder());
        });
    }
}
