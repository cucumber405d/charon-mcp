Feature: Requests without a session, MCP 2026-07-28

  Every message of the server is validated against the official schema of this revision, too.

  Background:
    Given a client of revision "2026-07-28"

  Scenario: The server describes itself
    When the client requests "server/discover"
    Then the HTTP status is 200
    And the server has assigned no session
    And the result has "2026-07-28" at "/supportedVersions/0"
    And the result has "2025-11-25" at "/supportedVersions/1"
    And the result has "true" at "/capabilities/resources/subscribe"
    And the result has "charon" at "/_meta/io.modelcontextprotocol~1serverInfo/name"

  Scenario: A tool is called without any preparation
    When the client requests "tools/call" with:
      """
      {"name": "ping"}
      """
    Then the HTTP status is 200
    And the response is of type "application/json"
    And the result has "complete" at "/resultType"

  Scenario Outline: Results say how long they may be used again
    When the client requests "<method>"
    Then the result has "<ttl>" at "/ttlMs"
    And the result has "private" at "/cacheScope"

    Examples:
      | method                   | ttl    |
      | server/discover          | 300000 |
      | tools/list               | 300000 |
      | resources/templates/list | 300000 |
      | resources/list           | 0      |
      | prompts/list             | 0      |

  Scenario: Resources, prompts and completion
    Given the sandbox contains "two words.txt"
    When the client requests "resources/read" with:
      """
      {"uri": "charon-fs://sandbox/two%20words.txt"}
      """
    Then the result has "0" at "/ttlMs"
    When the client requests "completion/complete" with:
      """
      {"ref": {"type": "ref/resource", "uri": "charon-fs://{+path}"}, "argument": {"name": "path", "value": "sandbox/tw"}}
      """
    Then the result has "sandbox/two words.txt" at "/completion/values/0"

  Scenario: All pages of a list
    When the client reads all pages of "tools/list"
    Then the names include "test.count" and are unique

  Scenario: A resource that does not exist
    When the client requests "resources/read" with:
      """
      {"uri": "charon-fs://sandbox/missing.txt"}
      """
    Then the error code is -32602

  Scenario Outline: What belongs to a session does not exist any more
    When the client requests "<method>"
    Then the HTTP status is 404
    And the error code is -32601

    Examples:
      | method              |
      | initialize          |
      | ping                |
      | logging/setLevel    |
      | resources/subscribe |
      | no/such/method      |

  Scenario Outline: Headers and body must say the same
    Given the client sends the header "<header>" with "<value>"
    When the client requests "tools/call" with:
      """
      {"name": "ping"}
      """
    Then the HTTP status is 400
    And the error code is -32020

    Examples:
      | header               | value                  |
      | MCP-Protocol-Version | 2025-11-25             |
      | Mcp-Method           | tools/list             |
      | Mcp-Name             | fs.read                |
      | Mcp-Name             | =?base64?ZnMucmVhZA==?= |
      | Mcp-Name             | =?base64?***?=         |

  Scenario Outline: The headers are required
    Given the client leaves out the header "<header>"
    When the client requests "tools/call" with:
      """
      {"name": "ping"}
      """
    Then the HTTP status is 400
    And the error code is -32020

    Examples:
      | header               |
      | MCP-Protocol-Version |
      | Mcp-Method           |
      | Mcp-Name             |

  Scenario: A name can be encoded
    Given the client sends the header "Mcp-Name" with "=?base64?cGluZw==?="
    When the client requests "tools/call" with:
      """
      {"name": "ping"}
      """
    Then the HTTP status is 200

  Scenario: An unknown revision
    Given a client of revision "2999-01-01"
    When the client requests "tools/list"
    Then the HTTP status is 400
    And the error code is -32022

  Scenario Outline: Incomplete or malformed requests
    When the client posts '<body>'
    Then the HTTP status is 400
    And the error code is <code>

    Examples:
      | body                                                                                                                             | code   |
      | {"jsonrpc":"2.0","id":1,"method":"tools/list"}                                                                                   | -32602 |
      | {"jsonrpc":"2.0","id":1,"method":"tools/list","params":{"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28"}}}      | -32602 |
      | [{"jsonrpc":"2.0","id":1,"method":"tools/list"}]                                                                                 | -32600 |

  Scenario: Progress arrives before the result, log messages only on request
    When the client calls the tool "test.count" and asks for progress
    Then the response is of type "text/event-stream"
    And the client receives these messages before the result:
      | Step 1 |
      | Step 2 |
      | Step 3 |

  Scenario: The client asks for log messages
    When the client requests "tools/call" with:
      """
      {"name": "test.count", "_meta": {"io.modelcontextprotocol/logLevel": "debug"}}
      """
    Then the client receives these messages before the result:
      | details   |
      | attention |

  Scenario: Closing the connection cancels the call
    When the client calls the tool "test.wait" and closes the connection
    Then the tool has been cancelled

  Scenario: The client hears about the changes it has asked for
    Given the sandbox contains "watched/modern.txt"
    And the client listens for:
      """
      {"toolsListChanged": true, "promptsListChanged": true, "resourceSubscriptions": ["charon-fs://sandbox%2Fwatched%2Fmodern.txt"]}
      """
    Then the server confirms:
      """
      {"promptsListChanged": true, "resourceSubscriptions": ["charon-fs://sandbox%2Fwatched%2Fmodern.txt"]}
      """
    When the file "watched/modern.txt" changes
    Then the client learns that "charon-fs://sandbox%2Fwatched%2Fmodern.txt" has changed
    When a prompt "added_modern" is added to the prompt directory
    Then the client receives the notification "notifications/prompts/list_changed"

  Scenario: The client hears nothing else
    Given the sandbox contains "watched/other.txt"
    And the client listens for:
      """
      {"promptsListChanged": true}
      """
    When the file "watched/other.txt" changes
    Then the client gets no message about "charon-fs://sandbox/watched/other.txt"

  Scenario: Clients with a session are served at the same time
    When the client requests "tools/list"
    Then the HTTP status is 200
    When a client initializes with version "2025-11-25"
    Then the server has assigned a session

  Scenario: A foreign web page cannot reach the server
    Given the client sends the header "Origin" with "http://evil.example"
    When the client requests "tools/list"
    Then the HTTP status is 403
