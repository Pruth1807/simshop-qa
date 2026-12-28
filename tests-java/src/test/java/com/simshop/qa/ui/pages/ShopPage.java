package com.simshop.qa.ui.pages;

import com.simshop.qa.ui.Browser;
import org.openqa.selenium.By;

public class ShopPage {
    private static final By CART_LINK = By.cssSelector("[data-testid=nav-cart]");
    private static final By NOTICE = By.cssSelector("[data-testid=notice]");
    private final Browser browser;

    public ShopPage(Browser browser) {
        this.browser = browser;
    }

    public void open() {
        browser.goTo("");
    }

    private static By addButton(String product) {
        return By.cssSelector("button[aria-label='Add " + product + " to cart']");
    }

    public void add(String product, int times) {
        for (int i = 0; i < times; i++) {
            browser.click(addButton(product));
        }
    }

    public void seesNotice(String text) {
        browser.seeText(NOTICE, text);
    }

    public void cartHolds(int items) {
        browser.seeText(CART_LINK, "Cart (" + items + ")");
    }

    public void isOutOfStock(String product) {
        browser.see(By.cssSelector("button[aria-label='Add " + product + " to cart']:disabled"));
        browser.seeText(addButton(product), "Out of stock");
    }
}
