Feature: Sandbox file operations

  Scenario: Create, read and delete a file in the sandbox
    Given an empty sandbox
    When I create a file "test.md" with content "Hello MCP"
    And I read the file "test.md"
    Then the content should be "Hello MCP"
    When I delete the file "test.md"
    Then the file "test.md" should not exist

  Scenario: Prevent path traversal outside sandbox
    When I try to read file "../secret.txt"
    Then access should be denied
    
  Scenario: Overwrite existing file
    Given a file "note.txt" with content "Old"
    When I overwrite the file "note.txt" with content "New"
    And I read the file "note.txt"
    Then the content should be "New"  
    
  Scenario: Reject file larger than max size
    When I try to create a file "big.txt" larger than allowed size
    Then access should be denied
    And the file "big.txt" should not exist

  Scenario: List files in sandbox root
    Given a file "a.txt" with content "A"
    And a file "b.txt" with content "B"
    When I list files in the sandbox root
    Then I should see files "a.txt" and "b.txt"

  Scenario: Deny a file with a forbidden extension
    When I try to create a file "evil.exe" with content "MZ"
    Then access should be denied
    And the file "evil.exe" should not exist

  Scenario: Deny reading through a symbolic link that points outside the sandbox
    Given a symbolic link "link" in the sandbox pointing to a directory outside with file "secret.txt"
    When I try to read file "link/secret.txt"
    Then access should be denied
