# Scope of the app under test

SimShop sells phone plans and accessories. It is small on purpose, but every rule below is one that real shops get wrong, so each gives the test suites something worth checking.

## Rules

| Area | Rule |
| --- | --- |
| Accounts | Emails are unique and ignore case. Passwords have 8 to 64 characters. A session lasts 2 hours. |
| Basket | 1 to 20 different products, 1 to 5 of each, no product listed twice. |
| Delivery | €4.99, or free when the subtotal is €50.00 or more. |
| Stock | Placing an order takes stock straight away. It never goes below zero, even when buyers compete for the last item. |
| All or nothing | If one item is out of stock, no order is made and no stock is taken. |
| Payment | A declined card leaves the order open for another try. An order is charged at most once. |
| Repeated requests | The same `Idempotency-Key` returns the first payment. Reusing it with a different card gives 409. |
| Expiry | An order left unpaid for 30 minutes is cancelled and its stock is returned. |
| Privacy | Someone else's order gives 404. Only the last four card digits are stored, and only test cards are accepted. |

## Order states

| From | Action | To | Stock |
| --- | --- | --- | --- |
| Pending payment | Customer pays | Paid | No change |
| Pending payment | Customer cancels, or 30 minutes pass | Cancelled | Returned |
| Paid | Admin ships | Shipped | No change |
| Paid | Admin refunds | Refunded | Returned |

Any other move gives 409 with code `INVALID_ORDER_STATE`.

## Test cards

| Number | Result |
| --- | --- |
| 4242424242424242 | Approved |
| 4000000000000002 | Declined, `CARD_DECLINED` |
| 4000000000009995 | Declined, `INSUFFICIENT_FUNDS` |

## API contract

The running app serves the full contract at `/swagger-ui.html` and `/v3/api-docs`. Business errors are problem documents (RFC 9457) with a stable `code` field.

## Out of scope

Real payments, emails, password reset, delivery addresses and rate limiting.
