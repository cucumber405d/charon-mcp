# Charon — MCP server in Java

[![CI](https://github.com/cucumber405d/charon-mcp/actions/workflows/ci.yml/badge.svg)](https://github.com/cucumber405d/charon-mcp/actions/workflows/ci.yml)

Charon is a server for the [Model Context Protocol](https://modelcontextprotocol.io) (MCP), written in Java with
Spring Boot. It gives LLM clients such as Claude, IDE assistants and the agents of the Appa platform controlled
access to external systems through standard MCP **tools**, **resources** and **prompts**.

The protocol layer (JSON-RPC 2.0, sessions, stateless requests, capability negotiation) is implemented from scratch, without an MCP SDK,
to understand the protocol from the inside. Charon is part of **Appa**, a modular GenAI learning and portfolio
platform.

> The name: in Greek myth Charon ferries souls between worlds. This server carries a model's requests into real
> systems and the answers back.

## What it does today

- MCP over JSON-RPC 2.0 at `POST /mcp`: `initialize`, `ping`, `tools/list`, `tools/call`, `resources/list`,
  `resources/read`, `resources/templates/list`, `resources/subscribe`, `resources/unsubscribe`, `prompts/list`, `prompts/get`, `completion/complete`,
  `logging/setLevel`
- Both generations of the protocol at the same endpoint: 2026-07-28 without sessions (`server/discover`,
  `subscriptions/listen`, cache hints, checked `Mcp-Method` and `Mcp-Name` headers) and 2025-11-25 and 2025-06-18 with
  sessions
- Streamable HTTP with `Origin` check; SSE for progress and log
  messages during a call and for changed prompts and files; running calls can be cancelled
- Files as a module that a property switches off (`charon-capability-fs`): `fs.list`, `fs.stat`, `fs.read`, `fs.search`,
  `fs.create`, `fs.write`, `fs.move`, `fs.delete`; several released directories, read-only or writable; protection
  against path traversal and symbolic links pointing outside, allow-list of file extensions, size limit
- Files as resources `charon-fs://…`, text or binary; clients can subscribe and are told about changes
- Access to PostgreSQL (`charon-capability-db`, off by default): `db.list_schemas`, `db.list_tables`,
  `db.describe_table`, `db.search_catalog`, `db.query`, `db.explain`, `db.sample_rows`; queries are parsed and checked against allow-lists,
  personal data is masked before the query sees it, the tables are
  resources `db://…`. `db.execute` changes data; it has a switch, a role and a scope of its own
- One mailbox over IMAP (`charon-capability-mail`, off by default): `mail.search`, `mail.read`, mails as resources
  `mail://…`, the prompt `mail.summarize_thread`; reading leaves a mail unread. `mail.create_draft` and `mail.send` have
  switches and scopes of their own; every mail that is sent needs the approval of a person and an allowed recipient
- DB enrichment: a catalog combines structure, statistics, join conditions and masked samples from the database with the
  meaning from YAML files; the prompt `db.text_to_sql` gives it to the model together with the question
- Tool failures come back as results with `isError: true` and a message the model can act on; server paths and
  file contents never reach the client or the log
- Every tool publishes JSON Schemas for input and output in `tools/list`, generated from its Java records; arguments
  are validated before the call, results come back as `structuredContent` and text
- Extensible through an SPI (`charon-mcp-api`): a tool, resource provider or prompt provider is a Spring bean, the
  engine registers it without changes to the server
- HTTP contract as OpenAPI 3.1, checked against the real traffic of the tests; optional Swagger UI with the schemas of all tools
- Cursor pagination for all list methods
- Tool policy: allow-list; every tool declares a risk level
- Human in the loop: a destructive tool such as `fs.delete` or `db.execute` runs only after the user of the client has
  agreed to this very call; works in both generations of the protocol
- Prompt templates in YAML; arguments converted and validated against JSON Schema, then rendered (`docs/prompts`)
- Three security modes: `none`, `api-key`, `oauth` (built-in OAuth 2.1 authorization server with PKCE, consent
  page and a signing key that survives restarts); clients of trusted hosts need no registration (Client ID Metadata
  Documents), and every answer names its issuer (RFC 9207)
- Scopes on tools and resources: a client with `files:read` cannot change files; a refused call names the missing scope
- Audit line, metric and trace span for every tool call, without its arguments
- Usable in other applications: `charon-mcp-spring-boot-starter` turns a Spring Boot application into an MCP server
- Container image without root (Jib) and a Compose file with demo database and mail server
- Observability: Actuator, Prometheus metrics, OpenTelemetry tracing, structured JSON logs
- Tests: unit tests, BDD scenarios with Cucumber, architecture rules (ArchUnit) and a contract test that checks every
  response against the official MCP JSON Schema; end-to-end tests of the packaged server with the MCP Java SDK and the
  MCP Inspector; coverage gate with JaCoCo; CI on GitHub Actions

## Roadmap

- Drafts of table descriptions by a local language model, for review by a person
- Mail: attachments, replies within a conversation, OAuth login at the mail server
- Telegram connector: messages, notifications, human-in-the-loop approval from the phone
- Persistent audit log, deployment to Kubernetes

The target picture is described in [`docs/projektbeschreibung-de.pdf`](docs/projektbeschreibung-de.pdf) (German, one page).

## Quick start

```bash
./mvnw clean verify                       # build and run the tests (Windows: mvnw.cmd)
mkdir -p data/sandbox
java -jar charon-server/target/charon-server-0.3.0-SNAPSHOT.jar
```

```bash
npx @modelcontextprotocol/inspector --cli http://localhost:8080/mcp --transport http --method tools/list
```

With Docker, including a demo database and a mail server:

```bash
./mvnw -Pimage package -pl charon-server -am -DskipTests
docker compose up -d --wait      # then http://localhost:8080/swagger-ui.html
```

Configuration, security modes and connecting a client: [`docs/start.md`](docs/start.md).

## Documentation

| File | Content |
|---|---|
| [`docs/start.md`](docs/start.md) | Build, run, configure, connect a client |
| [`docs/architecture.md`](docs/architecture.md) | Components, request flow, security chains, known limits |
| [`docs/adr`](docs/adr/README.md) | Decisions and their reasons |
| [`docs/release.md`](docs/release.md), [`CHANGELOG.md`](CHANGELOG.md) | How to publish a version, what is in it |
| [`docs/examples/json-rpc.md`](docs/examples/json-rpc.md) | JSON-RPC calls with curl |
| [`docs/prompts/README.md`](docs/prompts/README.md) | Prompt template format and examples |
| [`docs/plan/2026-12-29-improvement-plan.md`](docs/plan/2026-12-29-improvement-plan.md) | Review and roadmap (Russian) |

## Tech stack

Java 25 · Spring Boot 4.2 · Spring Security 7 (incl. authorization server) · OAuth 2.1 / JWT · Jackson 3 (JSON, YAML) ·
networknt JSON Schema Validator · victools JSON Schema Generator · Micrometer · OpenTelemetry · Prometheus · Logback / Logstash encoder · JUnit 6 ·
Cucumber · ArchUnit · JaCoCo · Maven (multi-module) · Jib · Docker Compose · GitHub Actions

## License

[Apache License 2.0](LICENSE)
