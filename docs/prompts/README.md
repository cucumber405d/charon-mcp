Example prompts shipped with the project

This folder contains example prompt definitions for the MCP prompt system.

Files:
- `fs.summarize_file.yaml` — Summarize a file into up to `maxBullets` bullet points. Expects derived `fileContent`.
- `fs.first_lines.yaml` — Return the first `lines` lines of a file. Expects derived `fileContent`.

Example MCP JSON-RPC calls

1) List available prompts

Request (JSON-RPC 2.0):

{
  "jsonrpc": "2.0",
  "id": 1,
  "method": "prompts/list",
  "params": {}
}

Response (example):

{
  "jsonrpc": "2.0",
  "id": 1,
  "result": {
    "prompts": [
      { "name": "fs.summarize_file", "description": "Summarize a file...", "inputSchema": { ... } },
      { "name": "fs.first_lines", "description": "Return first N lines...", "inputSchema": { ... } }
    ]
  }
}

2) Get prompt messages for `fs.summarize_file`

Request:

{
  "jsonrpc": "2.0",
  "id": 2,
  "method": "prompts/get",
  "params": {
    "name": "fs.summarize_file",
    "arguments": {
      "path": "docs/prompts/sample.txt",
      "maxBullets": 5
    }
  }
}

Response (example):

{
  "jsonrpc": "2.0",
  "id": 2,
  "result": {
    "messages": [
      { "role": "system", "content": "You are a concise file summarizer..." },
      { "role": "user", "content": "Here is the file content (derived):\n..." }
    ]
  }
}

Notes

- `PromptParamResolver` is responsible for deriving `fileContent` from `path` or `uri` before rendering messages.
- Placeholders in templates use `{{var}}` syntax (e.g., `{{fileContent}}`, `{{lines}}`).
