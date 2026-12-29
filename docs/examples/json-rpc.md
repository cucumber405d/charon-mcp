# MCP JSON-RPC examples (curl)

The examples use revision 2025-11-25 with a session. For 2026-07-28 see [Try it with curl](../start.md#try-it-with-curl).

Below are example curl commands that call the MCP endpoint at `/mcp` using JSON-RPC requests.
Each request includes the `Content-Type` and `Accept` headers and, except for `initialize`, the `Mcp-Session-Id` header with the id from the response to `initialize`.

1) initialize

```bash
curl -sS -i -X POST http://localhost:8080/mcp \
  -H "Content-Type: application/json" \
  -H "Accept: application/json, text/event-stream" \
  -d '{
    "jsonrpc": "2.0",
    "id": 1,
    "method": "initialize",
    "params": {
      "protocolVersion": "2025-11-25",
      "capabilities": {},
      "clientInfo": { "name": "curl", "version": "1" }
    }
  }'
```

The response header `Mcp-Session-Id` contains the session id: `SID=<id>`.

2) prompts/list

```bash
curl -sS -X POST http://localhost:8080/mcp \
  -H "Content-Type: application/json" \
  -H "Accept: application/json, text/event-stream" \
  -H "Mcp-Session-Id: $SID" \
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
  -H "Accept: application/json, text/event-stream" \
  -H "Mcp-Session-Id: $SID" \
  -d '{
    "jsonrpc": "2.0",
    "id": 3,
    "method": "prompts/get",
    "params": {
      "name": "fs.first_lines",
      "arguments": { "path": "sandbox/hello.txt", "lines": "5" }
    }
  }'
```

4) tools/call: search the files

```bash
curl -sS -X POST http://localhost:8080/mcp \
  -H "Content-Type: application/json" \
  -H "Accept: application/json, text/event-stream" \
  -H "Mcp-Session-Id: $SID" \
  -d '{
    "jsonrpc": "2.0",
    "id": 4,
    "method": "tools/call",
    "params": {
      "name": "fs.search",
      "arguments": { "path": "sandbox", "glob": "**/*.txt", "text": "charon" }
    }
  }'
```

5) resources/subscribe: messages about changes arrive on the event stream of the session

```bash
curl -sS -X POST http://localhost:8080/mcp \
  -H "Content-Type: application/json" \
  -H "Accept: application/json, text/event-stream" \
  -H "Mcp-Session-Id: $SID" \
  -d '{
    "jsonrpc": "2.0",
    "id": 5,
    "method": "resources/subscribe",
    "params": { "uri": "charon-fs://sandbox/hello.txt" }
  }'

curl -sSN http://localhost:8080/mcp -H "Accept: text/event-stream" -H "Mcp-Session-Id: $SID"
```

These examples assume the server runs on `http://localhost:8080` and that the prompt definitions exist (for example in `docs/prompts/`).
