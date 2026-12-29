# Start

Commands to build, run and try Charon.

## Requirements

- JDK 25
- Nothing else: Maven comes with the wrapper (`./mvnw`, on Windows `mvnw.cmd`)
- Optional: Docker for the demo database and the tests against PostgreSQL. Without it these tests are skipped; another
  server can be named with `CHARON_TEST_POSTGRES=jdbc:postgresql://localhost/postgres?user=…&password=…` (a superuser; the
  tests create a database of their own and the role `charon_reader`)

## Build and test

```bash
./mvnw clean verify
```

The jar is `charon-server/target/charon-server-0.3.0-SNAPSHOT.jar`.

The module `charon-e2e` starts the jar and tests it with the MCP Java SDK and the MCP Inspector; the Inspector test needs
Node.js and is skipped without it. For a faster build without these tests: `./mvnw verify -pl '!charon-e2e'`.

Besides unit tests the build runs the Cucumber scenarios, the architecture rules (ArchUnit), the MCP schema contract
test and a JaCoCo coverage gate. Reports:

| Report | Path |
|---|---|
| Test results | `charon-*/target/surefire-reports/` |
| Coverage | `charon-mcp-core/target/site/jacoco/index.html`, `charon-server/target/site/jacoco/index.html` |
| Cucumber | `charon-server/target/cucumber/*.html`, `charon-capability-fs/target/cucumber/fs.html` |
| E2E | `charon-e2e/target/failsafe-reports/` |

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
curl -s http://localhost:8080/readyz
```

### In a container

```bash
./mvnw -Pimage package -pl charon-server -am -DskipTests   # builds ghcr.io/cucumber405d/charon-mcp for the local Docker (Jib)
docker compose up -d --wait                                # with the demo database and a mail server for tests
./demo/smoke-test.sh                                       # one call for each capability
```

[`compose.yaml`](../compose.yaml) is for trying out: no login, known passwords, ports open only for this computer. For your own
use:

```bash
docker run -p 127.0.0.1:8080:8080 -v charon-data:/charon/data \
  -e MCP_AUTH_MODE=api-key -e MCP_API_KEY=my-secret ghcr.io/cucumber405d/charon-mcp:0.3.0-SNAPSHOT
```

- The server runs as user 10001, not as root. A directory of the host mounted at `/charon/data` must be writable for that user.
- `/charon/data` holds what must survive: the files of the clients (`sandbox`) and the signing key (`keys`).
- `/actuator` listens only inside the container. For Prometheus set `MCP_MANAGEMENT_ADDRESS=0.0.0.0` and do not publish port 8081
  to the outside.
- Telemetry over OTLP is off in the image: `MANAGEMENT_TRACING_ENABLED=true`, `MANAGEMENT_OTLP_METRICS_EXPORT_ENABLED=true`.

## Configuration

All settings are in `charon-server/src/main/resources/application.yml`; the important ones can be set from the environment.

| Variable | Default | Meaning |
|---|---|---|
| `MCP_SANDBOX_ROOT` | `./data/sandbox` | Directory of the root `sandbox`, in which clients may read and write files (must exist) |
| `MCP_PROMPTS_DIR` | `./docs/prompts` | Directory with YAML prompt templates |
| `MCP_PUBLIC_URL` | `http://localhost:8080` | Address under which clients reach the server, without a path; OAuth tokens name it |
| `MCP_ALLOWED_ORIGINS` | MCP Inspector on `localhost:6274` | Web pages that may call `/mcp` (comma-separated); other origins get `403` |
| `MCP_MANAGEMENT_PORT` | `8081` | Port of `/actuator` |
| `MCP_MANAGEMENT_ADDRESS` | `127.0.0.1` | Address on which `/actuator` listens |
| `MCP_DB_ENABLED` | `false` | `true` switches the database tools on |
| `MCP_DB_URL` | `jdbc:postgresql://localhost:5433/workshop` | PostgreSQL database |
| `MCP_DB_USER`, `MCP_DB_PASSWORD` | `charon_reader`, — | A role that has only the right to read |
| `MCP_DB_SCHEMAS` | `public` | Released schemas, comma-separated |
| `MCP_DB_CATALOG_DIR` | — | Directory with YAML files that explain the tables and mark personal data |
| `MCP_DB_WRITE_ENABLED` | `false` | `true` adds the tool `db.execute` |
| `MCP_DB_WRITE_USER`, `MCP_DB_WRITE_PASSWORD` | — | A second role, which may change the tables meant for it |
| `MCP_APPROVAL_RISKS` | `DESTRUCTIVE` | Tools with these risk levels run only after the user of the client has agreed; `DESTRUCTIVE,WRITE` asks before every change, empty never |
| `MCP_APPROVAL_TOOLS` | — | Further tools that need approval, e.g. `fs.write` |
| `MCP_AUTH_MODE` | `none` | `none`, `api-key` or `oauth` |
| `MCP_API_KEY` | — | Single API key (mode `api-key`) |
| `MCP_API_KEYS` | — | Several API keys, comma-separated (mode `api-key`) |
| `MCP_API_KEY_SCOPES` | `*` (all) | What callers with an API key may do, e.g. `files:read` (mode `api-key`) |
| `MCP_JWT_KEY_FILE` | `./data/keys/jwt-signing.json` | Key that signs the tokens, created if missing; keep it secret (mode `oauth`) |
| `MCP_TRUSTED_CLIENT_HOSTS` | — | Hosts whose clients need no registration, comma-separated; `*` stands for all (mode `oauth`) |
| `MCP_USER_NAME` | `mcp-user` | Login for the OAuth flow (mode `oauth`) |
| `MCP_USER_PASSWORD` | `change-me` | Password for that login: set your own |

