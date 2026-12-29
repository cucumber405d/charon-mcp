Feature: Dangerous tools run only after a person has agreed

  The server asks through the client: with a session while the call waits, in MCP 2026-07-28 with a result after which
  the client repeats the call.

  Scenario: The user agrees during the call
    Given a client with a session that can ask its user
    And the sandbox contains "old.txt"
    And the user will answer "accept"
    When the client requests "tools/call" with:
      """
      {"name": "fs.delete", "arguments": {"path": "sandbox/old.txt"}}
      """
    Then the client was asked "sandbox/old.txt"
    And the result has "false" at "/isError"
    And the sandbox contains no "old.txt"

  Scenario Outline: The user does not agree
    Given a client with a session that can ask its user
    And the sandbox contains "kept.txt"
    And the user will answer "<answer>"
    When the client requests "tools/call" with:
      """
      {"name": "fs.delete", "arguments": {"path": "sandbox/kept.txt"}}
      """
    Then the result has "true" at "/isError"
    And the sandbox still contains "kept.txt"

    Examples:
      | answer  |
      | decline |
      | cancel  |

  Scenario: A client with a session that cannot ask
    Given a client with a session
    And the sandbox contains "kept.txt"
    When the client requests "tools/call" with:
      """
      {"name": "fs.delete", "arguments": {"path": "sandbox/kept.txt"}}
      """
    Then the result has "true" at "/isError"
    And the sandbox still contains "kept.txt"

  Scenario: Without a session the client repeats the call
    Given a client of revision "2026-07-28" that can ask its user
    And the sandbox contains "old.txt"
    When the client requests "tools/call" with:
      """
      {"name": "fs.delete", "arguments": {"path": "sandbox/old.txt"}}
      """
    Then the HTTP status is 200
    And the result has "input_required" at "/resultType"
    And the client was asked "sandbox/old.txt"
    And the sandbox still contains "old.txt"
    When the client repeats "tools/call" with the answer "accept" and:
      """
      {"name": "fs.delete", "arguments": {"path": "sandbox/old.txt"}}
      """
    Then the result has "complete" at "/resultType"
    And the result has "false" at "/isError"
    And the sandbox contains no "old.txt"

  Scenario: An approval cannot be used for another call
    Given a client of revision "2026-07-28" that can ask its user
    And the sandbox contains "old.txt"
    And the sandbox contains "kept.txt"
    When the client requests "tools/call" with:
      """
      {"name": "fs.delete", "arguments": {"path": "sandbox/old.txt"}}
      """
    And the client repeats "tools/call" with the answer "accept" and:
      """
      {"name": "fs.delete", "arguments": {"path": "sandbox/kept.txt"}}
      """
    Then the error code is -32602
    And the sandbox still contains "kept.txt"

  Scenario: A client without a session that cannot ask
    Given a client of revision "2026-07-28"
    When the client requests "tools/call" with:
      """
      {"name": "fs.delete", "arguments": {"path": "sandbox/any.txt"}}
      """
    Then the HTTP status is 400
    And the error code is -32021
