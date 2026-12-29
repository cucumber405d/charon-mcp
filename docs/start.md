# Start

Commands to build, run and try Charon.

## Requirements

- JDK 25
- Nothing else: Maven comes with the wrapper (`./mvnw`, on Windows `mvnw.cmd`)

## Build and test

```bash
./mvnw clean verify
```

The jar is `charon-server/target/charon-server-0.3.0-SNAPSHOT.jar`.

Besides unit tests the build runs the Cucumber scenarios, the architecture rules (ArchUnit), the MCP schema contract
test and a JaCoCo coverage gate. Reports:

| Report | Path |
|---|---|
| Test results | `charon-*/target/surefire-reports/` |
| Coverage | `charon-mcp-core/target/site/jacoco/index.html`, `charon-server/target/site/jacoco/index.html` |
| Cucumber | `charon-server/target/cucumber/*.html` |

## Run

Start from the project root, so that the default paths resolve:

```bash
mkdir -p data/sandbox
java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
# or, without building a jar:
./mvnw -pl charon-server spring-boot:run   # runs with the repository root as working directory
```

The server listens on `http://localhost:8080`. Check it:

```bash
curl -s http://localhost:8080/actuator/health
```

## Configuration

All settings are in `charon-server/src/main/resources/application.yml`; the important ones can be set from the environment.

| Variable | Default | Meaning |
|---|---|---|
| `MCP_SANDBOX_ROOT` | `./data/sandbox` | Directory the file tools work in (must exist) |
| `MCP_PROMPTS_DIR` | `./docs/prompts` | Directory with YAML prompt templates |
| `MCP_ALLOWED_ORIGINS` | MCP Inspector on `localhost:6274` | Web pages that may call `/mcp` (comma-separated); other origins get `403` |
| `MCP_AUTH_MODE` | `none` | `none`, `api-key` or `oauth` |
| `MCP_API_KEY` | — | Single API key (mode `api-key`) |
| `MCP_API_KEYS` | — | Several API keys, comma-separated (mode `api-key`) |
| `MCP_USER_NAME` | `mcp-user` | Login for the OAuth flow (mode `oauth`) |
| `MCP_USER_PASSWORD` | `change-me` | Password for that login: set your own |

Example on Windows (Git Bash):

```bash
export MCP_SANDBOX_ROOT=D:/appa/mcp-sandbox
export MCP_PROMPTS_DIR=D:/appa/mcp/prompts
java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
```

Sessions end after 30 minutes without use (`mcp.http.session-timeout`); the client then gets `404` and initializes again.

Which file types the file tools may touch is set in `application.yml` under `mcp.sandbox.allowed-extensions`
(default: `txt`, `md`, `json`, `pdf`). Files with other extensions or without one are refused.

Verbose logging of Charon (method, id and session of each request), routing, content negotiation and security:

```bash
java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar --spring.profiles.active=debug
```

## Try it with curl

```bash
echo "hello charon" > data/sandbox/hello.txt

# Every request except initialize needs the session id from the response header
SID=$(curl -s -D - -o /dev/null http://localhost:8080/mcp \
  -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -d '{"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"curl","version":"1"}}}' \
  | tr -d '\r' | awk 'tolower($1)=="mcp-session-id:" {print $2}')

curl -s -X POST http://localhost:8080/mcp \
  -H "Mcp-Session-Id: $SID" \
  -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"fs.read_file","arguments":{"path":"hello.txt"}}}'
```

More calls: [`examples/json-rpc.md`](examples/json-rpc.md).

## Security modes

**`none`** (default): `/mcp` is open. For local work only.

**`api-key`**: every request to `/mcp` needs the key as a Bearer token.

```bash
MCP_AUTH_MODE=api-key MCP_API_KEY=my-secret java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar

curl -s -X POST http://localhost:8080/mcp \
  -H "Authorization: Bearer my-secret" \
  -H "Content-Type: application/json" -H "Accept: application/json" \
  -d '{"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"curl","version":"1"}}}'
```

Without a key or with a wrong one the answer is `401`.

**`oauth`**: Charon is its own OAuth 2.1 authorization server. A client gets a JWT through the authorization code
flow with PKCE (login form at `/login`) and sends it as a Bearer token. Discovery:

- `http://localhost:8080/.well-known/oauth-authorization-server`
- `http://localhost:8080/.well-known/oauth-protected-resource`

The registered public client is `mcp-inspector` with the redirect URIs `http://localhost:6274/oauth/callback` and
`.../callback/debug`, scopes `openid`, `profile`, `mcp`.

```bash
MCP_AUTH_MODE=oauth MCP_USER_PASSWORD=my-password java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
```

The signing key is generated at start, so tokens become invalid after a restart.

## Connect a client

**MCP Inspector** (the reference test client):

```bash
npx @modelcontextprotocol/inspector
```

In the browser choose the transport *Streamable HTTP* and the URL `http://localhost:8080/mcp`. In mode `oauth` the
Inspector runs the login flow itself with the client id `mcp-inspector`.

**Claude Code** (not tested yet):

```bash
claude mcp add --transport http charon http://localhost:8080/mcp
```

## Monitoring

| Endpoint | Content |
|---|---|
| `/actuator/health` | Health |
| `/actuator/info` | Build info |
| `/actuator/prometheus` | Metrics for Prometheus |
| `/actuator/mappings` | All HTTP routes |