Example on Windows (Git Bash):

```bash
export MCP_SANDBOX_ROOT=D:/appa/mcp-sandbox
export MCP_PROMPTS_DIR=D:/appa/mcp/prompts
java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
```

Sessions end after 30 minutes without use (`mcp.http.session-timeout`); the client then gets `404` and initializes again.

### Approval

`fs.delete`, `db.execute` and `mail.send` run only after the user of the client has agreed. The client must support *elicitation* for
that; one that does not cannot use these tools. If yours asks before every tool call on its own, you can switch
the question of the server off with `MCP_APPROVAL_RISKS=`, except for `mail.send`. The answers are in the log `charon.audit`.

### Files

Settings under `charon.capabilities.fs` in `application.yml`:

```yaml
charon:
  capabilities:
    fs:
      enabled: true              # false: no file tools and resources
      roots:                     # paths start with the name: archive/2026/plan.md
        sandbox:
          path: ./data/sandbox
          writable: true
        archive:
          path: D:/documents     # without writable: read-only
      max-file-size: 10MB
      allowed-extensions: txt, md, json, pdf   # all other files are refused
      watch: true                # tell clients about changed files
```

### Database

A demo database, the "workshop" with customers, orders, products and stock, is in `demo/workshop`:

```bash
docker compose -f demo/workshop/compose.yaml up -d

MCP_DB_ENABLED=true MCP_DB_PASSWORD=charon-demo MCP_DB_SCHEMAS=workshop MCP_DB_CATALOG_DIR=demo/workshop/catalog \
  java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
```

Then try the prompt `db.text_to_sql` with a question such as "What was our revenue per city?" in your client.

For a database of your own create a role that can only read (`demo/workshop/migrations/V3__reader.sql` shows how) and
describe the tables in a file like `demo/workshop/catalog/workshop.yaml`. Mark every column with personal data with
`pii: true`; without a mark only the name of the column decides. Run `ANALYZE` once, so that
the catalog has statistics. More limits are in `application.yml` under
`charon.capabilities.db`.

`db.execute` runs one `INSERT`, `UPDATE` or `DELETE` that the user has approved. It is off by default and needs a second role;
give it only the tables a model may change (`demo/workshop/migrations/V5__writer.sql`). In the demo:
`MCP_DB_WRITE_ENABLED=true MCP_DB_WRITE_USER=charon_writer MCP_DB_WRITE_PASSWORD=charon-demo`. A statement that changes more
than 100 rows (`charon.capabilities.db.write.max-rows`) is undone.

### Mail

A mailbox over IMAP, off by default:

```bash
MCP_MAIL_ENABLED=true MCP_MAIL_IMAP_HOST=imap.example.com MCP_MAIL_USER=me@example.com MCP_MAIL_PASSWORD=my-app-password \
  MCP_MAIL_FOLDERS=INBOX,Sent java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
```

