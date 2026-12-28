package com.simshop;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class OrderService {

    static final int FREE_DELIVERY_FROM_CENTS = 5000;
    static final int DELIVERY_CENTS = 499;

    enum Status { PENDING_PAYMENT, PAID, SHIPPED, CANCELLED, REFUNDED }

    record Line(long productId, int quantity) {
    }

    record Item(long productId, String productName, int quantity, int unitPriceCents) {
    }

    record Payment(long id, String status, String declineReason, int amountCents, String cardLast4,
                   Instant createdAt) {
    }

    record Order(long id, Status status, int subtotalCents, int deliveryCents, int totalCents,
                 Instant createdAt, List<Item> items, List<Payment> payments) {
    }

    record OrderRow(long id, long userId, Status status, int subtotalCents, int deliveryCents,
                    int totalCents, Instant createdAt) {
    }

    private record Priced(String name, int priceCents) {
    }

    private final JdbcClient db;
    private final PaymentGateway gateway;
    private final SimShopProperties props;

    OrderService(JdbcClient db, PaymentGateway gateway, SimShopProperties props) {
        this.db = db;
        this.gateway = gateway;
        this.props = props;
    }

    static int deliveryFor(int subtotalCents) {
        return subtotalCents >= FREE_DELIVERY_FROM_CENTS ? 0 : DELIVERY_CENTS;
    }

    /** Creates an order and takes its stock, or does neither. */
    @Transactional
    Order place(long userId, List<Line> lines) {
        Set<Long> distinct = lines.stream().map(Line::productId).collect(Collectors.toSet());
        if (distinct.size() != lines.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DUPLICATE_PRODUCT", "List each product only once");
        }
        // Rows are locked in one fixed order, so two overlapping orders cannot deadlock.
        List<Item> items = lines.stream()
                .sorted(Comparator.comparingLong(Line::productId))
                .map(this::reserve)
                .toList();
        int subtotal = items.stream().mapToInt(i -> i.unitPriceCents() * i.quantity()).sum();
        int delivery = deliveryFor(subtotal);
        long id = db.sql("""
                INSERT INTO orders (user_id, status, subtotal_cents, delivery_cents, total_cents)
                VALUES (?, 'PENDING_PAYMENT', ?, ?, ?) RETURNING id
                """).params(userId, subtotal, delivery, subtotal + delivery).query(Long.class).single();
        for (Item item : items) {
            db.sql("""
                    INSERT INTO order_items (order_id, product_id, product_name, quantity, unit_price_cents)
                    VALUES (?, ?, ?, ?, ?)
                    """).params(id, item.productId(), item.productName(), item.quantity(), item.unitPriceCents())
                    .update();
        }
        return load(row(id, false));
    }

    private Item reserve(Line line) {
        // Checking and taking stock in one statement is what stops two buyers getting the last item.
        return db.sql("""
                UPDATE products SET stock = stock - :quantity
                WHERE id = :id AND stock >= :quantity
                RETURNING name, price_cents
                """).param("quantity", line.quantity()).param("id", line.productId())
                .query(Priced.class).optional()
                .map(p -> new Item(line.productId(), p.name(), line.quantity(), p.priceCents()))
                .orElseThrow(() -> {
                    boolean exists = db.sql("SELECT count(*) FROM products WHERE id = ?")
                            .param(line.productId()).query(Integer.class).single() > 0;
                    return exists
                            ? ApiException.conflict("OUT_OF_STOCK",
                                    "Not enough stock for product " + line.productId())
                            : ApiException.notFound("Product " + line.productId());
                });
    }

    /** Repeating a request with the same key returns the first result and charges nothing more. */
    @Transactional
    Payment pay(long userId, long orderId, String idempotencyKey, String cardNumber) {
        OrderRow order = owned(userId, orderId, true);
        String last4 = cardNumber.substring(cardNumber.length() - 4);
        var earlier = db.sql("SELECT * FROM payments WHERE order_id = ? AND idempotency_key = ?")
                .params(orderId, idempotencyKey).query(Payment.class).optional();
        if (earlier.isPresent()) {
            if (!earlier.get().cardLast4().equals(last4)) {
                throw ApiException.conflict("IDEMPOTENCY_KEY_REUSED",
                        "This key was already used with a different card");
            }
            return earlier.get();
        }
        require(order, Status.PENDING_PAYMENT, "paid");
        var result = gateway.charge(cardNumber);
        var payment = db.sql("""
                INSERT INTO payments (order_id, idempotency_key, status, decline_reason, amount_cents, card_last4)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING *
                """).params(orderId, idempotencyKey, result.approved() ? "APPROVED" : "DECLINED",
                        result.declineReason(), order.totalCents(), last4)
                .query(Payment.class).single();
        if (result.approved()) {
            setStatus(orderId, Status.PAID);
        }
        return payment;
    }

    @Transactional
    Order cancel(long userId, long orderId) {
        return moveTo(owned(userId, orderId, true), Status.PENDING_PAYMENT, Status.CANCELLED, "cancelled");
    }

    @Transactional
    Order ship(long orderId) {
        return moveTo(row(orderId, true), Status.PAID, Status.SHIPPED, "shipped");
    }

    @Transactional
    Order refund(long orderId) {
        return moveTo(row(orderId, true), Status.PAID, Status.REFUNDED, "refunded");
    }

    /** Skips rows that a payment is holding, so an order is never cancelled while it is being paid. */
    @Scheduled(fixedDelayString = "PT1M")
    @Transactional
    public void cancelUnpaid() {
        db.sql("""
                SELECT id FROM orders
                WHERE status = 'PENDING_PAYMENT' AND created_at < now() - make_interval(secs => ?)
                ORDER BY id FOR UPDATE SKIP LOCKED
                """).param((double) props.paymentWindow().toSeconds()).query(Long.class).list()
                .forEach(id -> moveTo(row(id, true), Status.PENDING_PAYMENT, Status.CANCELLED, "cancelled"));
    }

    @Transactional(readOnly = true)
    Order get(long userId, long orderId) {
        return load(owned(userId, orderId, false));
    }

    @Transactional(readOnly = true)
    List<Order> listFor(long userId) {
        return db.sql("SELECT * FROM orders WHERE user_id = ? ORDER BY id DESC LIMIT 50").param(userId)
                .query(OrderRow.class).list().stream().map(this::load).toList();
    }

    @Transactional(readOnly = true)
    List<Order> listAll() {
        return db.sql("SELECT * FROM orders ORDER BY id DESC LIMIT 50")
                .query(OrderRow.class).list().stream().map(this::load).toList();
    }

    private Order moveTo(OrderRow order, Status from, Status to, String verb) {
        require(order, from, verb);
        setStatus(order.id(), to);
        if (to == Status.CANCELLED || to == Status.REFUNDED) {
            db.sql("SELECT product_id, quantity FROM order_items WHERE order_id = ? ORDER BY product_id")
                    .param(order.id()).query(Line.class).list()
                    .forEach(l -> db.sql("UPDATE products SET stock = stock + ? WHERE id = ?")
                            .params(l.quantity(), l.productId()).update());
        }
        return load(row(order.id(), false));
    }

    private static void require(OrderRow order, Status expected, String verb) {
        if (order.status() != expected) {
            throw ApiException.conflict("INVALID_ORDER_STATE",
                    "An order that is " + order.status() + " cannot be " + verb);
        }
    }

    private void setStatus(long orderId, Status status) {
        db.sql("UPDATE orders SET status = ?, updated_at = now() WHERE id = ?")
                .params(status.name(), orderId).update();
    }

    private OrderRow row(long orderId, boolean lock) {
        return db.sql("SELECT * FROM orders WHERE id = ?" + (lock ? " FOR UPDATE" : "")).param(orderId)
                .query(OrderRow.class).optional().orElseThrow(() -> ApiException.notFound("Order"));
    }

    /** Someone else's order looks the same as one that does not exist. */
    private OrderRow owned(long userId, long orderId, boolean lock) {
        OrderRow order = row(orderId, lock);
        if (order.userId() != userId) {
            throw ApiException.notFound("Order");
        }
        return order;
    }

    private Order load(OrderRow o) {
        var items = db.sql("SELECT * FROM order_items WHERE order_id = ? ORDER BY product_id")
                .param(o.id()).query(Item.class).list();
        var payments = db.sql("SELECT * FROM payments WHERE order_id = ? ORDER BY id")
                .param(o.id()).query(Payment.class).list();
        return new Order(o.id(), o.status(), o.subtotalCents(), o.deliveryCents(), o.totalCents(),
                o.createdAt(), items, payments);
    }
}
