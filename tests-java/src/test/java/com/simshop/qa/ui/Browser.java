package com.simshop.qa.ui;

import com.simshop.qa.support.Catalogue;
import com.simshop.qa.support.Config;
import com.simshop.qa.support.Shop;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import java.time.Duration;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

/** One fresh browser for each scenario. Every lookup waits, so no step needs a sleep. */
public class Browser {
    private WebDriver driver;
    private WebDriverWait wait;

    @Before
    public void open() {
        Catalogue.restock();
        var options = new ChromeOptions();
        options.addArguments("--window-size=1280,900");
        if (Config.HEADLESS) {
            options.addArguments("--headless=new");
        }
        if (!Config.CHROME_ARGS.isBlank()) {
            options.addArguments(Config.CHROME_ARGS.split("\\s+"));
        }
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        wait.ignoring(StaleElementReferenceException.class);
    }

    @After
    public void close(Scenario scenario) {
        if (driver == null) {
            return;
        }
        try {
            if (scenario.isFailed()) {
                scenario.attach(((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES), "image/png", "page");
            }
        } finally {
            driver.quit();
        }
    }

    public void goTo(String route) {
        driver.get(Config.BASE_URL + "/#/" + route);
    }

    /** Starts signed in without using the sign-in page, which has its own scenario. */
    public void signInAs(Shop user) {
        goTo("");
        see(By.cssSelector("[data-testid=products]"));
        ((JavascriptExecutor) driver).executeScript("localStorage.setItem('session', arguments[0])", user.session);
        driver.navigate().refresh();
        see(By.xpath("//button[.='Sign out']"));
    }

    public WebElement see(By by) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(by));
    }

    public void click(By by) {
        wait.until(d -> {
            var element = ExpectedConditions.elementToBeClickable(by).apply(d);
            if (element == null) {
                return false;
            }
            element.click();
            return true;
        });
    }

    public void type(By by, String text) {
        var field = see(by);
        field.clear();
        field.sendKeys(text);
    }

    public void seeText(By by, String text) {
        wait.withMessage(() -> by + " should contain \"" + text + "\"")
                .until(ExpectedConditions.textToBePresentInElementLocated(by, text));
    }

    public void gone(By by) {
        wait.until(ExpectedConditions.invisibilityOfElementLocated(by));
    }

    public String currentUrl() {
        return driver.getCurrentUrl();
    }

    public void waitForUrl(String regex) {
        wait.until(ExpectedConditions.urlMatches(regex));
    }
}
