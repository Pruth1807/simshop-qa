package com.simshop.qa.db;

import static com.simshop.qa.support.Catalogue.CASE;
import static com.simshop.qa.support.Catalogue.STARTER;
import static com.simshop.qa.support.Catalogue.line;
import static com.simshop.qa.support.Shop.APPROVED;
import static com.simshop.qa.support.Shop.DECLINED;
import static org.assertj.core.api.Assertions.assertThat;

import com.simshop.qa.support.Catalogue;
import com.simshop.qa.support.Db;
import com.simshop.qa.support.Shop;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Reads what was really stored. Each query looks for rows that break a rule, so the right answer is none. */
@DisplayName("Stored data")
class LedgerDbTest {

    private static Shop customer;
    private static int paid;

    @BeforeAll
    static void makeOrdersInEveryState() {
        Catalogue.restock();
        customer = Shop.newCustomer();
        paid = customer.placeOrder(line(CASE, 2), line(STARTER, 1));
        customer.pay(paid, DECLINED);
        customer.pay(paid, APPROVED).then().statusCode(200);
        customer.placeOrder(line(STARTER, 1));
        customer.cancel(customer.placeOrder(line(STARTER, 1)));
        int shipped = customer.placeOrder(line(STARTER, 1));
        customer.pay(shipped, APPROVED);
        Shop.admin().ship(shipped);
        int refunded = customer.placeOrder(line(STARTER, 1));
        customer.pay(refunded, APPROVED);
        Shop.admin().refund(refunded).then().statusCode(200);
    }

    @Test
    void theApiAndTheDatabaseAgree() {
        var row = Db.query("SELECT status, total_cents FROM orders WHERE id = ?", paid).getFirst();
        assertThat(row).containsEntry("status", "PAID").containsEntry("total_cents", 4497);
        assertThat(Db.query("SELECT status, card_last4 FROM payments WHERE order_id = ? ORDER BY id", paid))
                .extracting(r -> r.get("status") + " " + r.get("card_last4"))
                .containsExactly("DECLINED 0002", "APPROVED 4242");
    }

    @Test
    void everyTotalMatchesItsItems() {
        assertThat(Db.query("""
                SELECT o.id FROM orders o JOIN order_items i ON i.order_id = o.id
                GROUP BY o.id
                HAVING o.subtotal_cents <> sum(i.quantity * i.unit_price_cents)
                    OR o.total_cents <> o.subtotal_cents
                       + CASE WHEN o.subtotal_cents >= 5000 THEN 0 ELSE 499 END
                """)).isEmpty();
    }

    @Test
    void paidOrdersHaveOneFullPaymentAndUnpaidOrdersHaveNone() {
        assertThat(Db.query("""
                SELECT o.id, o.status, count(p.id) AS payments, sum(p.amount_cents) AS charged
                FROM orders o LEFT JOIN payments p ON p.order_id = o.id AND p.status = 'APPROVED'
                GROUP BY o.id
                HAVING CASE WHEN o.status IN ('PAID', 'SHIPPED', 'REFUNDED')
                            THEN count(p.id) <> 1 OR sum(p.amount_cents) <> o.total_cents
                            ELSE count(p.id) <> 0 END
                """)).isEmpty();
    }

    @Test
    void passwordsAreHashed() {
        assertThat(Db.query("SELECT id FROM users WHERE password_hash !~ '^\\$2[aby]\\$\\d\\d\\$.{53}$'")).isEmpty();
    }
}
