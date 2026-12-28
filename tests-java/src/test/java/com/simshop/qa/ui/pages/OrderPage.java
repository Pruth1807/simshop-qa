package com.simshop.qa.ui.pages;

import com.simshop.qa.ui.Browser;
import org.openqa.selenium.By;

public class OrderPage {
    private static final By STATUS = By.cssSelector("main [data-testid=order-status]");
    private static final By TOTAL = By.cssSelector("[data-testid=order-total]");
    private static final By CARD = By.name("cardNumber");
    private static final By ERROR = By.cssSelector("[data-testid=error]");
    private final Browser browser;

    public OrderPage(Browser browser) {
        this.browser = browser;
    }

    public void open(int id) {
        browser.goTo("orders/" + id);
    }

    public void hasStatus(String status) {
        browser.seeText(STATUS, status);
    }

    public void costs(String total) {
        browser.seeText(TOTAL, total);
    }

    public void pay(String card) {
        browser.type(CARD, card);
        browser.click(By.xpath("//button[starts-with(., 'Pay ')]"));
    }

    public void cancel() {
        browser.click(By.xpath("//button[.='Cancel order']"));
    }

    public void showsError(String message) {
        browser.seeText(ERROR, message);
    }

    public void hasNoPaymentForm() {
        browser.gone(CARD);
    }
}
