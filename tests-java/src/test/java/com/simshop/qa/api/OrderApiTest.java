package com.simshop.qa.api;

import static com.simshop.qa.support.Catalogue.CASE;
import static com.simshop.qa.support.Catalogue.CHARGER;
import static com.simshop.qa.support.Catalogue.EVERYDAY;
import static com.simshop.qa.support.Catalogue.STARTER;
import static com.simshop.qa.support.Catalogue.UNLIMITED;
import static com.simshop.qa.support.Catalogue.line;
import static com.simshop.qa.support.Shop.APPROVED;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import com.simshop.qa.support.Catalogue;
import com.simshop.qa.support.Shop;
import com.simshop.qa.support.Shop.Line;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Orders")
class OrderApiTest {

    private Shop customer;

    @BeforeEach
    void setUp() {
        Catalogue.restock();
        customer = Shop.newCustomer();
    }

    @Test
    @Tag("smoke")
    void orderHasTheAgreedShapeAndTotals() {
        customer.order(line(CASE, 2), line(STARTER, 1)).then()
                .statusCode(201)
                .body(matchesJsonSchemaInClasspath("schemas/order.json"))
                .body("status", equalTo("PENDING_PAYMENT"))
                .body("subtotalCents", equalTo(3998))
                .body("deliveryCents", equalTo(499))
                .body("totalCents", equalTo(4497));
    }

    @Test
    void deliveryCostsMoreJustBelowFiftyEuroAndNothingAtFifty() {
        customer.order(line(UNLIMITED, 1), line(CASE, 1)).then()
                .body("subtotalCents", equalTo(4999)).body("deliveryCents", equalTo(499));
        customer.order(line(EVERYDAY, 2), line(STARTER, 1)).then()
                .body("subtotalCents", equalTo(5000)).body("deliveryCents", equalTo(0));
    }

    @ParameterizedTest(name = "quantity {0} gives {1}")
    @CsvSource({"0, 400", "1, 201", "5, 201", "6, 400"})
    void quantityLimits(int quantity, int status) {
        customer.order(line(STARTER, quantity)).then().statusCode(status);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"{}", "{\"items\":[]}", "{\"items\":[null]}", "{\"items\":[{\"quantity\":1}]}", "not json"})
    void refusesBrokenBodies(String body) {
        customer.request().contentType(ContentType.JSON).body(body).post("/api/orders").then().statusCode(400);
    }

    @Test
    void refusesTheSameProductTwiceAndTooManyLines() {
        customer.order(line(STARTER, 1), line(STARTER, 1)).then()
                .statusCode(400).body("code", equalTo("DUPLICATE_PRODUCT"));
        Line[] many = IntStream.rangeClosed(1, 21).mapToObj(i -> new Line(i, 1)).toArray(Line[]::new);
        customer.order(many).then().statusCode(400).body("code", equalTo("VALIDATION_FAILED"));
    }

    @Test
    void stockIsTakenWhenOrderingAndReturnedWhenCancelling() {
        int order = customer.placeOrder(line(CASE, 3));
        assertThat(customer.stock(CASE)).isEqualTo(97);
        customer.cancel(order).then().statusCode(200);
        assertThat(customer.stock(CASE)).isEqualTo(100);
    }

    @Test
    void stockIsReturnedWhenRefunding() {
        int order = customer.placeOrder(line(CASE, 2));
        customer.pay(order, APPROVED).then().statusCode(200);
        Shop.admin().refund(order).then().statusCode(200);
        assertThat(customer.stock(CASE)).isEqualTo(100);
    }

    @Test
    void oneMissingItemStopsTheWholeOrder() {
        Catalogue.setStock(CHARGER, 0);
        customer.order(line(CASE, 1), line(CHARGER, 1)).then().statusCode(409).body("code", equalTo("OUT_OF_STOCK"));
        assertThat(customer.stock(CASE)).isEqualTo(100);
        customer.request().get("/api/orders").then().body("$", hasSize(0));
    }

    @Test
    void buyersCompetingForTheLastItemsCannotOversell() throws Exception {
        Catalogue.setStock(CASE, 3);
        Line one = line(CASE, 1);
        var responses = Shop.atOnce(12, () -> customer.order(one));
        assertThat(responses).extracting(Response::statusCode).containsOnly(201, 409);
        assertThat(responses).filteredOn(r -> r.statusCode() == 201).hasSize(3);
        assertThat(customer.stock(CASE)).isZero();
    }

    @ParameterizedTest(name = "{0} cannot be followed by {1}")
    @CsvSource({
            "PENDING_PAYMENT, ship", "PENDING_PAYMENT, refund",
            "PAID, pay", "PAID, cancel",
            "SHIPPED, pay", "SHIPPED, cancel", "SHIPPED, ship", "SHIPPED, refund",
            "CANCELLED, pay", "CANCELLED, cancel", "CANCELLED, ship", "CANCELLED, refund",
            "REFUNDED, pay", "REFUNDED, cancel", "REFUNDED, ship", "REFUNDED, refund"})
    void forbiddenMovesAreRefusedAndChangeNothing(String state, String action) {
        int order = orderIn(state);
        int stock = customer.stock(STARTER);
        Response response = switch (action) {
            case "pay" -> customer.pay(order, APPROVED);
            case "cancel" -> customer.cancel(order);
            case "ship" -> Shop.admin().ship(order);
            default -> Shop.admin().refund(order);
        };
        response.then().statusCode(409).body("code", equalTo("INVALID_ORDER_STATE"));
        assertThat(customer.statusOf(order)).isEqualTo(state);
        assertThat(customer.stock(STARTER)).isEqualTo(stock);
    }

    private int orderIn(String state) {
        int order = customer.placeOrder(line(STARTER, 1));
        switch (state) {
            case "PENDING_PAYMENT" -> { }
            case "CANCELLED" -> customer.cancel(order);
            default -> {
                customer.pay(order, APPROVED);
                if (state.equals("SHIPPED")) {
                    Shop.admin().ship(order);
                } else if (state.equals("REFUNDED")) {
                    Shop.admin().refund(order);
                }
            }
        }
        assertThat(customer.statusOf(order)).as("starting state").isEqualTo(state);
        return order;
    }
}
