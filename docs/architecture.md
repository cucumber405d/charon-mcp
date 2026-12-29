# Architecture

## Overview

Charon and its neighbours (C4, system context):

```mermaid
flowchart LR
    person([Person])
    client["MCP client<br/>Claude, IDE, Inspector, Appa agent"]
    charon["<b>Charon</b><br/>MCP server"]
    files[("Released directories")]
    db[("PostgreSQL")]
    mail["Mail server<br/>IMAP, SMTP"]
    prom["Prometheus, OpenTelemetry"]

    person -- asks, approves risky calls --> client
    person -- logs in, grants scopes --> charon
    client -- "MCP over HTTP" --> charon
    charon -- reads, writes --> files
    charon -- "reads; changes with a second role" --> db
    charon -- "reads; sends after approval" --> mail
    prom -- metrics, traces --- charon
```

Inside the server (C4, components; arrows show who knows whom):

```mermaid
flowchart TB
    server["charon-server<br/>application, YAML prompts, API docs"]
    starter["starter, autoconfigure<br/>collects beans, builds the engine"]
    security["charon-mcp-security<br/>none, api-key, oauth"]
    transport["charon-mcp-transport-http<br/>Streamable HTTP, SSE"]
    core["charon-mcp-core<br/>JSON-RPC, registries, sessions, approval"]
    api["charon-mcp-api<br/>SPI, plain Java"]
    fs["capability-fs"]
    db["capability-db"]
    mail["capability-mail"]

    server --> starter
    server --> fs & db & mail
    starter --> security & transport
    security --> transport --> core --> api
    fs & db & mail --> api
```

The way of a request:

```
MCP client ──HTTP──▶ Security filter chains ──▶ McpHttpController ─▶ McpDispatcher (JSON-RPC 2.0)
(Inspector, Claude)   (none | api-key | oauth)   HTTP only              │ finds the McpMethodHandler by method name
                                                                        ├─▶ ListHandler, ToolsCallHandler ─▶ ToolRegistry ─────▶ McpTool beans
                                                                        ├─▶ ResourcesReadHandler ──────────▶ ResourceRegistry ─▶ ResourceProvider beans
                                                                        └─▶ PromptsGetHandler ─────────────▶ PromptRegistry ───▶ PromptProvider beans
```

| Maven module | Content | Depends on |
|---|---|---|
| `charon-parent` (root `pom.xml`) | Versions, plugin configuration, module list | |
| `charon-mcp-api` | SPI for capabilities: `McpTool`, `ResourceProvider`, `PromptProvider`, `ArgumentResolver`, `CompletionProvider`, content and error model | Jackson annotations only |
| `charon-mcp-core` | Engine: JSON-RPC dispatch, method handlers, registries, sessions, JSON Schema generation and validation, pagination | api; no Spring, no HTTP |
| `charon-mcp-transport-http` | Streamable HTTP: `McpHttpController` (revisions with sessions), `ModernRequests` (2026-07-28), SSE, header checks, `Origin` check | core, Spring MVC |
| `charon-mcp-security` | Modes `none`, `api-key`, `oauth`; the built-in authorization server, the signing key, the scopes of the caller | transport, Spring Security |
| `charon-mcp-spring-boot-autoconfigure` | Collects the SPI beans, builds the engine, publishes `/mcp`; works without the security module | core, transport; security optional |
| `charon-mcp-spring-boot-starter` | One dependency for all of the above; no code | |
| `charon-capability-fs` | Files: tools, resources, search, change notifications; its own auto-configuration | api, Spring Boot auto-configuration |
| `charon-capability-db` | Access to PostgreSQL, writing only if enabled: query guard, masking of personal data, catalog; its own auto-configuration | api, JSqlParser, HikariCP |
| `charon-capability-mail` | A mailbox: search, read, drafts, sending; `MailboxReader` and `MailSender` can be replaced by beans; its own auto-configuration | api, Angus Mail, jsoup |
| `charon-server` | The runnable server: YAML prompts, `ping`, actuator | starter, capabilities |
| `charon-e2e` | Tests that start the packaged server and use official MCP clients | the jar of the server |

