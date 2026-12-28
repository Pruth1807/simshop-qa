Feature: Running the shop

  Scenario: An admin ships a paid order and the customer sees it
    Given I am signed in as a new customer
    And I have a paid order
    When an admin ships that order
    And I open that order
    Then the order is "Shipped"

  Scenario: A sold out product cannot be bought
    Given I am signed in as the admin
    When I set the stock of "USB-C fast charger" to 0
    And I open the shop
    Then "USB-C fast charger" is out of stock
