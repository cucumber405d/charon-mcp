Feature: Finding out what the database contains

  Background:
    Given the workshop database

  Scenario: The released schemas
    When the client calls "db.list_schemas" with {}
    Then the result has "workshop" at "/schemas/0/name"
    And the result has "6" at "/schemas/0/tables"

  Scenario: Tables with their meaning
    When the client calls "db.list_tables" with {"schema": "workshop"}
    Then the result has "workshop.customer" at "/tables/0/name"
    And the result has "People who have ordered at least once" at "/tables/0/description"

  Scenario: Another schema is unknown
    When the client calls "db.list_tables" with {"schema": "pg_catalog"}
    Then the call fails with "Unknown schema"

  Scenario: Structure and meaning of a table
    When the client calls "db.describe_table" with {"table": "workshop.customer_order"}
    Then the result has "заказ" at "/synonyms/2"
    And the result has "id" at "/primaryKey/0"
    And the result has "workshop.customer" at "/foreignKeys/0/references"
    And the result has "in_progress" at "/columns/2/allowedValues/1"

  Scenario: Personal data is marked
    When the client calls "db.describe_table" with {"table": "customer"}
    Then the result has "email" at "/columns/2/name"
    And the result has "true" at "/columns/2/pii"

  Scenario: Sample rows hide personal data
    When the client calls "db.sample_rows" with {"table": "customer", "rows": 2}
    Then the result has "***" at "/rows/0/1"
    And the result has "true" at "/truncated"
    And the result contains "Berlin"
    And the result does not contain "example.com"
