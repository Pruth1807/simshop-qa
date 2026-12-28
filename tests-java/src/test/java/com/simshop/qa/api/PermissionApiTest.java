package com.simshop.qa.api;

import static com.simshop.qa.support.Catalogue.STARTER;
import static com.simshop.qa.support.Catalogue.line;
import static com.simshop.qa.support.Shop.APPROVED;
import static org.assertj.core.api.Assertions.assertThat;

import com.simshop.qa.support.Catalogue;
import com.simshop.qa.support.Config;
import com.simshop.qa.support.Shop;
import io.restassured.RestAssured;
import io.restassured.http.Method;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Permissions")
class PermissionApiTest {

    @BeforeAll
    static void restock() {
        Catalogue.restock();
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "GET, /api/orders", "POST, /api/orders", "GET, /api/orders/1", "POST, /api/orders/1/cancel",
            "POST, /api/orders/1/payments", "GET, /api/admin/orders", "POST, /api/admin/orders/1/ship",
            "POST, /api/admin/orders/1/refund", "PUT, /api/admin/products/1/stock"})
    void guestsMustSignIn(Method method, String path) {
        Shop.guest().request().request(method, path).then().statusCode(401);
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "GET, /api/admin/orders", "POST, /api/admin/orders/1/ship",
            "POST, /api/admin/orders/1/refund", "PUT, /api/admin/products/1/stock"})
    void customersCannotUseAdmin(Method method, String path) {
        Shop.newCustomer().request().request(method, path).then().statusCode(403);
    }

    @Test
    void someoneElsesOrderLooksLikeItDoesNotExist() {
        Shop owner = Shop.newCustomer();
        Shop stranger = Shop.newCustomer();
        int order = owner.placeOrder(line(STARTER, 1));
        List<Function<Integer, Integer>> attempts = List.of(
                id -> stranger.getOrder(id).statusCode(),
                id -> stranger.cancel(id).statusCode(),
                id -> stranger.pay(id, APPROVED).statusCode());
        for (var attempt : attempts) {
            assertThat(attempt.apply(order)).isEqualTo(404).isEqualTo(attempt.apply(999_999_999));
        }
        assertThat(owner.statusOf(order)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void refusesUnsignedAndTamperedTokens() {
        // {"alg":"none"} with {"sub":"1","role":"ADMIN","exp":4102444800}
        String unsigned = "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxIiwicm9sZSI6IkFETUlOIiwiZXhwIjo0MTAyNDQ0ODAwfQ.";
        String real = Shop.guest().register(Shop.newEmail(), "long-enough").path("token");
        String[] parts = real.split("\\.");
        String tampered = parts[0] + "." + unsigned.split("\\.")[1] + "." + parts[2];
        for (String token : new String[] {unsigned, tampered, "nonsense"}) {
            RestAssured.given().baseUri(Config.BASE_URL).header("Authorization", "Bearer " + token)
                    .get("/api/admin/orders").then().statusCode(401);
        }
    }
}
