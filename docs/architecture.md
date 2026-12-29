# Architecture

## Overview

```
MCP client ──HTTP──▶ Security filter chains ──▶ McpRpcController (JSON-RPC 2.0)
(Inspector, Claude)   (none | api-key | oauth)        │
                                                       ├─▶ ToolService / ToolInvokeService ─▶ ToolPolicyService ─▶ tools (fs.*, ping) ─▶ SandboxService
                                                       ├─▶ ResourceService / ResourceTemplateService ─▶ SandboxService
                                                       └─▶ PromptService ─▶ PromptLoader, PromptParamResolver, PromptTemplateRenderer
```

One Spring Boot application, package root `de.ibikus.appa.charon`.

| Maven module | Content |
|---|---|
| `charon-parent` (root `pom.xml`) | Versions (Spring Boot 4.2 parent, Cucumber BOM, networknt, ArchUnit, JaCoCo), module list |
| `charon-server` | The runnable server: protocol, security, file tools, prompts |

The SPI (`charon-mcp-api`), the engine (`charon-mcp-core`) and the capability modules follow in stage 2 of the
[improvement plan](plan/2026-12-29-improvement-plan.md); the package rules below already prepare these boundaries.

## Packages

| Package | Responsibility |
|---|---|
| `controller` | `McpRpcController`: `POST /mcp` takes a JSON-RPC request and dispatches it by method; `GET /mcp` opens an SSE stream. `McpController` is an older REST API and is switched off. |
| `dto` | JSON-RPC request, response and error; tool, resource, prompt and schema descriptions |
| `service` | Tools (list, call, schemas), resources and resource templates, prompts (load, validate arguments, resolve derived parameters such as `fileContent`, render), URI handling (`mcp://fs/{path}`) |
| `tools`, `tools.impl` | The tools themselves: `ping`, `fs.read_file`, `fs.list_files`, `fs.create_file`, `fs.write_file`, `fs.delete_file`, `fs.list_resources`; risk level per tool |
| `sandbox` | File access inside one root directory: path normalisation, protection against path traversal and symbolic links, extension allow-list, size limit, client-safe exceptions |
| `error` | `ClientSafeException`: marks exceptions whose message may be shown to the client |
| `security` | Mode switch (`McpAuthProperties`), `McpAuthFilter` (logging, API-key check), users for the login |
| `auth` | Spring Authorization Server: client registration, JWK, JWT decoder, protected-resource metadata, security filter chains |
| `config` | Typed configuration: sandbox, prompts, tool policy, resource templates |

Input schemas of the tools are in `src/main/resources/mcp/schemas` and are published to clients in `tools/list`.
On `tools/call` the arguments are first validated against that schema (`ToolArgumentsValidator`, networknt, compiled
schemas are cached) and then bound to the tool's typed input class with Jackson. Prompt arguments are validated the same
way (`PromptArgumentsValidator`).

## Request flow: `tools/call`

1. The security chain for `/mcp/**` checks the request (depending on the mode).
2. `McpRpcController` reads the JSON-RPC envelope and dispatches `tools/call`.
3. `ToolService` looks the tool up and checks the allow-list (`mcp.tools.allowed`); an unknown or denied tool is a
   protocol error `-32602`.
4. `ToolInvokeService` validates the arguments against the input schema and binds them to the tool's typed input class.
5. The tool runs; file tools go through `SandboxService`, which resolves the path inside the sandbox root.
6. The result is returned as MCP content (`content[]` with one text element, `isError`).

## Errors

| Situation | Answer |
|---|---|
| Malformed JSON | JSON-RPC error `-32700` (HTTP 400), `id: null` |
| No `method` | `-32600` |
| Unknown method | `-32601` |
| Invalid parameters, unknown or denied tool, invalid prompt arguments | `-32602` |
| Tool fails (invalid arguments, file not found, access denied, …) | normal result with `isError: true` and a message for the model |
| Unexpected exception | `-32603 Internal error` for a request, generic tool error for `tools/call`; details only in the server log |

Only exceptions marked with `ClientSafeException` (sandbox and argument errors) pass their message to the client; their
messages name the client's input (relative paths, argument names), never server paths. Request and response bodies are
not logged; with `--spring.profiles.active=debug` the log shows method, id and session of each request.

## Sandbox

`SandboxPathResolver` accepts only relative paths, resolves `..`, then resolves symbolic links: the real path (for a new
file, the real path of its nearest existing parent) must lie inside the real sandbox root, dangling links are rejected.
`SandboxServiceImpl` additionally checks the file extension against `mcp.sandbox.allowed-extensions` (case-insensitive;
an empty list allows no files) and the size limit, and writes atomically via a temporary file. A link swapped between
the check and the file operation is not covered (TOCTOU): the sandbox root must not be writable by other users.

## Security filter chains

The order of the chains matters: Spring Security uses the first chain whose matcher fits the request.

| Order | Chain | Matches | Rule |
|---|---|---|---|
| 1 | Authorization server | OAuth endpoints (`/oauth2/*`, OIDC) | Spring Authorization Server defaults, redirect to `/login` |
| 10 | MCP open (mode `none`) | `/mcp/**` | permit all |
| 11 | MCP secure (mode `api-key` or `oauth`) | `/mcp/**` | authenticated; API key via `McpAuthFilter`, or Bearer JWT via the resource server (only in mode `oauth`) |
| 100 | Web app | everything else | `/login` form, actuator, `/.well-known`, permit all |

The web-app chain has no matcher and therefore must come last; a regression test (`McpApiKeyAuthTest`) guards this.

## Tests and rules

| Kind | Where | What it checks |
|---|---|---|
| Unit | `*Test` next to the code | Sandbox (incl. symbolic links), prompts, validators |
| Protocol (MockMvc) | `controller/*Test` | JSON-RPC errors, `isError`, schema validation of arguments, no data in logs |
| MCP contract | `McpProtocolSchemaTest` | Every response against the official MCP JSON Schema 2025-11-25 (`src/test/resources/mcp-schema`); `prompts/get` is disabled until stage 2 |
| BDD | `src/test/resources/features`, `*CucumberTest` | Sandbox and tool registry behaviour in Gherkin |
| Architecture | `ArchitectureTest` | Layering, no package cycles (one known cycle tools ↔ service until stage 2), no standard streams, no field injection, no generic exceptions |
| Coverage | JaCoCo in `charon-server/pom.xml` | Line coverage gate, raised stage by stage |

## Known limits

- The JWT signing key is created in memory at start: tokens do not survive a restart.
- Issuer and redirect URIs are fixed to `localhost` (local development).
- `GET /mcp` sends one `ready` event; server-initiated messages are not implemented.
- `SecurityConfig` still defines an older permissive chain; it is shadowed by the chains above and can be removed.
- Risk levels are declared per tool but do not trigger an approval step yet.
- The resource template `mcp://db/{table}` is declared but has no implementation yet.

## Target picture

The planned extensions (PostgreSQL, mail and Telegram connectors, audit log, human-in-the-loop approval, container
and Kubernetes deployment) are listed in the [README](../README.md#roadmap) and described in
[`projektbeschreibung-de.pdf`](projektbeschreibung-de.pdf).
