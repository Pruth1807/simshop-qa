# Test strategy

## What could hurt most

Tests go where a fault would cost money, leak data or stop a sale. Everything else gets lighter cover.

| Risk | Where it is tested | Why there |
| --- | --- | --- |
| A customer is charged twice | API with parallel requests, Playwright with a lost response, database check | Needs races and network faults that a normal click-through never produces |
| More is sold than is in stock | API with parallel requests, database check | Same reason |
| One customer sees another's order | API | Every role and endpoint can be covered in milliseconds |
| Wrong total or delivery fee | API at the €49.99 and €50.00 boundary, Cucumber | The rule matters to the business, so it is also written in plain English |
| An order moves to a state it should not | API, every state and action pair | 16 forbidden moves are too many for the UI |
| The checkout page breaks | Cucumber with Selenium, Playwright in three browsers | Only a browser can show this |
| Someone using a screen reader cannot buy | Playwright with axe | Automated rules find common faults, not all of them |

## Who does what

| Suite | Tools | Covers |
| --- | --- | --- |
| `app/src/test` | JUnit, Testcontainers | Developer checks inside the app |
| `tests-java` API | REST Assured, JUnit | Rules, permissions, errors, response shape |
| `tests-java` database | JDBC, SQL | That stored orders, payments and stock agree with each other |
| `tests-java` UI | Selenium, Cucumber, page objects | Business journeys, readable by a product owner |
| `tests-playwright` | Playwright, TypeScript, axe | Network faults, browser differences, mobile, accessibility |
| `tests-load` | JMeter | That 20 customers can buy at once without errors or long waits |

Selenium and Playwright share only the basic purchase. The Playwright suite focuses on faults it can create by controlling network traffic.

## Rules for the tests

- Each test creates its own customer, so tests do not depend on each other or on order.
- Setup goes through the API. The UI is only used for what the test is about.
- Tests never sleep. They wait for a condition.
- Stock is reset through the admin API before a run. Run one suite at a time against one copy of the app, because both change stock.
- Tests read the database but never write to it.

## Do the tests work?

A passing suite proves little on its own. `scripts/prove-tests.sh` plants one bug at a time, runs the suite that should notice, and fails if the bug gets through. The bugs are in [`mutants`](../mutants).

## Known gaps

- Sending the same new order twice makes two unpaid orders. Only payment is protected against repeats. The extra order expires after 30 minutes.
- The 30 minute expiry is tested inside the app, where the clock can be controlled.
- The load test runs on a shared GitHub machine, so its limits catch big slowdowns, not small ones.
- There is no limit on sign-in attempts. That is out of scope for the demo.
