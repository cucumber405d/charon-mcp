Feature: Working with files

  Scenario: Create, read, overwrite and delete a file
    When the client calls "fs.create" with {"path": "sandbox/test.md", "content": "Hello MCP"}
    And the client calls "fs.read" with {"path": "sandbox/test.md"}
    Then the result has "Hello MCP" at "/text"
    When the client calls "fs.write" with {"path": "sandbox/test.md", "content": "New"}
    Then the file "sandbox/test.md" contains "New"
    When the client calls "fs.delete" with {"path": "sandbox/test.md"}
    Then the file "sandbox/test.md" does not exist

  Scenario: An existing file is not created again
    Given the file "sandbox/a.txt" with "A"
    When the client calls "fs.create" with {"path": "sandbox/a.txt", "content": "B"}
    Then the call fails with "already exists"
    And the file "sandbox/a.txt" contains "A"

  Scenario: The roots are the top directory
    When the client calls "fs.list" with {"path": "."}
    Then the result has the paths "sandbox/, archive/"

  Scenario: List a directory
    Given the file "sandbox/a.txt" with "A"
    And the file "sandbox/docs/b.txt" with "B"
    When the client calls "fs.list" with {"path": "sandbox"}
    Then the result has the paths "sandbox/a.txt, sandbox/docs/"

  Scenario: Details of a file
    Given the file "archive/cv.md" with "1234"
    When the client calls "fs.stat" with {"path": "archive/cv.md"}
    Then the result has "4" at "/size"
    And the result has "text/markdown" at "/mimeType"
    And the result has "charon-fs://archive/cv.md" at "/uri"

  Scenario: Binary files are left to the resources
    Given the binary file "sandbox/cv.pdf"
    When the client calls "fs.read" with {"path": "sandbox/cv.pdf"}
    Then the call fails with "not UTF-8 text"

  Scenario: Move a file
    Given the file "sandbox/a.txt" with "A"
    And the file "sandbox/docs/b.txt" with "B"
    When the client calls "fs.move" with {"from": "sandbox/a.txt", "to": "sandbox/docs/c.txt"}
    Then the file "sandbox/docs/c.txt" contains "A"
    And the file "sandbox/a.txt" does not exist

  Scenario: Moving never overwrites
    Given the file "sandbox/a.txt" with "A"
    And the file "sandbox/b.txt" with "B"
    When the client calls "fs.move" with {"from": "sandbox/a.txt", "to": "sandbox/b.txt"}
    Then the call fails with "already exists"
    And the file "sandbox/b.txt" contains "B"
