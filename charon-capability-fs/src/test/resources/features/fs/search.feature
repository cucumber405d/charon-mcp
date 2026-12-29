Feature: Searching files

  Background:
    Given the file "sandbox/cv.md" with "# CV\nJava and Spring\nMore java"
    And the file "sandbox/docs/letter.txt" with "Dear team"
    And the file "sandbox/docs/old/letter.md" with "Dear Java team"
    And the file "archive/plan.md" with "nothing"
    And the file "sandbox/script.sh" with "java -jar"

  Scenario: By name in all roots
    When the client calls "fs.search" with {"glob": "*.md"}
    Then the result has the paths "sandbox/cv.md, sandbox/docs/old/letter.md, archive/plan.md"
    And the result has "false" at "/truncated"

  Scenario: By path below a directory
    When the client calls "fs.search" with {"path": "sandbox", "glob": "docs/**/letter.*"}
    Then the result has the paths "sandbox/docs/letter.txt, sandbox/docs/old/letter.md"

  Scenario: By text, only in allowed files
    When the client calls "fs.search" with {"text": "JAVA"}
    Then the result has the paths "sandbox/cv.md, sandbox/cv.md, sandbox/docs/old/letter.md"

  Scenario: A match names the line
    When the client calls "fs.search" with {"glob": "cv.md", "text": "spring"}
    Then the result has "2" at "/matches/0/line"
    And the result has "Java and Spring" at "/matches/0/snippet"

  Scenario: The number of matches is limited
    When the client calls "fs.search" with {"text": "java", "glob": "cv.md", "maxResults": 1}
    Then the result has the paths "sandbox/cv.md"
    And the result has "true" at "/truncated"

  Scenario: Text is not a regular expression
    When the client calls "fs.search" with {"text": "J.va"}
    Then the result has the paths ""

  Scenario: The client cancels the search
    Given the client has cancelled the call
    When the client calls "fs.search" with {"text": "java"}
    Then the call is cancelled
