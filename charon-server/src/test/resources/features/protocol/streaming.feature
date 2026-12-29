Feature: Messages of the server during and between requests

  Background:
    Given a client with a session

  Scenario: A call without messages is answered with plain JSON
    When the client requests "tools/call" with:
      """
      {"name": "ping"}
      """
    Then the response is of type "application/json"

  Scenario: Progress and log messages arrive before the result
    When the client calls the tool "test.count" and asks for progress
    Then the response is of type "text/event-stream"
    And the client receives these messages before the result:
      | Step 1    |
      | Step 2    |
      | Step 3    |
      | attention |
    And the result has "counted" at "/content/0/text"

  Scenario: The client chooses the log level
    When the client requests "logging/setLevel" with:
      """
      {"level": "error"}
      """
    And the client requests "tools/call" with:
      """
      {"name": "test.count"}
      """
    Then the response is of type "application/json"

  Scenario: A client that accepts only JSON gets only the result
    Given the client accepts only JSON
    When the client calls the tool "test.count" and asks for progress
    Then the response is of type "application/json"
    And the result has "counted" at "/content/0/text"

  Scenario: A cancelled call gets no response
    When the client calls the tool "test.wait" and cancels the call
    Then no message is a response

  Scenario: The client learns about new prompts
    Given the client listens for messages of the server
    When a prompt "added" is added to the prompt directory
    Then the client receives the notification "notifications/prompts/list_changed"
