Feature: Tool registry and policy

  Scenario: Only allowed tools are listed, each with its input schema
    Given tool policy allows only "fs.read_file"
    And the capabilities provide the tools "fs.read_file" and "fs.write_file"
    When the client lists the tools
    Then it sees exactly these tools:
      | fs.read_file |
    And each listed tool has an input schema

  Scenario: A denied tool cannot be called
    Given tool policy allows only "fs.read_file"
    And the capabilities provide the tools "fs.read_file" and "fs.delete_file"
    When the client calls the tool "fs.delete_file"
    Then the call is rejected with code -32602 and a message containing "denied by policy"

  Scenario: An unknown tool cannot be called
    Given tool policy allows only "fs.read_file"
    And the capabilities provide the tools "fs.read_file" and "fs.write_file"
    When the client calls the tool "fs.unknown"
    Then the call is rejected with code -32602 and a message containing "Unknown tool"

  Scenario: Two tools with the same name stop the start
    Given tool policy allows only "fs.read_file"
    And the capabilities provide the tools "fs.read_file" and "fs.read_file"
    When the server starts
    Then the start fails with a message containing "Duplicate tool name detected"
