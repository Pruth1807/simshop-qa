package com.simshop;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Stands in for a card processor. Only the published test cards work: any other number is
 * refused before it is stored, so nobody can leave a real card number in this demo.
 */
@Component
class PaymentGateway {

    record Result(boolean approved, String declineReason) {
    }

    private static final Map<String, Result> TEST_CARDS = Map.of(
            "4242424242424242", new Result(true, null),
            "4000000000000002", new Result(false, "CARD_DECLINED"),
            "4000000000009995", new Result(false, "INSUFFICIENT_FUNDS"));

    Result charge(String cardNumber) {
        var result = TEST_CARDS.get(cardNumber);
        if (result == null) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NOT_A_TEST_CARD",
                    "This is a demo. Use one of the listed test cards, never a real one");
        }
        return result;
    }
}
