package com.simshop;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Developer-level checks of the rules that are easiest to break. The full QA suite lives outside the app. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "simshop.jwt-secret=test-secret-test-secret-test-secret",
        "simshop.admin-password=test-admin-password"})
class OrderFlowTest {

    static final String GOOD_CARD = "4242424242424242";
    static final String DECLINED_CARD = "4000000000000002";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @LocalServerPort
    int port;
    @Autowired
    JdbcClient db;
    @Autowired
    OrderService orders;

    RestTestClient http;
    String customer;
    String admin;

    @BeforeEach
    void setUp() {
        http = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        db.sql("UPDATE products SET stock = 100").update();
        customer = register();
        admin = (String) post("/api/auth/login", null,
                Map.of("email", "admin@simshop.test", "password", "test-admin-password")).body().get("token");
    }

    @Test
    void paysShipsAndThenRefusesARefund() {
        long id = placeOrder(1, 2);
        assertThat(pay(id, "k1", GOOD_CARD).body()).containsEntry("status", "APPROVED").containsEntry("cardLast4", "4242");
        assertThat(post("/api/admin/orders/" + id + "/ship", admin, null).body()).containsEntry("status", "SHIPPED");
        assertThat(post("/api/admin/orders/" + id + "/refund", admin, null).code()).isEqualTo("INVALID_ORDER_STATE");
    }