A capability knows only the SPI, not the engine. Adding the dependency switches it on, `charon.capabilities.<name>.enabled=false`
switches it off.

## Adding a capability

Any Spring Boot application with `charon-mcp-spring-boot-starter` is an MCP server (set `spring.threads.virtual.enabled=true`,
because open streams block their thread). A tool is a bean that implements `McpTool`. Nothing else has to be changed:

```java
@Component
class GreetTool implements McpTool<GreetTool.Input, GreetTool.Output> {

	record Input(@NotBlank @JsonPropertyDescription("Whom to greet") String name) {}
	record Output(String greeting) {}

	public ToolDescriptor descriptor() {
		return new ToolDescriptor("demo.greet", "Greet", "Greets a person.", RiskLevel.READ).requiring("demo:use");
	}
	public Class<Input> inputType() { return Input.class; }
	public Class<Output> outputType() { return Output.class; }

	public ToolResult<Output> call(Input input, ToolContext context) {
		return ToolResult.of(new Output("Hello " + input.name()));
	}
}
```

- The records are the only source of the schemas. `@NotNull`, `@NotBlank` and primitives make a property required;
  other Jakarta Validation constraints (`@Min`, `@Size`, `@Pattern`) are published as well.
- `outputType()` is `Void.class` for tools that return only text.
- A failure the model should know about is a `ToolException` (or any `ClientSafeException`).
- `ToolContext` gives access to the caller, progress reports, log messages for the client and the cancellation token;
  a long-running tool must check the token or register `onCancel`.
- A `ResourceProvider` that notices changes returns `true` from `reportsChanges()` and calls the listeners it gets through
  `onChange`; the engine then offers subscriptions and informs the clients.
- `requiring(…)` names the scopes a caller needs; without it every authenticated caller may use the tool. Resources,
  completions and argument resolvers have `requiredScopes()`: protect every way to the same data.
- `withApproval()` makes a person agree to every call, even if the configuration asks for no risk level.
- If `mcp.tools.allowed` is not empty, the new tool must be added there.

Resources work the same way with `ResourceProvider` (one provider per URI prefix), prompts with `PromptProvider`;
an `ArgumentResolver` derives additional template variables for the YAML prompts. A new protocol method is a new
`McpMethodHandler` bean.

## Packages of the server

| Package | Responsibility |
|---|---|
| `capability.ping` | The tool `ping` |
| `apidocs` | `/openapi.json` and Swagger UI, off by default |
| `prompt` | Prompts from YAML files: load, convert and validate arguments, render |
| `config` | Prompt settings, the security chain for everything besides `/mcp` |

`CharonApplication` scans only these packages. The beans of the modules come from the auto-configuration.

## Request flow: `tools/call`

1. The security chain for `/mcp/**` checks the request (depending on the mode).
2. `McpHttpController` checks `Origin`, parses the body and checks session and version, or passes a request of revision
   2026-07-28 to `ModernRequests`, which checks its metadata and headers; `McpDispatcher` checks the JSON-RPC envelope and finds `ToolsCallHandler`.
3. `ToolRegistry` looks the tool up and applies the policy (`mcp.tools.allowed`, `mcp.tools.denied`); an unknown or
   denied tool is a protocol error `-32602`.
4. `ToolInvoker` sends the call through the `ToolInterceptor` beans in their order: observation (metric and span
   `mcp.tool.call`), audit (one line in the log `charon.audit`: tool, risk, caller, outcome, no arguments), scopes, approval. Observation
   and audit come first, so that refused calls are recorded too. An application adds its own interceptor as a bean
   with `@Order`.
5. The innermost step validates the arguments against the input schema and binds them to the input record.
6. The tool runs; file tools go through `FileStore`, which resolves the path inside its root.
7. The structured output is validated against the output schema and returned as `structuredContent` and as text.

