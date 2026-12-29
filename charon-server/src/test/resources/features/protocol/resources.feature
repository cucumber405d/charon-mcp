Feature: Changes of resources

  Background:
    Given a client with a session
    And the sandbox contains "watched/a b.txt"

  Scenario: A subscribed resource changes
    Given the client requests "resources/subscribe" with:
      """
      {"uri": "charon-fs://sandbox/watched/a%20b.txt"}
      """
    And the client listens for messages of the server
    When the file "watched/a b.txt" changes
    Then the client learns that "charon-fs://sandbox/watched/a%20b.txt" has changed

  Scenario: The notification uses the spelling of the client
    Given the client requests "resources/subscribe" with:
      """
      {"uri": "charon-fs://sandbox%2Fwatched%2Fa%20b.txt"}
      """
    And the client listens for messages of the server
    When the file "watched/a b.txt" changes
    Then the client learns that "charon-fs://sandbox%2Fwatched%2Fa%20b.txt" has changed

  Scenario: After unsubscribing there are no more messages
    Given the client requests "resources/subscribe" with:
      """
      {"uri": "charon-fs://sandbox/watched/a%20b.txt"}
      """
    And the client requests "resources/unsubscribe" with:
      """
      {"uri": "charon-fs://sandbox/watched/a%20b.txt"}
      """
    And the client listens for messages of the server
    When the file "watched/a b.txt" changes
    Then the client gets no message about "charon-fs://sandbox/watched/a%20b.txt"

  Scenario: A new file in a new directory changes the list
    Given the client listens for messages of the server
    When the file "new/directory/c.txt" changes
    Then the client receives the notification "notifications/resources/list_changed"

  Scenario: A resource of an unknown kind cannot be subscribed to
    When the client requests "resources/subscribe" with:
      """
      {"uri": "other://a.txt"}
      """
    Then the error code is -32002
