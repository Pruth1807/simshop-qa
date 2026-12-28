package com.simshop.qa.api;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

import com.simshop.qa.support.Config;
import com.simshop.qa.support.Shop;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Accounts")
class AccountApiTest {

    @Test
    @Tag("smoke")
    void newCustomerCanSignInWithAnyLetterCase() {
        String email = Shop.newEmail();
        Shop.guest().register(email, "long-enough").then()
                .statusCode(201).body("role", equalTo("CUSTOMER")).body("token", notNullValue())
                .body("$", not(hasKey("password")));
        Shop.guest().login(email.toUpperCase(Locale.ROOT), "long-enough").then()
                .statusCode(200).body("email", equalTo(email));
    }

    @Test
    void oneEmailGetsOneAccount() {
        String email = Shop.newEmail();
        Shop.guest().register(email, "long-enough").then().statusCode(201);
        Shop.guest().register(email.toUpperCase(Locale.ROOT), "long-enough").then()
                .statusCode(409).body("code", equalTo("EMAIL_TAKEN"));
    }

    @ParameterizedTest(name = "{0} characters gives {1}")
    @CsvSource({"7, 400", "8, 201", "64, 201", "65, 400"})
    void passwordLengthLimits(int length, int status) {
        Shop.guest().register(Shop.newEmail(), "x".repeat(length)).then().statusCode(status);
    }

    @ParameterizedTest(name = "\"{0}\"")
    @CsvSource({"''", "not-an-email", "two@@example.test"})
    void refusesBadEmails(String email) {
        Shop.guest().register(email, "long-enough").then()
                .statusCode(400).body("code", equalTo("VALIDATION_FAILED")).body("fields.email", notNullValue());
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() {
        var wrong = Shop.guest().login(Config.ADMIN_EMAIL, "wrong-password").then().statusCode(401).extract();
        Shop.guest().login(Shop.newEmail(), "wrong-password").then()
                .statusCode(401)
                .body("code", equalTo("BAD_CREDENTIALS"))
                .body("detail", equalTo(wrong.path("detail")));
    }
}