Notifications and responses of the client get `202` without a body. A request method sent without `id` is not
executed.

## Approval by a person

`ApprovalInterceptor` stops a tool whose risk is in `mcp.tools.approval.risks` (default `DESTRUCTIVE`) or whose name is in
`mcp.tools.approval.tools` until the user of the client has agreed. It comes after the scopes and skips calls whose arguments
do not fit the schema, so that nobody is asked in vain.

| | Legacy | Modern |
|---|---|---|
| The question | the request `elicitation/create` on the event stream of the call, which waits | the result `input_required`; the call ends |
| The answer | a response in a `POST` of the same session | the same call again with `inputResponses` and `requestState` |
| The client cannot ask | result with `isError` | error `-32021`, status `400` |

- `requestState` is a random key to an entry in the memory of the server (`PendingApprovals`): caller, tool, digest of the
  arguments, end of validity. It works once, for the same call of the same caller, within `mcp.tools.approval.timeout`.
- The question shows all arguments as JSON, invisible characters as codes: they come from the model, and a text it has
  read may have dictated them.
- The answer comes from the client. This protects against mistakes of a model, not against a client that agrees without
  asking; what a caller may do at all is decided by the scopes.
- Every answer is a line in `charon.audit`: `approval tool=… caller=… answer=accept|decline|cancel|none|impossible|invalid`.

## Two eras of the protocol

Revision 2026-07-28 has no sessions: every request carries its revision and the capabilities of the client in
`params._meta`. The specification calls these revisions *modern* and those with `initialize` *legacy*. Charon serves both at
`/mcp`; what differs is in few places:

| | Legacy (2025-11-25, 2025-06-18) | Modern (2026-07-28) |
|---|---|---|
| Recognised by | everything else | the revision in `_meta`, or in the header if there is no session |
| Transport | `McpHttpController`, `SessionRegistry` | `ModernRequests`, `RequestHeaders` |
| Introduction | `initialize` | `server/discover`, optional |
| Only here | `ping`, `logging/setLevel`, `resources/subscribe`, `resources/unsubscribe`, `GET`, `DELETE` | `subscriptions/listen` |
| Results | as the handler returns them | `McpDispatcher` adds `resultType`, `serverInfo` and, for `cacheTtl()`, `ttlMs` and `cacheScope` |
| Questions to the user | request of the server during the call | result `input_required` |
| Missing resource | `-32002` | `-32602` |

A handler works for both unless it overrides `McpMethodHandler.supports(Era)`. Tools, resources and prompts do not know the
revision. `ttlMs` is five minutes for what changes only with a restart (tools, templates, `server/discover`) and 0 for
everything else. `cacheScope` is always `private`, because a shared cache would bypass the login.

## Transport with sessions (legacy)

| Request | Answer |
|---|---|
| `POST` `initialize` | JSON and the header `Mcp-Session-Id`; a supported revision is confirmed, otherwise the latest is offered |
| `POST` any other request | JSON; if the handler sends progress or log messages, an event stream with these messages and the result |
| `POST` notification | `202` |
| `GET` | Event stream for messages that belong to no request (`list_changed` of prompts and resources, `resources/updated`), one per session |
| `DELETE` | Ends the session (`204`), cancels its running calls |

| Status | Reason |
|---|---|
| `400` | No JSON, invalid JSON-RPC message, missing session header, version header does not match the session |
| `403` | `Origin` is not in `mcp.http.allowed-origins`; also protects against DNS rebinding, which CORS does not stop |
| `401` | No or invalid API key or token |
| `403` with `WWW-Authenticate` | The caller lacks a scope; the header names it, so that the client can ask the user for more access |
| `404` | Session unknown, ended, or created by another caller |

- Sessions live in memory (`SessionRegistry`): 30 minutes without use, at most 1000, then the least recently used ends.
- The endpoint blocks its thread while a call or a stream is open and therefore runs on virtual threads.
- A lost connection does not cancel a call, `notifications/cancelled` does. The cancelled request gets no result.
- Messages for a client without an open stream wait (at most 100) until it opens one.

