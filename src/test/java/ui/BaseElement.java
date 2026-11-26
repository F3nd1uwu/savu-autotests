package ui;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.PlaywrightException;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

public record BaseElement(Locator locator) {
    public void click() { locator.click(); }
    public void fill(String value) {
        try {
            locator.fill(value);
        } catch (PlaywrightException failure) {
            throw new AssertionError("Unable to fill " + locator + " (" + failure.getClass().getSimpleName() + ")");
        }
    }
    public void text(String expected) { assertThat(locator).hasText(expected); }
    public void visible() { assertThat(locator).isVisible(); }
}
