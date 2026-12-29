Feature: Changing the database

  Background:
    Given the workshop database

  Scenario: Rows are added, changed and deleted
    When the client calls "db.execute" with {"sql": "insert into order_item values (4, 9, 3, ?, 200)", "parameters": ["1"]}
    Then the result has "1" at "/changedRows"
    When the client executes:
      """
      update order_item i set quantity = i.quantity + 1 where order_id = 4 and line = 9
      """
    Then the result has "1" at "/changedRows"
    When the client queries:
      """
      select quantity from order_item where order_id = 4 and line = 9
      """
    Then the rows are [[2]]
    When the client executes:
      """
      delete from order_item where order_id = 4 and line = 9
      """
    Then the result has "1" at "/changedRows"

  Scenario: A statement that changes too many rows is undone
    When the client executes:
      """
      update stock set reorder_at = 99
      """
    Then the call fails with "Nothing was changed: the statement affects 4 rows, allowed are 2"
    When the client queries:
      """
      select count(*) from stock where reorder_at = 99
      """
    Then the rows are [[0]]

  Scenario Outline: What the role or a constraint does not allow
    When the client executes:
      """
      <sql>
      """
    Then the call fails with "<message>"

    Examples:
      | sql                                                                | message           |
      | update product set list_price = 0 where id = 1                     | permission denied |
      | update stock set quantity = -1 where product_id = 1                | stock_quantity    |
      | update customer set city = 'x' where email = 'ada.lindt@example.com' | cannot be read    |

  Scenario: The query tool still only reads
    When the client queries:
      """
      delete from order_item
      """
    Then the call fails with "Only SELECT is allowed"

  Scenario: Personal data can be corrected without seeing it
    When the client calls "db.execute" with {"sql": "update customer set email = ? where id = 4", "parameters": ["deniz.aksoy@example.com"]}
    Then the result has "1" at "/changedRows"
