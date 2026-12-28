package com.simshop.qa.api;

import static com.simshop.qa.support.Catalogue.STARTER;
import static com.simshop.qa.support.Catalogue.line;
import static com.simshop.qa.support.Shop.APPROVED;
import static com.simshop.qa.support.Shop.DECLINED;
import static com.simshop.qa.support.Shop.NO_FUNDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import com.simshop.qa.support.Catalogue;
import com.simshop.qa.support.Shop;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Payments")
class PaymentApiTest {

    private Shop customer;
    private int order;

    @BeforeEach
    void setUp() {
        Catalogue.restock();
        customer = Shop.newCustomer();
        order = customer.placeOrder(line(STARTER, 1));
    }

    @Test
    @Tag("smoke")
    void approvedCardPaysTheFullTotal() {
        customer.pay(order, APPROVED).then()
                .statusCode(200).body("status", equalTo("APPROVED"))
                .body("amountCents", equalTo(1499)).body("cardLast4", equalTo("4242"));
        assertThat(customer.statusOf(order)).isEqualTo("PAID");
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource({DECLINED + ", CARD_DECLINED", NO_FUNDS + ", INSUFFICIENT_FUNDS"})
    void declinedCardLeavesTheOrderOpenForAnotherTry(String card, String reason) {
        customer.pay(order, card).then()
                .statusCode(200).body("status", equalTo("DECLINED")).body("declineReason", equalTo(reason));
        assertThat(customer.statusOf(order)).isEqualTo("PENDING_PAYMENT");
        customer.pay(order, APPROVED).then().body("status", equalTo("APPROVED"));
    }

    @Test
    void repeatingARequestReturnsTheFirstPayment() {
        int first = customer.pay(order, APPROVED, "retry").then().statusCode(200).extract().path("id");
        customer.pay(order, APPROVED, "retry").then().statusCode(200).body("id", equalTo(first));
        customer.getOrder(order).then().body("payments", hasSize(1));
    }

    @Test
    void aKeyCannotBeReusedWithAnotherCard() {
        customer.pay(order, DECLINED, "same").then().statusCode(200);
        customer.pay(order, APPROVED, "same").then()
                .statusCode(409).body("code", equalTo("IDEMPOTENCY_KEY_REUSED"));
        assertThat(customer.statusOf(order)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void simultaneousPaymentsChargeOnce() throws Exception {
        var responses = Shop.atOnce(10, () -> customer.pay(order, APPROVED));
        assertThat(responses).filteredOn(r -> r.statusCode() == 200).hasSize(1);
        assertThat(responses).extracting(Response::statusCode).containsOnly(200, 409);
        customer.getOrder(order).then().body("payments", hasSize(1));
    }

    @Test
    void simultaneousRetriesOfOnePaymentAllSeeTheSameCharge() throws Exception {
        var responses = Shop.atOnce(10, () -> customer.pay(order, APPROVED, "one-click"));
        assertThat(responses).extracting(Response::statusCode).containsOnly(200);
        assertThat(responses.stream().map(r -> r.<Integer>path("id")).distinct()).hasSize(1);
    }

    @Test
    void refusesNumbersThatAreNotTestCards() {
        customer.pay(order, "5555555555554444").then().statusCode(422).body("code", equalTo("NOT_A_TEST_CARD"));
        customer.getOrder(order).then().body("payments", hasSize(0));
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"", "424242424242424", "42424242424242424", "4242 4242 4242 4242", "abcdabcdabcdabcd"})
    void refusesBadlyFormedCardNumbers(String card) {
        customer.pay(order, card).then().statusCode(400).body("code", equalTo("VALIDATION_FAILED"));
    }

    @Test
    void requiresAnIdempotencyKey() {
        customer.request().contentType(ContentType.JSON).body(Map.of("cardNumber", APPROVED))
                .post("/api/orders/{id}/payments", order).then().statusCode(400);
        customer.pay(order, APPROVED, "k".repeat(101)).then()
                .statusCode(400).body("code", equalTo("BAD_IDEMPOTENCY_KEY"));
    }
}
