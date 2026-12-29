Feature: Querying the database

  Background:
    Given the workshop database

  Scenario: A question about revenue
    When the client queries:
      """
      select c.city, sum(t.total) as revenue
      from order_total t join customer c on c.id = t.customer_id
      where t.status <> 'cancelled'
      group by c.city order by revenue desc
      """
    Then the rows are [["Berlin", 1830.00], ["Munich", 1230.00], ["Hamburg", 374.50]]

  Scenario: Values are passed as parameters
    When the client calls "db.query" with {"sql": "select name from product where list_price < ? order by name", "parameters": ["200"]}
    Then the rows are [["Ash stool"], ["Wall mirror"]]

  Scenario: The number of rows is limited
    When the client calls "db.query" with {"sql": "select id from customer order by id", "maxRows": 2}
    Then the rows are [[1], [2]]
    And the result has "true" at "/truncated"

  Scenario: Personal data is masked
    When the client queries:
      """
      select full_name, lower(email) from customer where city = 'Hamburg'
      """
    Then the rows are [["***", "***"]]

  Scenario Outline: Only reading is allowed
    When the client calls "db.query" with {"sql": "<sql>"}
    Then the call fails with "<reason>"

    Examples:
      | sql                                              | reason               |
      | delete from customer                             | Only SELECT          |
      | select 1; drop table workshop.customer           | Exactly one          |
      | select pg_sleep(60)                              | not allowed          |
      | select * from pg_shadow                          | Unknown table        |

  Scenario: An error of the database helps the model
    When the client calls "db.query" with {"sql": "select prise from product"}
    Then the call fails with 'column "prise" does not exist'

  Scenario: The plan of a query
    When the client calls "db.explain" with {"sql": "select * from customer_order where customer_id = ?", "parameters": ["1"]}
    Then the result contains "customer_order"
