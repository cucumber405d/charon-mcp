Feature: Tool registry and policy

  Scenario: Only allowed tools are listed, each with its input schema
    Given tool policy allows only "fs.read"
    And the capabilities provide the tools "fs.read" and "fs.write"
    When the client lists the tools
    Then it sees exactly these tools:
      | fs.read |
    And each listed tool has an input schema

  Scenario: A denied tool cannot be called
    Given tool policy allows only "fs.read"
    And the capabilities provide the tools "fs.read" and "fs.delete"
    When the client calls the tool "fs.delete"
    Then the call is rejected with code -32602 and a message containing "denied by policy"

  Scenario: An unknown tool cannot be called
    Given tool policy allows only "fs.read"
    And the capabilities provide the tools "fs.read" and "fs.write"
    When the client calls the tool "fs.unknown"
    Then the call is rejected with code -32602 and a message containing "Unknown tool"

  Scenario: Two tools with the same name stop the start
    Given tool policy allows only "fs.read"
    And the capabilities provide the tools "fs.read" and "fs.read"
    When the server starts
    Then the start fails with a message containing "Duplicate tool name detected"