## Transport without sessions (modern)

| Request | Answer |
|---|---|
| `POST` any request | JSON; an event stream if there are progress or log messages, or if the request takes longer than `mcp.http.keep-alive` |
| `POST` `subscriptions/listen` | Event stream: a confirmation of what the server will report, then the changes, until the client closes the connection. When the server stops, it ends the stream with a result |

| Status | Reason |
|---|---|
| `400` | Missing metadata (`-32602`), headers missing or different from the body (`-32020`), unsupported revision (`-32022`), invalid message |
| `404` | Method does not exist in this revision (`-32601`) |
| `401`, `403` | As above |

- `Mcp-Method` and `Mcp-Name` repeat the body for proxies. They must match it, otherwise a proxy would allow one call and
  the server would execute another. Names may be encoded as `=?base64?…?=`.
- A closed connection cancels the request. The server notices it when it writes, so a long request gets a comment line in
  each keep-alive interval.
- Log messages are sent only if the request asks for a level.
- At most `mcp.http.max-sessions` subscriptions are open at the same time.

## Errors

| Situation | Answer |
|---|---|
| Malformed JSON | JSON-RPC error `-32700` (HTTP 400), `id: null` |
| No `method`, no `"jsonrpc": "2.0"`, invalid `id`, batch | `-32600` |
| Unknown method | `-32601` |
| Invalid parameters, unknown or denied tool, invalid prompt arguments, invalid cursor | `-32602` |
| Missing scope (`tools/call`, `resources/read`) | `-31403` with `requiredScopes` in `data` (HTTP 403) |
| Unknown resource, missing file | `-32002` with the URI in `data` |
| Tool fails (invalid arguments, file not found, access denied, …) | normal result with `isError: true` and a message for the model |
| Unexpected exception | `-32603 Internal error` for a request, generic tool error for `tools/call`; details only in the server log |

Only exceptions marked with `ClientSafeException` (`McpException`, `ToolException`, file errors) pass their message to the client; their
messages name the client's input (relative paths, argument names), never server paths. Request and response bodies are
not logged; with `--spring.profiles.active=debug` the log shows method, id and session of each request, as plain lines
instead of JSON.

## Files

Clients see only the directories under `charon.capabilities.fs.roots`. A path starts with the name of its root:
`sandbox/docs/cv.md`, as a resource `charon-fs://sandbox/docs/cv.md`. A root is read-only unless `writable: true` is set.

- **Paths.** `FsRoot` accepts only relative paths, resolves `..`, then resolves symbolic links: the real path (for a new
  file, the real path of its nearest existing parent) must lie inside the real root, dangling links are rejected.
- **Files.** `FileStore` additionally checks the extension against `allowed-extensions` (case-insensitive; an empty list
  allows no files), the size limit and write access to the root. It writes atomically via a temporary file; `fs.create`
  and `fs.move` refuse an existing target.
- **Search.** `fs.search` compares text literally and has its own matcher for patterns: a regular expression from
  outside could block the server. It does not follow links and stops when the client cancels.
- **Content.** UTF-8 without NUL characters is text, everything else a `blob`. `fs.read` returns only text.
- **Changes.** `FsWatcher` watches all directories below the roots and reports what happened within 200 ms together. Files
  that clients may not read are never named. `watch: false` switches it off; the server then offers no subscriptions.

A link swapped between the check and the file operation is not covered (TOCTOU): a root must not be writable by other
users.

## Database

Clients see only the schemas in `charon.capabilities.db.schemas`, and of these only what the role of the server may read.
Three lines of defence stand between a query of a client and the data. Masking depends on the first; writing is stopped
by each of them:

1. **`SqlGuard`** parses the statement (JSqlParser) and refuses everything that is not one `SELECT` made of known elements,
   allowed functions and tables of the catalog. The database gets the statement as rewritten by the parser, never the
   text of the client. Comments, `E''` and `$$` strings are refused, because PostgreSQL and the parser could disagree on
   where they end.
