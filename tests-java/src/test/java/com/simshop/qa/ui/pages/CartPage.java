package com.simshop.qa.ui.pages;

import com.simshop.qa.ui.Browser;
import org.openqa.selenium.By;

public class CartPage {
    private final Browser browser;

    public CartPage(Browser browser) {
        this.browser = browser;
    }

    public void open() {
        browser.goTo("cart");
    }

    public void goToSignIn() {
        browser.click(By.xpath("//button[.='Sign in to order']"));
    }

    public OrderPage placeOrder() {
        browser.click(By.xpath("//button[.='Place order']"));
        browser.waitForUrl("#/orders/\\d+$");
        return new OrderPage(browser);
    }
}
