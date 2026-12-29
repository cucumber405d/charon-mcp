# MCP JSON-RPC examples (curl)

Below are example curl commands that call the MCP endpoint at `/mcp` using JSON-RPC requests.
Each request includes the `Content-Type` and `Accept` headers and a `Mcp-Session-Id` header as used by the existing examples.

1) initialize

```bash
curl -sS -X POST http://localhost:8080/mcp \
  -H "Content-Type: application/json" \
  -H "Accept: application/json" \
  -H "Mcp-Session-Id: example-session-1" \
  -d '{
    "jsonrpc": "2.0",
    "id": 1,
    "method": "initialize",
    "params": {}
  }'
```

2) prompts/list

```bash
curl -sS -X POST http://localhost:8080/mcp \
  -H "Content-Type: application/json" \
  -H "Accept: application/json" \
  -H "Mcp-Session-Id: example-session-1" \
  -d '{
    "jsonrpc": "2.0",
    "id": 2,
    "method": "prompts/list",
    "params": {}
  }'
```

3) prompts/get (with `arguments`)

```bash
curl -sS -X POST http://localhost:8080/mcp \
  -H "Content-Type: application/json" \
  -H "Accept: application/json" \
  -H "Mcp-Session-Id: example-session-1" \
  -d '{
    "jsonrpc": "2.0",
    "id": 3,
    "method": "prompts/get",
    "params": {
      "name": "fs.first_lines",
      "arguments": { "path": "docs/prompts/sample.txt", "lines": "5" }
    }
  }'
```

These examples assume the server runs on `http://localhost:8080` and that the prompt definitions exist (for example in `docs/prompts/`).