2. **`Database`** runs it in a read-only transaction with an empty search path, `statement_timeout`, and limits for rows and
   size of the result. The client can cancel a running query.
3. **The role** should have only `SELECT`. The server warns in the log if it can do more.

**Personal data.** The guard replaces a table that has personal data by a subquery that delivers `***` (text) or `NULL`
(other types) for these columns. No part of the statement sees the real values, so they cannot leave through an
expression, an alias or a whole row, and cannot be guessed by comparing. The price: nobody can filter or join by them.
Which columns are personal data is decided by the YAML catalog, otherwise by the name of the column
(`pii-pattern`). A column of a view or of type JSON with a harmless name must be marked in the catalog.

**Writing.** `db.execute` exists only with `charon.capabilities.db.write.enabled`. It is `DESTRUCTIVE`, so a person has to
approve it, and needs the scope `db:write`. `DatabaseWriter` has connections of its own with a second role; the one
for queries stays read-only. The guard allows one `INSERT`, `UPDATE` or `DELETE` with the same elements and functions as
in a query, without `RETURNING`, `ON CONFLICT` and `USING`. The changed table cannot be replaced by a subquery, therefore the
statement may set its personal data, but not read or compare it. More than `max-rows` changed rows undo the statement.

**Catalog.** `EnrichmentStep` beans add knowledge one after the other; a new source is a new bean:

| Order | Step | Adds |
|---|---|---|
| 100 | `StructureStep` | Tables, columns, keys, indexes and comments from the database |
| 200 | `BusinessStep` | Descriptions, synonyms, units, personal data and additional joins from YAML files |
| 300 | `StatisticsStep` | Number of rows, share of empty values, frequent values of columns with at most 20 different ones |
| 400 | `JoinStep` | Join conditions, visible from both tables |
| 500 | `SampleStep` | A few rows of each table |

Everything after step 200 respects the marks for personal data, so the catalog itself contains none. `db.describe_table`,
`db.search_catalog`, the resources `db://<schema>/<table>` (Markdown and JSON) and the prompts use it. For a large database
`db.text_to_sql` describes only the tables that fit the question, and their neighbours.

The result is kept until the structure of the database changes, at most an hour. If a file declares personal data
in a column that does not exist, all `db.*` tools refuse to work until it is corrected: a renamed column would
otherwise lose its mask.

## Mail

Tools, resource and prompt know only two interfaces: `MailboxReader` and `MailSender`. The implementations use IMAP and SMTP; a
bean of the application, for example for the API of a provider, replaces them. Each call opens a connection of its
own, at most four at the same time.

- **Reading.** Folders are opened read-only and mails fetched with `PEEK`, so nothing changes, not even the unread mark. Only
  the folders in `charon.capabilities.mail.folders` exist for clients; the same list applies to `mail.search`, `mail.read`,
  `mail://<folder>/<uid>` and the prompt.
- **Content.** Anybody can write a mail, also to give orders to the model. `MessageText` returns plain text, leaves out what
  HTML hides from people, limits depth, parts and size, and only names attachments. Descriptions and prompt call
  the content data. That does not stop every attack, therefore sending is restricted:
- **Sending.** `mail.send` exists only with a switch and a list of allowed recipients, needs the scope `mail:send`, and a person has to
  approve every call (`ToolDescriptor.withApproval()`). The sender comes from the configuration, recipients must be
  plain addresses. If the connection breaks off while sending, the result says that the outcome is unknown.
- **Drafts.** `mail.create_draft` puts the mail into the folder for drafts. Nobody receives it, so recipients are not limited.
- **Conversation.** `mail.summarize_thread` finds related mails by `Message-ID`, `In-Reply-To` and `References` in all released
  folders, at most 20.

## HTTP contract