    @Test
    void sameIdempotencyKeyChargesOnce() throws Exception {
        long id = placeOrder(1, 1);
        var results = inParallel(8, () -> pay(id, "same-key", GOOD_CARD));
        assertThat(results).allMatch(r -> r.status() == 200);
        assertThat(results.stream().map(r -> r.body().get("id")).distinct()).hasSize(1);
        assertThat(count("SELECT count(*) FROM payments WHERE order_id = " + id)).isEqualTo(1);
        assertThat(pay(id, "same-key", DECLINED_CARD).code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }

    @Test
    void differentKeysStillChargeOnce() throws Exception {
        long id = placeOrder(1, 1);
        var results = inParallel(8, () -> pay(id, UUID.randomUUID().toString(), GOOD_CARD));
        assertThat(results.stream().filter(r -> r.status() == 200)).hasSize(1);
        assertThat(results.stream().filter(r -> r.status() == 409)).hasSize(7);
    }

    @Test
    void neverSellsMoreThanIsInStock() throws Exception {
        db.sql("UPDATE products SET stock = 3 WHERE id = 5").update();
        var results = inParallel(10, () -> order(5, 1));
        assertThat(results.stream().filter(r -> r.status() == 201)).hasSize(3);
        assertThat(results.stream().filter(r -> "OUT_OF_STOCK".equals(r.code()))).hasSize(7);
        assertThat(stock(5)).isZero();
    }

    @Test
    void failedOrderTakesNoStock() {
        db.sql("UPDATE products SET stock = 0 WHERE id = 6").update();
        var body = Map.of("items", List.of(
                Map.of("productId", 5, "quantity", 2), Map.of("productId", 6, "quantity", 1)));
        assertThat(post("/api/orders", customer, body).code()).isEqualTo("OUT_OF_STOCK");
        assertThat(stock(5)).isEqualTo(100);
    }

    @Test
    void declinedCardCanBeRetriedAndCancelReturnsStock() {
        long id = placeOrder(5, 2);
        assertThat(pay(id, "a", DECLINED_CARD).body())
                .containsEntry("status", "DECLINED").containsEntry("declineReason", "CARD_DECLINED");
        assertThat(stock(5)).isEqualTo(98);
        assertThat(post("/api/orders/" + id + "/cancel", customer, null).body()).containsEntry("status", "CANCELLED");
        assertThat(stock(5)).isEqualTo(100);
        assertThat(pay(id, "b", GOOD_CARD).code()).isEqualTo("INVALID_ORDER_STATE");
    }

    @Test
    void unpaidOrdersExpireAndReturnStock() {
        long id = placeOrder(5, 3);
        orders.cancelUnpaid();
        assertThat(stock(5)).isEqualTo(97);
        db.sql("UPDATE orders SET created_at = now() - interval '31 minutes' WHERE id = ?").param(id).update();
        orders.cancelUnpaid();
        assertThat(stock(5)).isEqualTo(100);
    }

    @Test
    void customersCannotSeeOthersOrdersOrUseAdmin() {
        long id = placeOrder(1, 1);
        String stranger = register();
        assertThat(get("/api/orders/" + id, stranger)).isEqualTo(404);
        assertThat(post("/api/orders/" + id + "/cancel", stranger, null).status()).isEqualTo(404);
        assertThat(get("/api/admin/orders", customer)).isEqualTo(403);
        assertThat(get("/api/orders", null)).isEqualTo(401);
    }

    @Test
    void refusesARealLookingCardAndStoresNothing() {
        long id = placeOrder(1, 1);
        assertThat(pay(id, "x", "5555555555554444").code()).isEqualTo("NOT_A_TEST_CARD");
        assertThat(count("SELECT count(*) FROM payments WHERE order_id = " + id)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"0", "6", "-1"})
    void refusesQuantitiesOutsideOneToFive(int quantity) {
        assertThat(order(1, quantity).code()).isEqualTo("VALIDATION_FAILED");
    }

    @ParameterizedTest
    @CsvSource({"4999, 499", "5000, 0", "5001, 0"})
    void deliveryIsFreeFromFiftyEuro(int subtotal, int delivery) {
        assertThat(OrderService.deliveryFor(subtotal)).isEqualTo(delivery);
    }

    record Reply(int status, Map<String, Object> body) {
        String code() {
            return body == null ? null : (String) body.get("code");
        }
    }

    private String register() {
        return (String) post("/api/auth/register", null,
                Map.of("email", UUID.randomUUID() + "@example.test", "password", "long-enough")).body().get("token");
    }

    private Reply order(long productId, int quantity) {
        return post("/api/orders", customer,
                Map.of("items", List.of(Map.of("productId", productId, "quantity", quantity))));
    }

    private long placeOrder(long productId, int quantity) {
        var reply = order(productId, quantity);
        assertThat(reply.status()).isEqualTo(201);
        return ((Number) reply.body().get("id")).longValue();
    }

    private Reply pay(long orderId, String key, String card) {
        return send("/api/orders/" + orderId + "/payments", customer, Map.of("cardNumber", card), key);
    }

    private Reply post(String path, String token, Object body) {
        return send(path, token, body, null);
    }

    private Reply send(String path, String token, Object body, String key) {
        var request = http.post().uri(path).headers(h -> {
            if (token != null) {
                h.setBearerAuth(token);
            }
            if (key != null) {
                h.set("Idempotency-Key", key);
            }
        });
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        EntityExchangeResult<Map<String, Object>> result = request.exchange()
                .expectBody(new ParameterizedTypeReference<Map<String, Object>>() { }).returnResult();
        return new Reply(result.getStatus().value(), result.getResponseBody());
    }

    private int get(String path, String token) {
        return http.get().uri(path).headers(h -> {
            if (token != null) {
                h.setBearerAuth(token);
            }
        }).exchange().returnResult().getStatus().value();
    }

    private int stock(long productId) {
        return count("SELECT stock FROM products WHERE id = " + productId);
    }

    private int count(String sql) {
        return db.sql(sql).query(Integer.class).single();
    }

    private static <T> List<T> inParallel(int times, Callable<T> task) throws Exception {
        try (var pool = Executors.newFixedThreadPool(times)) {
            var futures = pool.invokeAll(IntStream.range(0, times).mapToObj(i -> task).toList());
            var results = new java.util.ArrayList<T>();
            for (var future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
