Feature: Limits of the access to files

  Scenario Outline: Paths outside the roots
    When the client calls "fs.read" with {"path": "<path>"}
    Then access is denied

    Examples:
      | path                      |
      | sandbox/../../secret.txt  |
      | sandbox/../archive/a.txt  |
      | /etc/hosts.txt            |

  Scenario: An unknown root
    When the client calls "fs.read" with {"path": "../secret.txt"}
    Then the call fails with "must start with one of the roots sandbox, archive"

  Scenario: A link that points outside
    Given the link "sandbox/link" to a directory outside with the file "secret.txt"
    When the client calls "fs.read" with {"path": "sandbox/link/secret.txt"}
    Then access is denied

  Scenario: A forbidden file type
    When the client calls "fs.create" with {"path": "sandbox/evil.exe", "content": "MZ"}
    Then access is denied
    And the file "sandbox/evil.exe" does not exist

  Scenario: A move cannot change to a forbidden type
    Given the file "sandbox/a.txt" with "echo"
    When the client calls "fs.move" with {"from": "sandbox/a.txt", "to": "sandbox/a.sh"}
    Then access is denied
    And the file "sandbox/a.txt" contains "echo"

  Scenario: Too large
    When the client creates "sandbox/big.txt" with more than the allowed size
    Then access is denied
    And the file "sandbox/big.txt" does not exist

  Scenario Outline: A read-only root cannot be changed
    Given the file "archive/a.txt" with "A"
    And the file "sandbox/b.txt" with "B"
    When the client calls "<tool>" with <arguments>
    Then the call fails with "read-only"
    And the file "archive/a.txt" contains "A"
    And the file "sandbox/b.txt" contains "B"

    Examples:
      | tool      | arguments                                          |
      | fs.create | {"path": "archive/n.txt", "content": "x"}          |
      | fs.write  | {"path": "archive/a.txt", "content": "x"}          |
      | fs.delete | {"path": "archive/a.txt"}                          |
      | fs.move   | {"from": "archive/a.txt", "to": "sandbox/c.txt"}   |
      | fs.move   | {"from": "sandbox/b.txt", "to": "archive/c.txt"}   |
