Feature: The catalog explains the data

  Background:
    Given the workshop database

  Scenario Outline: Tables are found by the words people use
    When the client calls "db.search_catalog" with {"query": "<words>"}
    Then the result has "<table>" at "/matches/0/table"

    Examples:
      | words                          | table                   |
      | client                         | workshop.customer       |
      | клиенты                        | workshop.customer       |
      | Which orders are in progress?  | workshop.customer_order |
      | revenue per month              | workshop.order_total    |
      | what is left in the warehouse  | workshop.stock          |

  Scenario: Nothing fits
    When the client calls "db.search_catalog" with {"query": "weather"}
    Then the result contains "\"matches\":[]"

  Scenario: Statistics, joins and samples of a table
    When the client calls "db.describe_table" with {"table": "customer_order"}
    Then the result has "5" at "/estimatedRows"
    And the result has "delivered" at "/columns/2/statistics/frequentValues/0"
    And the result contains "customer_order.customer_id = customer.id"
    And the result contains "order_item.order_id = customer_order.id"
    And the result has "delivered" at "/samples/0/status"

  Scenario: Joins that only the YAML file knows
    When the client calls "db.describe_table" with {"table": "order_total"}
    Then the result has "order_total.customer_id = customer.id" at "/joins/0/condition"

  Scenario: The catalog contains no personal data
    When the client calls "db.describe_table" with {"table": "customer"}
    Then the result has "***" at "/samples/0/email"
    And the result does not contain "example.com"
    And the result does not contain "Lindt"
    And the result does not contain "1984"

  Scenario: A table as a resource
    When the client reads "db://workshop/order_total"
    Then the result has "text/markdown" at "/0/mimeType"
    And the result contains "Value of the order"
    And the result has "application/json" at "/1/mimeType"

  Scenario: A schema as a resource
    When the client reads "db://workshop"
    Then the result contains "`workshop.product` (table): Things the workshop makes"

  Scenario: A question becomes a prompt with the meaning of the tables
    When the client gets the prompt "db.text_to_sql" with {"question": "Wie viel Umsatz hatten wir pro Stadt?"}
    Then the result contains "Wie viel Umsatz hatten wir pro Stadt?"
    And the result contains "workshop.order_total"
    And the result contains "PERSONAL DATA, masked"
    And the result does not contain "example.com"

  Scenario: Explaining a table
    When the client gets the prompt "db.explain_table" with {"table": "workshop.stock"}
    Then the result contains "Finished pieces in the warehouse"
