package com.simshop.qa.ui.pages;

import com.simshop.qa.ui.Browser;
import org.openqa.selenium.By;

public class AdminPage {
    private final Browser browser;

    public AdminPage(Browser browser) {
        this.browser = browser;
    }

    public void open() {
        browser.goTo("admin");
    }

    public void ship(int order) {
        browser.click(By.cssSelector("button[aria-label='Ship order " + order + "']"));
        browser.seeText(By.cssSelector("[data-testid='order-" + order + "'] [data-testid=order-status]"), "Shipped");
    }

    public void setStock(String product, int stock) {
        browser.type(By.cssSelector("input[aria-label='Stock of " + product + "']"), String.valueOf(stock));
        browser.click(By.cssSelector("button[aria-label='Save stock of " + product + "']"));
        browser.seeText(By.cssSelector("[data-testid=notice]"), "Stock of " + product + " saved");
    }
}