Clients see only the folders in `MCP_MAIL_FOLDERS`. Use an app password if your provider offers one; a login with OAuth is not
supported. The connection is encrypted (`TLS`, port 993); `MCP_MAIL_IMAP_SECURITY=STARTTLS` for port 143.

| To write | Settings |
|---|---|
| `mail.create_draft` | `MCP_MAIL_DRAFTS_ENABLED=true`, `MCP_MAIL_DRAFTS_FOLDER` as it is called on your server |
| `mail.send` | `MCP_MAIL_SEND_ENABLED=true`, `MCP_MAIL_SMTP_HOST`, `MCP_MAIL_ALLOWED_RECIPIENTS=@example.com,ada@example.org` (`*`: everybody) |

The sender is `MCP_MAIL_FROM`, by default the user name. Every call of `mail.send` needs the approval of the user, whatever
`MCP_APPROVAL_RISKS` says.

Verbose logging of Charon (method, id and session of each request), routing, content negotiation and security:

```bash
java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar --spring.profiles.active=debug
```

## Try it with curl

```bash
echo "hello charon" > data/sandbox/hello.txt

# Revision 2026-07-28: every request stands for itself, the headers repeat method and name
curl -s http://localhost:8080/mcp \
  -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -H "MCP-Protocol-Version: 2026-07-28" -H "Mcp-Method: tools/call" -H "Mcp-Name: fs.read" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"fs.read","arguments":{"path":"sandbox/hello.txt"},"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28","io.modelcontextprotocol/clientCapabilities":{}}}}'

# Revision 2025-11-25: every request except initialize needs the session id from the response header
SID=$(curl -s -D - -o /dev/null http://localhost:8080/mcp \
  -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -d '{"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"curl","version":"1"}}}' \
  | tr -d '\r' | awk 'tolower($1)=="mcp-session-id:" {print $2}')

curl -s -X POST http://localhost:8080/mcp \
  -H "Mcp-Session-Id: $SID" \
  -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"fs.read","arguments":{"path":"sandbox/hello.txt"}}}'
```

Or in the browser: start the server with

```bash
MCP_API_DOCS_ENABLED=true MCP_ALLOWED_ORIGINS=http://localhost:8080 java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
```

and open `http://localhost:8080/swagger-ui.html`. Choose an example and enter the headers it names. The page and `/openapi.json`
show the tools of the server to everybody who can reach it, also in the modes with a login; therefore they are off by default.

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

Without a key or with a wrong one the answer is `401`. With `MCP_API_KEY_SCOPES=files:read` the key can read files, but
not change them.

**`oauth`**: Charon is its own OAuth 2.1 authorization server. A client gets a JWT through the authorization code
flow with PKCE (login form at `/login`) and sends it as a Bearer token. Discovery:

- `http://localhost:8080/.well-known/oauth-authorization-server`
- `http://localhost:8080/.well-known/oauth-protected-resource`

The registered public client is `mcp-inspector` with the redirect URIs `http://localhost:6274/oauth/callback` and
`.../callback/debug` (`mcp.auth.oauth.redirect-uris`), scopes `openid`, `profile`, `mcp`, `files:read`, `files:write`. After the
login a consent page asks which of the requested scopes the client gets. A call without the needed scope is answered
with `403`.

```bash
MCP_AUTH_MODE=oauth MCP_USER_PASSWORD=my-password java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
```

Other clients: enter their redirect URIs for the registered client, or allow clients that identify themselves with
the URL of a *Client ID Metadata Document*: `MCP_TRUSTED_CLIENT_HOSTS=app.example.com` for a client id such as
`https://app.example.com/client.json`. The server must be able to reach that host. The consent page then shows the
host, the name the client gives itself, and where the answer goes.

The signing key is kept in `MCP_JWT_KEY_FILE`, so an access token stays valid across a restart.
The login and the OAuth endpoints exist only in this mode.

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

The actuator listens on a port of its own (`8081`) and only on `127.0.0.1`, because it needs no login. To let Prometheus
or another machine read it, set `MCP_MANAGEMENT_ADDRESS=0.0.0.0` and restrict the port in the network. The main port has
only `/livez` and `/readyz`.

| Endpoint | Content |
|---|---|
| `/actuator/health` | Health |
| `/actuator/info` | Build info |
| `/actuator/prometheus` | Metrics for Prometheus |

To change log levels at run time, add `loggers` to `management.endpoints.web.exposure.include`.
