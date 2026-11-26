package ui;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.WaitUntilState;
import org.junit.jupiter.api.Assertions;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

public record Shop(Page page, String base) {
    private static final String SOLO = "9751";
    private static final String ITEM = "SAVU Solo";
    private static final String SOLO_LINK = "a[href*='add-to-cart=" + SOLO + "']";
    private static final String EMAIL = "checkout-test@example.invalid";
    private static final String PAYMENT = "mollie_wc_gateway_paypal";
    private static final String CONFIRMATION = "/checkout/order-received/2026001/";
    private static final Pattern MONEY = Pattern.compile("[0-9]+[,.][0-9]{2}");

    private BaseElement element(String css) { return new BaseElement(page.locator(css)); }

    private String stockPath(String path) { return base.replaceAll("/+$", "") + path; }

    private void open(String path) {
        page.navigate(stockPath(path), new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
    }

    public void login(String user, String password) {
        open("/my-account/");
        element("#username").fill(user);
        element("#password").fill(password);
        element("button[name=login]").click();
    }

    public void signedInAs(String user) {
        element(".woocommerce-MyAccount-navigation").visible();
        element(".woocommerce-MyAccount-navigation-link--edit-account a").click();
        element("#account_email").visible();
        page.waitForFunction("email => document.querySelector('#account_email')?.value === email", user);
    }

    public void verifyRejected(String kind) {
        String expected = switch (kind) {
            case "empty-user" -> "username|email";
            case "empty-password" -> "password";
            default -> "username|email|password|login|authentication";
        };
        assertThat(page.locator(".woocommerce-error").first()).containsText(Pattern.compile(expected, Pattern.CASE_INSENSITIVE));
        element("button[name=login]").visible();
        assertThat(page.locator(".woocommerce-MyAccount-navigation")).hasCount(0);
    }

    public void catalog() {
        open("/shop/");
        assertThat(page.locator(SOLO_LINK).filter(new Locator.FilterOptions().setVisible(true)).first()).isVisible();
        assertThat(page.locator("a[href*='add-to-cart=10224']:visible").first()).isVisible();
        assertThat(page.locator(SOLO_LINK).first()).hasAttribute("aria-label", Pattern.compile("SAVU Solo", Pattern.CASE_INSENSITIVE));
    }

    public BigDecimal product() {
        catalog();
        Locator link = page.locator("a.ast-loop-product__link[href*='savu-solo']:visible").first();
        link.click();
        assertThat(page.locator("h1").first()).containsText(Pattern.compile(ITEM, Pattern.CASE_INSENSITIVE));
        element("button[name='add-to-cart']").visible();
        return price(page.locator(".price > .amount:visible").first());
    }

    public void add() {
        BigDecimal productPrice = product();
        open("/shop/?add-to-cart=" + SOLO);
        open("/cart/");
        assertThat(page.locator(".woocommerce-cart-form .cart_item")).hasCount(1);
        assertThat(page.locator(".cart_item .product-name")).containsText(ITEM);
        assertThat(page.locator(".cart_item input.qty")).hasValue("1");
        assertEquals(productPrice, price(page.locator(".cart_item .product-price .amount").first()));
        assertEquals(productPrice, price(page.locator(".cart_item .product-subtotal .amount").first()));
    }

    public void updateQuantity() {
        BigDecimal unit = price(page.locator(".cart_item .product-price .amount").first());
        element(".cart_item input.qty").fill("2");
        page.locator("button[name=update_cart]").click();
        assertThat(page.locator(".cart_item input.qty")).hasValue("2");
        assertThat(page.locator(".cart_item .product-subtotal .amount").first())
                .containsText(unit.multiply(BigDecimal.valueOf(2)).toPlainString().replace('.', ','));
    }

    public void remove() {
        element(".cart_item a.remove").click();
        assertThat(page.locator(".cart-empty")).containsText(Pattern.compile("empty", Pattern.CASE_INSENSITIVE));
        assertThat(page.locator(".woocommerce-cart-form .cart_item")).hasCount(0);
    }

    public void openCheckout() {
        BigDecimal subtotal = price(page.locator(".cart_item .product-subtotal .amount").first());
        element("a.checkout-button").click();
        element("form.checkout").visible();
        assertThat(page.locator("main")).containsText(Pattern.compile(ITEM, Pattern.CASE_INSENSITIVE));
        assertTrue(page.locator(".order-total .amount").first().isVisible(), "Order total must be visible");
        assertTrue(price(page.locator(".order-total .amount").first()).compareTo(subtotal) >= 0);
        page.waitForFunction("() => !!window.wc_checkout_params?.checkout_url");
    }

    public void mockOrder() {
        String endpoint = page.evaluate("window.wc_checkout_params.checkout_url").toString();
        String checkoutUrl = URI.create(page.url()).resolve(endpoint).toString();
        assertEquals(stockPath("/?wc-ajax=checkout"), checkoutUrl, "Unexpected checkout endpoint");
        String confirmation = stockPath(CONFIRMATION);
        AtomicInteger requests = new AtomicInteger();
        Map<String, String> posted = new LinkedHashMap<>();
        String reviewResponse = page.evaluate("""
                () => {
                    const fragments = {};
                    for (const selector of [".woocommerce-checkout-payment", ".woocommerce-checkout-review-order-table"]) {
                        const node = document.querySelector(selector)?.cloneNode(true);
                        if (!node) continue;
                        node.querySelectorAll(".blockUI").forEach(overlay => overlay.remove());
                        fragments[selector] = node.outerHTML;
                    }
                    return JSON.stringify({result: "success", messages: "", reload: false, fragments});
                }
                """).toString();

        // Deny all real network traffic from checkout onward, including payment provider requests.
        page.context().route("**/*", route -> {
            Request request = route.request();
            if ("POST".equals(request.method()) && checkoutUrl.equals(request.url())) {
                requests.incrementAndGet();
                posted.putAll(parseForm(request.postData()));
                route.fulfill(new Route.FulfillOptions().setContentType("application/json")
                        .setBody("{\"result\":\"success\",\"redirect\":\"" + confirmation + "\"}"));
            } else if ("GET".equals(request.method()) && confirmation.equals(request.url())) {
                route.fulfill(new Route.FulfillOptions().setContentType("text/html; charset=utf-8")
                        .setBody("<!doctype html><title>Simulated confirmation</title><h1>Simulated order confirmation</h1>"
                                + "<p>Test order number: 2026001</p>"));
            } else if ("POST".equals(request.method()) &&
                    stockPath("/?wc-ajax=update_order_review").equals(request.url())) {
                route.fulfill(new Route.FulfillOptions().setContentType("application/json")
                        .setBody(reviewResponse));
            } else {
                route.abort();
            }
        });

        page.locator("#billing_country").selectOption("FI", new Locator.SelectOptionOptions().setForce(true));
        Map.of(
                "#billing_first_name", "Test", "#billing_last_name", "Customer",
                "#billing_address_1", "Test Street 1", "#billing_city", "Helsinki",
                "#billing_postcode", "00100", "#billing_phone", "+358401234567",
                "#billing_email", EMAIL
        ).forEach((css, value) -> element(css).fill(value));
        page.locator("label[for='payment_method_" + PAYMENT + "']").click();
        page.locator("#terms").check();
        element("#place_order").click();

        assertThat(page).hasURL(confirmation);
        element("h1").text("Simulated order confirmation");
        element("p").text("Test order number: 2026001");
        assertEquals(1, requests.get(), "Exactly one checkout POST must be intercepted");
        assertTrue(EMAIL.equals(posted.get("billing_email")), "Checkout email differs from the test input");
        assertEquals("FI", posted.get("billing_country"));
        assertEquals("00100", posted.get("billing_postcode"));
        assertEquals(PAYMENT, posted.get("payment_method"));
        assertEquals("on", posted.get("terms"));
    }

    private static BigDecimal price(Locator locator) {
        assertThat(locator).containsText(MONEY);
        var match = MONEY.matcher(locator.innerText().replaceAll("[\\s\\u00a0]", ""));
        if (!match.find()) return Assertions.fail("Price is missing");
        return new BigDecimal(match.group().replace(',', '.'));
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String pair : body.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2) {
                values.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
            }
        }
        return values;
    }
}
