Feature: Lifecycle and sessions of MCP 2025-11-25

  Scenario Outline: The revision is negotiated
    When a client initializes with version "<requested>"
    Then the HTTP status is 200
    And the server has assigned a session
    And the result has "<agreed>" at "/protocolVersion"
    And the result has "charon" at "/serverInfo/name"

    Examples:
      | requested  | agreed     |
      | 2025-11-25 | 2025-11-25 |
      | 2025-06-18 | 2025-06-18 |
      | 1999-01-01 | 2025-11-25 |

  Scenario: A request without a session is refused
    When the client requests "tools/list"
    Then the HTTP status is 400

  Scenario: An unknown session is not found
    Given the client sends the header "Mcp-Session-Id" with "unknown"
    When the client requests "tools/list"
    Then the HTTP status is 404

  Scenario: A session ends when the client deletes it
    Given a client with a session
    When the client ends the session
    Then the HTTP status is 204
    When the client requests "ping"
    Then the HTTP status is 404

  Scenario: Ending the session stops a running call
    Given a client with a session
    When the client calls the tool "test.wait" and ends the session
    Then no message is a response

  Scenario: The version header must match the negotiated revision
    Given a client with a session
    And the client sends the header "MCP-Protocol-Version" with "1999-01-01"
    When the client requests "ping"
    Then the HTTP status is 400

  Scenario: Without a version header the negotiated revision applies
    Given a client with a session
    And the client leaves out the header "MCP-Protocol-Version"
    When the client requests "ping"
    Then the HTTP status is 200

  Scenario: A foreign web page cannot reach the server
    Given the client sends the header "Origin" with "http://evil.example"
    When a client initializes with version "2025-11-25"
    Then the HTTP status is 403

  Scenario: DNS rebinding does not help a foreign web page
    Given the client sends the origin of the server itself
    When a client initializes with version "2025-11-25"
    Then the HTTP status is 403
    And the error code is -32600

  Scenario: The MCP Inspector in the browser can reach the server
    Given the client sends the header "Origin" with "http://localhost:6274"
    When a client initializes with version "2025-11-25"
    Then the HTTP status is 200
