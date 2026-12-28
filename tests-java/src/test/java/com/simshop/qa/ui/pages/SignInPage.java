package com.simshop.qa.ui.pages;

import com.simshop.qa.ui.Browser;
import org.openqa.selenium.By;

public class SignInPage {
    private final Browser browser;

    public SignInPage(Browser browser) {
        this.browser = browser;
    }

    public void createAccount(String email, String password) {
        browser.type(By.name("email"), email);
        browser.type(By.name("password"), password);
        browser.click(By.xpath("//button[.='Create account']"));
        browser.see(By.xpath("//button[.='Sign out']"));
    }
}
