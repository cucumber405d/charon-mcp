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
      { "name": "fs.summarize_file", "description": "Summarize a file...", "arguments": [ { "name": "path", "description": "...", "required": true }, ... ] },
      { "name": "fs.first_lines", "description": "Return first N lines...", "arguments": [ ... ] }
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
      "maxBullets": "5"
    }
  }
}

Response (example):

{
  "jsonrpc": "2.0",
  "id": 2,
  "result": {
    "messages": [
      { "role": "user", "content": { "type": "text", "text": "You are a concise file summarizer..." } },
      { "role": "user", "content": { "type": "text", "text": "Here is the file content (derived):\n..." } }
    ]
  }
}

Notes

- `FsArgumentResolver` derives `fileContent` from `path` and `resourceText` from `uri` before the messages are rendered.
  Every capability can bring its own `ArgumentResolver`.
- MCP transmits arguments as strings; they are converted to the types in `inputSchema` and then validated against it.
- MCP knows only the roles `user` and `assistant`. A template with the role `system` is sent as `user`.
- Placeholders in templates use `{{var}}` syntax (e.g., `{{fileContent}}`, `{{lines}}`).