[`openapi.yaml`](../charon-server/src/main/resources/api-docs/openapi.yaml) (OpenAPI 3.1) is written by hand and describes all
endpoints and the parameters of each MCP method; for results it refers to the official MCP schemas, which other tests check. It is not generated from the code: the
controllers read the raw request, so a generator would see nothing but bytes. Instead the tests compare real traffic with the
document. A status, header or method that is not documented breaks the build.

With `charon.api-docs.enabled` the server publishes the document, completed by the schemas of its tools, and Swagger UI.

## Security filter chains

The order of the chains matters: Spring Security uses the first chain whose matcher fits the request.

| Order | Chain | Matches | Rule |
|---|---|---|---|
| 1 | Authorization server (only mode `oauth`) | OAuth endpoints (`/oauth2/*`, OIDC) | Spring Authorization Server defaults, redirect to `/login` |
| 2 | Login (only mode `oauth`) | `/login`, `/logout`, `/oauth2/consent`, `/.well-known/oauth-protected-resource` | login form, consent page, metadata |
| 10 | MCP | `/mcp/**` | mode `none`: permit all; `api-key`: `ApiKeyAuthenticationFilter`; `oauth`: Bearer JWT; no HTTP session |
| 100 | Application (`charon-server`) | everything else | permit all: `/livez`, `/readyz`, error pages; `/actuator` on its own port, bound to `127.0.0.1` |

The last chain has no matcher and therefore must come last; a regression test (`McpApiKeyAuthTest`) guards this.

### Scopes

| Scope | Allows |
|---|---|
| `mcp` | The connection; tools without a scope of their own, such as `ping` |
| `files:read` | `fs.list`, `fs.stat`, `fs.read`, `fs.search`, `charon-fs://…` including subscriptions, file contents in prompts, path completion |
| `db:write` | `db.execute` |
| `db:read` | All other `db.*` tools and prompts, `db://…`, completion of table names |
| `mail:read` | `mail.search`, `mail.read`, `mail://…`, `mail.summarize_thread` |
| `mail:write` | `mail.create_draft` |
| `mail:send` | `mail.send` |
| `files:write` | `fs.create`, `fs.write`, `fs.move`, `fs.delete` |

- Mode `none` has no scopes: every caller may do everything. API keys have all scopes, or those in
  `mcp.auth.api-key-scopes`. In mode `oauth` the user picks them on the consent page.
- `tools/list` shows all tools, so that a client can ask for the missing scope. `resources/list`, completions and
  derived prompt variables leave out what the caller may not read, because file names are data too.

### Tokens

An access token is accepted only with the issuer `mcp.http.public-url` and the audience `<public-url>/mcp`; an ID token
or a token for another service is refused. The signing key is an RSA key in `mcp.auth.oauth.key-file`, created at the
first start and readable only by its owner. Several instances may share it. To replace it, delete the file and restart.

### Clients without registration

With hosts in `mcp.auth.oauth.trusted-client-hosts` a client can use the https URL of a Client ID Metadata Document as its
id. `DocumentClients` fetches the document, `ClientDocument` checks it.

- **Fetching.** Anybody who opens the login can name a URL, hence: only trusted hosts, only public addresses (RFC 6890), no
  redirects, at most 5 KB and 5 seconds, four documents at the same time. A valid document is kept as long as
  `Cache-Control` says, between a minute and a day; if it is not available later, the last one stays in use.
- **Document.** `client_id` must be the URL itself. Only public clients with PKCE; redirect URIs with `https`, or `http` to the
  own computer. For these the port is open, as command line clients take any free one.
- **Consent.** `ConsentPage` shows the host of the client, its self-chosen name and the host of the redirect URI, with a warning
  if that is the own computer. The consent is not remembered for these clients: another local program could use the same id.

Every authorization response, errors included, has the parameter `iss` (RFC 9207), so that a client with several
authorization servers cannot be tricked into sending a code to the wrong one. The metadata announces both abilities.

## Tests and rules

