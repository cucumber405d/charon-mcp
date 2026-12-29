# Architecture

## Overview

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
| `charon-mcp-transport-http` | Streamable HTTP: `McpHttpController`, SSE, session and version headers, `Origin` check | core, Spring MVC |
| `charon-mcp-security` | Modes `none`, `api-key`, `oauth`; the built-in authorization server, the signing key, the scopes of the caller | transport, Spring Security |
| `charon-mcp-spring-boot-autoconfigure` | Collects the SPI beans, builds the engine, publishes `/mcp`; works without the security module | core, transport; security optional |
| `charon-mcp-spring-boot-starter` | One dependency for all of the above; no code | |
| `charon-server` | The runnable server: file capability, YAML prompts, actuator | starter |
| `charon-e2e` | Tests that start the packaged server and use official MCP clients | the jar of the server |

The file capability becomes a module of its own in stage 3 of the
[improvement plan](plan/2026-12-29-improvement-plan.md); the package rules below already enforce this boundary.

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
- `requiring(…)` names the scopes a caller needs; without it every authenticated caller may use the tool. Resources,
  completions and argument resolvers have `requiredScopes()`: protect every way to the same data.
- If `mcp.tools.allowed` is not empty, the new tool must be added there.

Resources work the same way with `ResourceProvider` (one provider per URI prefix), prompts with `PromptProvider`;
an `ArgumentResolver` derives additional template variables for the YAML prompts. A new protocol method is a new
`McpMethodHandler` bean.

## Packages of the server

| Package | Responsibility |
|---|---|
| `capability.fs` | File tools, the resources `mcp://fs/{path}`, the argument resolver for prompts and path completion |
| `capability.ping` | The tool `ping` |
| `sandbox` | File access inside one root directory: path normalisation, protection against path traversal and symbolic links, extension allow-list, size limit, client-safe exceptions |
| `prompt` | Prompts from YAML files: load, convert and validate arguments, render |
| `config` | Sandbox and prompt settings, the security chain for actuator and error pages |

`CharonApplication` scans only these packages. The beans of the modules come from the auto-configuration.

## Request flow: `tools/call`

1. The security chain for `/mcp/**` checks the request (depending on the mode).
2. `McpHttpController` checks `Origin`, session and version and parses the body; `McpDispatcher` checks the JSON-RPC envelope and finds `ToolsCallHandler`.
3. `ToolRegistry` looks the tool up and applies the policy (`mcp.tools.allowed`, `mcp.tools.denied`); an unknown or
   denied tool is a protocol error `-32602`.
4. `ToolInvoker` sends the call through the `ToolInterceptor` beans in their order: observation (metric and span
   `mcp.tool.call`), audit (one line in the log `charon.audit`: tool, risk, caller, outcome, no arguments), scopes. Observation
   and audit come first, so that refused calls are recorded too. An application adds its own interceptor as a bean
   with `@Order`.
5. The innermost step validates the arguments against the input schema and binds them to the input record.
6. The tool runs; file tools go through `SandboxService`, which resolves the path inside the sandbox root.
7. The structured output is validated against the output schema and returned as `structuredContent` and as text.

Notifications and responses of the client get `202` without a body. A request method sent without `id` is not
executed.

## Transport and sessions

| Request | Answer |
|---|---|
| `POST` `initialize` | JSON and the header `Mcp-Session-Id`; a supported revision is confirmed, otherwise the latest is offered |
| `POST` any other request | JSON; if the handler sends progress or log messages, an event stream with these messages and the result |
| `POST` notification | `202` |
| `GET` | Event stream for messages that belong to no request (`prompts/list_changed`), one per session |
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

## Errors

| Situation | Answer |
|---|---|
| Malformed JSON | JSON-RPC error `-32700` (HTTP 400), `id: null` |
| No `method`, no `"jsonrpc": "2.0"`, invalid `id`, batch | `-32600` |
| Unknown method | `-32601` |
| Invalid parameters, unknown or denied tool, invalid prompt arguments, invalid cursor | `-32602` |
| Missing scope (`tools/call`, `resources/read`) | `-32003` with `requiredScopes` in `data` (HTTP 403) |
| Unknown resource, missing file | `-32002` with the URI in `data` |
| Tool fails (invalid arguments, file not found, access denied, …) | normal result with `isError: true` and a message for the model |
| Unexpected exception | `-32603 Internal error` for a request, generic tool error for `tools/call`; details only in the server log |

