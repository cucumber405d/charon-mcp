#!/usr/bin/env bash
# Checks the containers of compose.yaml: one call for each capability
set -euo pipefail

url=${1:-http://localhost:8080}

# call <tool> <arguments> <text the answer must contain>
call() {
  local answer
  answer=$(curl -sS --max-time 60 "$url/mcp" \
    -H 'Content-Type: application/json' -H 'Accept: application/json' \
    -H 'MCP-Protocol-Version: 2026-07-28' -H 'Mcp-Method: tools/call' -H "Mcp-Name: $1" \
    -d '{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"'"$1"'","arguments":'"$2"',"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28","io.modelcontextprotocol/clientCapabilities":{}}}}')
  if [[ $answer != *'"isError":false'* || $answer != *"$3"* ]]; then
    echo "FAILED $1: $answer" >&2
    exit 1
  fi
  echo "ok $1"
}

call ping '{}' ''
call fs.read '{"path":"sandbox/welcome.txt"}' 'Clients of Charon'
call fs.create '{"path":"sandbox/smoke-test-'"$RANDOM$RANDOM"'.txt","content":"written by the smoke test"}' ''
call db.query '{"sql":"SELECT full_name FROM workshop.customer LIMIT 1"}' '***'

printf 'From: beatrice@example.org\r\nTo: dante@example.com\r\nSubject: Smoke test\r\n\r\nWhen is the table ready?\r\n' |
  curl -sS smtp://localhost:3025 --mail-from beatrice@example.org --mail-rcpt dante@example.com --upload-file -
call mail.search '{"subject":"Smoke test"}' 'beatrice@example.org'

curl -sSf "$url/swagger-ui.html" > /dev/null
echo "ok swagger-ui"
