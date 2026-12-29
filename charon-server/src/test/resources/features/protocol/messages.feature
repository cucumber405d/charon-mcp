Feature: JSON-RPC messages

  Background:
    Given a client with a session

  Scenario: A notification is accepted without a body
    When the client posts '{"jsonrpc":"2.0","method":"notifications/unknown"}'
    Then the HTTP status is 202
    And the response has no messages

  Scenario Outline: Invalid messages
    When the client posts '<body>'
    Then the HTTP status is <status>
    And the error code is <code>

    Examples:
      | body                                           | status | code   |
      | {broken                                        | 400    | -32700 |
      | [{"jsonrpc":"2.0","id":1,"method":"ping"}]     | 400    | -32600 |
      | {"jsonrpc":"2.0","id":1}                       | 400    | -32600 |
      | {"jsonrpc":"2.0","id":1,"method":"nope"}       | 200    | -32601 |
      | {"jsonrpc":"2.0","id":1,"method":"tools/call"} | 200    | -32602 |

  Scenario: Lists are delivered in pages
    When the client reads all pages of "tools/list"
    Then the names include "fs.read_file" and are unique

  Scenario: An invalid cursor is refused
    When the client requests "tools/list" with:
      """
      {"cursor": "???"}
      """
    Then the error code is -32602
