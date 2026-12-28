Feature: Buying from the shop
  Customers pay €4.99 for delivery, or nothing when they spend €50 or more.

  @smoke
  Scenario: A new customer creates an account and buys an item
    Given I am a guest
    And I add "Clear phone case" to my cart 2 times
    When I create an account from the cart
    And I place the order
    Then the order is "Pending payment" and costs "€34.97"
    When I pay with card "4242 4242 4242 4242"
    Then the order is "Paid" and costs "€34.97"

  Scenario Outline: Delivery is free from €50
    Given I am signed in as a new customer
    And my cart holds <items>
    When I place the order
    Then the order is "Pending payment" and costs "<total>"

    Examples:
      | items                                 | total  | note                      |
      | 1 "Unlimited" and 1 "Clear phone case" | €54.98 | €49.99 plus delivery      |
      | 2 "Everyday 50 GB" and 1 "Starter 10 GB" | €50.00 | exactly €50, so delivered free |

  Scenario Outline: A declined card can be replaced
    Given I am signed in as a new customer
    And I have an unpaid order
    When I pay with card "<card>"
    Then I see the error "<message>"
    When I pay with card "4242 4242 4242 4242"
    Then the order is "Paid"

    Examples:
      | card                | message                              |
      | 4000 0000 0000 0002 | Your card was declined.              |
      | 4000 0000 0000 9995 | Your card has insufficient funds.    |

  Scenario: A customer cancels an unpaid order
    Given I am signed in as a new customer
    And I have an unpaid order
    When I cancel the order
    Then the order is "Cancelled"
    And I can no longer pay

  Scenario: A customer can buy at most five of one item
    Given I am a guest
    When I add "Starter 10 GB" to my cart 6 times
    Then I am told "You can order at most 5 of these"
    And my cart shows 5 items
