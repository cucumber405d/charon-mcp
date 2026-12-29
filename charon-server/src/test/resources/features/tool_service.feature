Feature: ToolService tool registry and policy

  Scenario: List tools returns only allowed tools and includes inputSchema
    Given tool policy allows only "fs.read_file"
    And tool schema service returns a schema for "fs.read_file"
    And tool schema service returns a schema for "fs.write_file"
    And the registry has tools "fs.read_file" and "fs.write_file"
    When I request tools from ToolService
    Then I should get 1 tool
    And the returned tool names should be:
      | fs.read_file |
    And each returned tool should have input schema

  Scenario: getAllowedToolOrThrow rejects denied tool
    Given tool policy allows only "fs.read_file"
    And the registry has tools "fs.read_file" and "fs.delete_file"
    When I request allowed tool "fs.delete_file"
    Then an IllegalArgumentException should be thrown with message containing "denied by policy"

  Scenario: getAllowedToolOrThrow rejects unknown tool
    Given tool policy allows only "fs.read_file"
    And the registry has tools "fs.read_file"
    When I request allowed tool "fs.unknown"
    Then an IllegalArgumentException should be thrown with message containing "Unknown tool"

  Scenario: ToolService fails on duplicate tool names
    Given tool policy allows only "fs.read_file"
    And there are two tools with the same name "fs.read_file"
    When I create ToolService with duplicate tools
    Then an IllegalStateException should be thrown with message containing "Duplicate tool name detected"