Only exceptions marked with `ClientSafeException` (`McpException`, `ToolException`, sandbox errors) pass their message to the client; their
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
| 1 | Authorization server (only mode `oauth`) | OAuth endpoints (`/oauth2/*`, OIDC) | Spring Authorization Server defaults, redirect to `/login` |
| 2 | Login (only mode `oauth`) | `/login`, `/logout`, `/.well-known/oauth-protected-resource` | login form, metadata |
| 10 | MCP | `/mcp/**` | mode `none`: permit all; `api-key`: `ApiKeyAuthenticationFilter`; `oauth`: Bearer JWT; no HTTP session |
| 100 | Application (`charon-server`) | everything else | permit all: actuator, error pages |

The last chain has no matcher and therefore must come last; a regression test (`McpApiKeyAuthTest`) guards this.

### Scopes

| Scope | Allows |
|---|---|
| `mcp` | The connection; tools without a scope of their own, such as `ping` |
| `files:read` | `fs.read_file`, `fs.list_files`, `fs.list_resources`, `mcp://fs/…`, file contents in prompts, path completion |
| `files:write` | `fs.create_file`, `fs.write_file`, `fs.delete_file` |

- Mode `none` has no scopes: every caller may do everything. API keys have all scopes, or those in
  `mcp.auth.api-key-scopes`. In mode `oauth` the user picks them on the consent page.
- `tools/list` shows all tools, so that a client can ask for the missing scope. `resources/list`, completions and
  derived prompt variables leave out what the caller may not read, because file names are data too.

### Tokens

An access token is accepted only with the issuer `mcp.http.public-url` and the audience `<public-url>/mcp`; an ID token
or a token for another service is refused. The signing key is an RSA key in `mcp.auth.oauth.key-file`, created at the
first start and readable only by its owner. Several instances may share it. To replace it, delete the file and restart.

## Tests and rules

| Kind | Where | What it checks |
|---|---|---|
| Unit | `*Test` next to the code | Engine (dispatcher, handlers, registries, schemas, pagination), sandbox (incl. symbolic links), prompts |
| Protocol (MockMvc) | `controller/*Test` | JSON-RPC errors, `isError`, schema validation of arguments, no data in logs |
| MCP contract | `McpProtocolSchemaTest` | Every response against the official MCP JSON Schema 2025-11-25 (`src/test/resources/mcp-schema`) |
| BDD | `src/test/resources/features`, `*CucumberTest` | Protocol over HTTP against the running server (`features/protocol`, every message validated against the MCP schema), sandbox, tool registry |
| Security | `McpApiKeyAuthTest`, `McpOAuthModeTest`, `charon-mcp-security` | Keys, tokens (issuer, audience), scopes on every way to a file, signing key file |
| Starter | `CharonMcpAutoConfigurationTest` | A foreign application with one tool bean, all modes, without the security module |
| E2E | `charon-e2e`, `*IT` | The packaged jar as its own process: MCP Java SDK, MCP Inspector CLI, OAuth login with PKCE and consent, restart |
| Architecture | `ArchitectureTest` | api is plain Java, core knows neither Spring nor the server, capabilities see only the SPI, no package cycles, no standard streams, no field injection, no generic exceptions |
| Coverage | JaCoCo, `jacoco.minimum.line.coverage` per module | Line coverage gate (core 80 %, server 75 %), raised stage by stage |

## Known limits

- Logins, consents and refresh tokens are in memory; after a restart an access token stays valid until it expires, then the
  user logs in again. There is one registered client and no dynamic client registration.
- All API keys share one identity (`api-key`) and one set of scopes.
- The parameter `resource` (RFC 8707) is accepted but not evaluated: every access token is for `/mcp`.
- `/actuator` is open in all modes; keep it off the public network.
- Streams cannot be resumed with `Last-Event-ID`; the server sends no requests to the client (elicitation, sampling).
- `resources/subscribe` and `resources/list_changed` follow with the file watcher in stage 3.
- Sessions are not shared between instances of the server.
- `resources/list` shows only the root directory of the sandbox; `fs.list_files` and `fs.list_resources` show the others.
- Risk levels are declared per tool but do not trigger an approval step yet.

## Target picture

The planned extensions (PostgreSQL, mail and Telegram connectors, audit log, human-in-the-loop approval, container
and Kubernetes deployment) are listed in the [README](../README.md#roadmap) and described in
[`projektbeschreibung-de.pdf`](projektbeschreibung-de.pdf).
