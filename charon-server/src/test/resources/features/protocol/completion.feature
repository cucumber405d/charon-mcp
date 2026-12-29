Feature: Argument completion

  Background:
    Given a client with a session
    And the sandbox contains "docs/report.md"
    And the sandbox contains "docs/readme.md"

  Scenario: Directories are completed first
    When the client requests "completion/complete" with:
      """
      {"ref": {"type": "ref/resource", "uri": "mcp://fs/{path}"}, "argument": {"name": "path", "value": "do"}}
      """
    Then the result has "docs/" at "/completion/values/0"

  Scenario: Files in a directory
    When the client requests "completion/complete" with:
      """
      {"ref": {"type": "ref/resource", "uri": "mcp://fs/{path}"}, "argument": {"name": "path", "value": "docs/re"}}
      """
    Then the result has "docs/readme.md" at "/completion/values/0"
    And the result has "docs/report.md" at "/completion/values/1"
    And the result has "2" at "/completion/total"

  Scenario: Paths outside the sandbox give no suggestions
    When the client requests "completion/complete" with:
      """
      {"ref": {"type": "ref/resource", "uri": "mcp://fs/{path}"}, "argument": {"name": "path", "value": "../"}}
      """
    Then the result has "0" at "/completion/total"

  Scenario: An unknown prompt is refused
    When the client requests "completion/complete" with:
      """
      {"ref": {"type": "ref/prompt", "name": "nope"}, "argument": {"name": "path", "value": ""}}
      """
    Then the error code is -32602
