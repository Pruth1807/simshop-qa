package com.simshop.qa.ui;

import static com.simshop.qa.support.Catalogue.STARTER;
import static com.simshop.qa.support.Catalogue.line;

import com.simshop.qa.support.Shop;
import com.simshop.qa.ui.pages.AdminPage;
import com.simshop.qa.ui.pages.CartPage;
import com.simshop.qa.ui.pages.OrderPage;
import com.simshop.qa.ui.pages.ShopPage;
import com.simshop.qa.ui.pages.SignInPage;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

public class ShopSteps {
    private final Browser browser;
    private final ShopPage shop;
    private final CartPage cart;
    private final SignInPage signIn;
    private final OrderPage order;
    private final AdminPage admin;
    private Shop me;
    private int orderId;

    public ShopSteps(Browser browser) {
        this.browser = browser;
        shop = new ShopPage(browser);
        cart = new CartPage(browser);
        signIn = new SignInPage(browser);
        order = new OrderPage(browser);
        admin = new AdminPage(browser);
    }

    @Given("I am a guest")
    public void guest() {
        shop.open();
    }

    @Given("I am signed in as a new customer")
    public void signedIn() {
        me = Shop.newCustomer();
        browser.signInAs(me);
    }

    @Given("I am signed in as the admin")
    public void signedInAsAdmin() {
        browser.signInAs(Shop.admin());
        admin.open();
    }

    @Given("I add {string} to my cart {int} times")
    public void add(String product, int times) {
        shop.add(product, times);
    }

    @Given("my cart holds {int} {string} and {int} {string}")
    public void cartHolds(int firstCount, String first, int secondCount, String second) {
        shop.add(first, firstCount);
        shop.add(second, secondCount);
    }

    @Given("I have an unpaid order")
    public void unpaidOrder() {
        orderId = me.placeOrder(line(STARTER, 1));
        order.open(orderId);
    }

    @Given("I have a paid order")
    public void paidOrder() {
        unpaidOrder();
        me.pay(orderId, Shop.APPROVED).then().statusCode(200);
    }

    @When("I create an account from the cart")
    public void createAccount() {
        cart.open();
        cart.goToSignIn();
        signIn.createAccount(Shop.newEmail(), "long-enough");
    }

    @When("I place the order")
    public void placeOrder() {
        cart.open();
        cart.placeOrder();
    }

    @When("I pay with card {string}")
    public void pay(String card) {
        order.pay(card);
    }

    @When("I cancel the order")
    public void cancel() {
        order.cancel();
    }

    @When("an admin ships that order")
    public void adminShips() {
        browser.signInAs(Shop.admin());
        admin.open();
        admin.ship(orderId);
    }

    @When("I open that order")
    public void openOrder() {
        browser.signInAs(me);
        order.open(orderId);
    }

    @When("I set the stock of {string} to {int}")
    public void setStock(String product, int stock) {
        admin.setStock(product, stock);
    }

    @When("I open the shop")
    public void openShop() {
        shop.open();
    }

    @Then("the order is {string}")
    public void orderIs(String status) {
        order.hasStatus(status);
    }

    @Then("the order is {string} and costs {string}")
    public void orderIsAndCosts(String status, String total) {
        order.hasStatus(status);
        order.costs(total);
    }

    @Then("I see the error {string}")
    public void error(String message) {
        order.showsError(message);
    }

    @Then("I can no longer pay")
    public void cannotPay() {
        order.hasNoPaymentForm();
    }

    @Then("I am told {string}")
    public void told(String message) {
        shop.seesNotice(message);
    }

    @Then("my cart shows {int} items")
    public void cartShows(int items) {
        shop.cartHolds(items);
    }

    @Then("{string} is out of stock")
    public void outOfStock(String product) {
        shop.isOutOfStock(product);
    }
}