| Kind | Where | What it checks |
|---|---|---|
| Unit | `*Test` next to the code | Engine (dispatcher, handlers, registries, schemas, pagination), files (incl. symbolic links, watcher), prompts |
| Protocol (MockMvc) | `controller/*Test` | JSON-RPC errors, `isError`, schema validation of arguments, no data in logs |
| MCP contract | `McpProtocolSchemaTest` | Every response against the official MCP JSON Schema 2025-11-25; the BDD client does the same for 2026-07-28 (`src/test/resources/mcp-schema`) |
| HTTP contract | `HttpContract`, `ApiDocsTest` | Every exchange of the BDD scenarios against `openapi.yaml`: status, headers, media type, body; every endpoint and MCP method is documented |
| BDD | `src/test/resources/features`, `*CucumberTest` | Protocol over HTTP against the running server (`features/protocol`, every message validated against the MCP schema), files (`features/fs`), database (`features/db`), tool registry |
| Database | `charon-capability-db` | Attacks on the query guard, masking and limits against a real PostgreSQL (Testcontainers) |
| Mail | `charon-capability-mail` | All tools against an IMAP and SMTP server in the test (GreenMail); MIME, HTML, recipients |
| Security | `McpApiKeyAuthTest`, `McpOAuthModeTest`, `charon-mcp-security` | Keys, tokens (issuer, audience), scopes on every way to a file, signing key file, login with a metadata document, addresses that must not be fetched |
| Starter | `CharonMcpAutoConfigurationTest` | A foreign application with one tool bean, all modes, without the security module |
| E2E | `charon-e2e`, `*IT` | The packaged jar as its own process: MCP Java SDK for both eras, MCP Inspector CLI, OAuth login with PKCE and consent, restart, a question to the demo database, a mail read and answered |
| Container | `demo/smoke-test.sh` in CI | The image with database and mail server from `compose.yaml`, one call for each capability |
| Architecture | `ArchitectureTest` | api is plain Java, core knows neither Spring nor the server, capabilities see only the SPI, no package cycles, no standard streams, no field injection, no generic exceptions |
| Coverage | JaCoCo, `jacoco.minimum.line.coverage` per module | Line coverage gate (core 80 %, server 75 %), raised stage by stage |

## Known limits

- Logins, consents and refresh tokens are in memory; after a restart an access token stays valid until it expires, then the
  user logs in again. There is one registered client; others need a metadata document. Dynamic client registration
  (deprecated in MCP 2026-07-28) and clients that authenticate with a key (`private_key_jwt`) are not supported.
- The published image is only for `linux/amd64`.
- All API keys share one identity (`api-key`) and one set of scopes.
- The parameter `resource` (RFC 8707) is accepted but not evaluated: every access token is for `/mcp`.
- Streams cannot be resumed with `Last-Event-ID`. The only request of the server to the client is the question for approval.
- Questions for approval that are open during a restart, or that reach another instance, must be asked again.
- `SqlGuard` checks a statement for `db.execute` only after the approval; a refused one was approved in vain.
- Allowed recipients of `mail.send` are also checked only after the approval.
- Mail: login only with a password, no contents of attachments, drafts and sent mails do not refer to the mail they answer, and
  a sent mail is copied to the folder for sent mails only if the provider does it. After a change of `UIDVALIDITY` an old
  `mail://` address can name another mail.
- A unique constraint tells whether a value exists: `db.execute` can find out that somebody has a certain mail address.
- A session has at most 1000 subscriptions. Clients are told about every change of a resource list, but not which entry changed.
- The file watcher sees only what the operating system reports; network drives often report nothing.
- Sessions are not shared between instances of the server.
- `resources/list` shows at most 1000 files; `fs.list` and `fs.search` find the others.
- One database per server; foreign tables and functions of extensions follow the same rules as everything else: not on the
  list, not allowed.

## Target picture

The planned extensions (Telegram connector, audit log, approval from the phone, Kubernetes deployment) are listed in the [README](../README.md#roadmap) and described in
[`projektbeschreibung-de.pdf`](projektbeschreibung-de.pdf).
