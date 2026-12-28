# SimShop

[![Tests](https://github.com/Pruth1807/simshop-qa/actions/workflows/tests.yml/badge.svg)](https://github.com/Pruth1807/simshop-qa/actions/workflows/tests.yml) [Latest test reports](https://pruth1807.github.io/simshop-qa/)

A small phone plan and accessory store, built as a realistic system to test. It has a web page, a REST API and a PostgreSQL database.

It comes with two automated test suites, and a script that plants bugs in the app to check that the tests catch them.

Every push runs all of it in GitHub Actions and publishes the reports. A public copy of the shop comes next.

## Run it

You need Docker.

```sh
docker compose up --build --wait
```

- Shop: http://localhost:8080
- API docs: http://localhost:8080/swagger-ui.html
- Admin sign-in: `admin@simshop.test` / `local-admin-password` (local only)

`docker compose down -v` stops it and clears the data.

## Run the tests

Start the app first. Run one suite at a time, because both change the shop's stock.

**Java:** REST Assured for the API, SQL checks on the database, and Selenium with Cucumber for the web pages. Needs Java 21, Maven and Chrome.

```sh
cd tests-java
mvn test                            # everything
mvn test -Dtest='*ApiTest'          # API only
HEADLESS=false mvn test -Dtest=CucumberTest   # watch the browser
```

The Cucumber report is written to `tests-java/target/cucumber.html`.

**Playwright:** TypeScript tests for network faults, accessibility, mobile and other browsers. Needs Node 22.

```sh
cd tests-playwright
npm ci
npx playwright install
npm test
npx playwright show-report
```

**Load test:** JMeter sends 20 customers through the whole purchase for a minute. The run fails on any error, or if 95% of requests for any step are not answered within 200 ms.

```sh
cd tests-load
mvn verify
python3 check_results.py
```

The JMeter dashboard is written to `tests-load/target/jmeter/reports/checkout/index.html`.

**The app's own tests** start their own PostgreSQL, so they only need Docker: `cd app && mvn test`.

## Check that the tests catch bugs

```sh
scripts/prove-tests.sh
```

This plants the 11 bugs in [`mutants`](mutants) one at a time, such as overselling the last item or charging twice after a lost reply. It fails unless the test written for each bug is the one that notices it. It takes about five minutes and does not change your files.

## Read more

- [Test strategy](docs/test-strategy.md): what is tested where, and why
- [Scope and business rules](docs/scope.md)

## Built with

Java 21, Spring Boot 4.2, PostgreSQL 17, plain JavaScript, JUnit 6, REST Assured 7, Selenium 4, Cucumber 8, Playwright, axe and JMeter.
