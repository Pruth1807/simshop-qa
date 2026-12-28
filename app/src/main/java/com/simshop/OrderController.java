package com.simshop;

import com.simshop.OrderService.Line;
import com.simshop.OrderService.Order;
import com.simshop.OrderService.Payment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OrderController {

    record OrderLine(@NotNull Long productId, @NotNull @Min(1) @Max(5) Integer quantity) {
    }

    record NewOrder(@NotEmpty @Size(max = 20) List<@Valid @NotNull OrderLine> items) {
    }

    record NewPayment(@NotNull @Pattern(regexp = "\\d{16}", message = "must be 16 digits") String cardNumber) {
    }

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    Order place(@AuthenticationPrincipal Jwt user, @Valid @RequestBody NewOrder body) {
        return orders.place(userId(user),
                body.items().stream().map(i -> new Line(i.productId(), i.quantity())).toList());
    }

    @GetMapping("/api/orders")
    List<Order> mine(@AuthenticationPrincipal Jwt user) {
        return orders.listFor(userId(user));
    }

    @GetMapping("/api/orders/{id}")
    Order get(@AuthenticationPrincipal Jwt user, @PathVariable long id) {
        return orders.get(userId(user), id);
    }

    @PostMapping("/api/orders/{id}/cancel")
    Order cancel(@AuthenticationPrincipal Jwt user, @PathVariable long id) {
        return orders.cancel(userId(user), id);
    }

    /** A declined card is a normal outcome, so it returns 200 with status DECLINED. */
    @PostMapping("/api/orders/{id}/payments")
    Payment pay(@AuthenticationPrincipal Jwt user, @PathVariable long id,
                @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody NewPayment body) {
        if (key.isBlank() || key.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be 1 to 100 characters");
        }
        return orders.pay(userId(user), id, key, body.cardNumber());
    }

    @GetMapping("/api/admin/orders")
    List<Order> all() {
        return orders.listAll();
    }

    @PostMapping("/api/admin/orders/{id}/ship")
    Order ship(@PathVariable long id) {
        return orders.ship(id);
    }

    @PostMapping("/api/admin/orders/{id}/refund")
    Order refund(@PathVariable long id) {
        return orders.refund(id);
    }

    private static long userId(Jwt user) {
        return Long.parseLong(user.getSubject());
    }
}
