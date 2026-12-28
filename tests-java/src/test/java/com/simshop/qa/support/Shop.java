package com.simshop.qa.support;

import static io.restassured.RestAssured.given;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

/** The shop's REST API, as one user sees it. Calls return the raw response, so tests decide what is right. */
public final class Shop {
    public static final String APPROVED = "4242424242424242";
    public static final String DECLINED = "4000000000000002";
    public static final String NO_FUNDS = "4000000000009995";

    private static Shop admin;

    /** What sign-in returned. The UI tests use it to start signed in. */
    public final String session;
    private final String token;

    private Shop(String session, String token) {
        this.session = session;
        this.token = token;
    }

    public static Shop guest() {
        return new Shop(null, null);
    }

    public static Shop newCustomer() {
        return signedIn(guest().register(newEmail(), "long-enough"), 201);
    }

    public static synchronized Shop admin() {
        if (admin == null) {
            admin = signedIn(guest().login(Config.ADMIN_EMAIL, Config.ADMIN_PASSWORD), 200);
        }
        return admin;
    }

    public static String newEmail() {
        return "qa-" + UUID.randomUUID() + "@example.test";
    }

    private static Shop signedIn(Response response, int expected) {
        response.then().statusCode(expected);
        return new Shop(response.asString(), response.path("token"));
    }

    public RequestSpecification request() {
        var request = given().baseUri(Config.BASE_URL).filter(new AllureRestAssured());
        return token == null ? request : request.header("Authorization", "Bearer " + token);
    }

    private Response post(String path, Object body) {
        return request().contentType(ContentType.JSON).body(body).post(path);
    }

    public Response register(String email, String password) {
        return post("/api/auth/register", Map.of("email", email, "password", password));
    }

    public Response login(String email, String password) {
        return post("/api/auth/login", Map.of("email", email, "password", password));
    }

    public record Line(int productId, int quantity) {
    }

    public Response order(Line... lines) {
        return post("/api/orders", Map.of("items", List.of(lines)));
    }

    public int placeOrder(Line... lines) {
        return order(lines).then().statusCode(201).extract().path("id");
    }

    public Response getOrder(int id) {
        return request().get("/api/orders/{id}", id);
    }

    public String statusOf(int id) {
        return getOrder(id).then().statusCode(200).extract().path("status");
    }

    public Response pay(int orderId, String card, String key) {
        return request().contentType(ContentType.JSON).header("Idempotency-Key", key)
                .body(Map.of("cardNumber", card)).post("/api/orders/{id}/payments", orderId);
    }

    public Response pay(int orderId, String card) {
        return pay(orderId, card, UUID.randomUUID().toString());
    }

    public Response cancel(int orderId) {
        return request().post("/api/orders/{id}/cancel", orderId);
    }

    public Response ship(int orderId) {
        return request().post("/api/admin/orders/{id}/ship", orderId);
    }

    public Response refund(int orderId) {
        return request().post("/api/admin/orders/{id}/refund", orderId);
    }

    public Response setStock(int productId, Object stock) {
        return request().contentType(ContentType.JSON).body(Map.of("stock", stock))
                .put("/api/admin/products/{id}/stock", productId);
    }

    public Product product(String sku) {
        return List.of(request().get("/api/products").then().statusCode(200).extract().as(Product[].class)).stream()
                .filter(p -> p.sku().equals(sku)).findFirst().orElseThrow();
    }

    public int stock(String sku) {
        return product(sku).stock();
    }

    public record Product(int id, String sku, String name, String description, String category,
                          int priceCents, int stock) {
    }

    /** Sends the same call many times at once and returns every response. */
    public static List<Response> atOnce(int times, Callable<Response> call) throws Exception {
        try (var pool = Executors.newFixedThreadPool(times)) {
            var responses = new ArrayList<Response>();
            for (var future : pool.invokeAll(IntStream.range(0, times).mapToObj(i -> call).toList())) {
                responses.add(future.get());
            }
            return responses;
        }
    }
}
