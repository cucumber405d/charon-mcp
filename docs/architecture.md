# Architecture

## Overview

```
MCP client ──HTTP──▶ Security filter chains ──▶ McpRpcController (JSON-RPC 2.0)
(Inspector, Claude)   (none | api-key | oauth)        │
                                                       ├─▶ ToolService / ToolInvokeService ─▶ ToolPolicyService ─▶ tools (fs.*, ping) ─▶ SandboxService
                                                       ├─▶ ResourceService / ResourceTemplateService ─▶ SandboxService
                                                       └─▶ PromptService ─▶ PromptLoader, PromptParamResolver, PromptTemplateRenderer
```

One Spring Boot application, package root `de.ibikus.mcpserver`.

## Packages

| Package | Responsibility |
|---|---|
| `controller` | `McpRpcController`: `POST /mcp` takes a JSON-RPC request and dispatches it by method; `GET /mcp` opens an SSE stream. `McpController` is an older REST API and is switched off. |
| `dto` | JSON-RPC request, response and error; tool, resource, prompt and schema descriptions |
| `service` | Tools (list, call, schemas), resources and resource templates, prompts (load, validate arguments, resolve derived parameters such as `fileContent`, render), URI handling (`mcp://fs/{path}`) |
| `tools`, `tools.impl` | The tools themselves: `ping`, `fs.read_file`, `fs.list_files`, `fs.create_file`, `fs.write_file`, `fs.delete_file`, `fs.list_resources`; risk level per tool |
| `sandbox` | File access inside one root directory: path normalisation, protection against path traversal, size and extension limits |
| `security` | Mode switch (`McpAuthProperties`), `McpAuthFilter` (logging, API-key check), users for the login |
| `auth` | Spring Authorization Server: client registration, JWK, JWT decoder, protected-resource metadata, security filter chains |
| `config` | Typed configuration: sandbox, prompts, tool policy, resource templates |

Input schemas of the tools are in `src/main/resources/mcp/schemas` and are published to clients in `tools/list`.
On `tools/call` the arguments are bound to the tool's typed input class with Jackson; a validation against the
schema is not done yet. Prompt arguments, in contrast, are validated against JSON Schema (`PromptArgumentsValidator`).

## Request flow: `tools/call`

1. The security chain for `/mcp/**` checks the request (depending on the mode).
2. `McpRpcController` reads the JSON-RPC envelope and dispatches `tools/call`.
3. `ToolInvokeService` looks the tool up through `ToolService`, which checks the allow-list (`mcp.tools.allowed`).
4. The arguments are bound to the tool's typed input class.
5. The tool runs; file tools go through `SandboxService`, which resolves the path inside the sandbox root.
6. The result is returned as MCP content (`content[]` with one text element, `isError`).

## Security filter chains

The order of the chains matters: Spring Security uses the first chain whose matcher fits the request.

| Order | Chain | Matches | Rule |
|---|---|---|---|
| 1 | Authorization server | OAuth endpoints (`/oauth2/*`, OIDC) | Spring Authorization Server defaults, redirect to `/login` |
| 10 | MCP open (mode `none`) | `/mcp/**` | permit all |
| 11 | MCP secure (mode `api-key` or `oauth`) | `/mcp/**` | authenticated; API key via `McpAuthFilter`, or Bearer JWT via the resource server (only in mode `oauth`) |
| 100 | Web app | everything else | `/login` form, actuator, `/.well-known`, permit all |

The web-app chain has no matcher and therefore must come last; a regression test (`McpApiKeyAuthTest`) guards this.

## Known limits

- The JWT signing key is created in memory at start: tokens do not survive a restart.
- Issuer and redirect URIs are fixed to `localhost` (local development).
- `GET /mcp` sends one `ready` event; server-initiated messages are not implemented.
- `SecurityConfig` still defines an older permissive chain; it is shadowed by the chains above and can be removed.
- Tool metadata: `fs.read_file` reports `readOnly: false`.
- Tool arguments are not validated against the published JSON Schema.
- Risk levels are declared per tool but do not trigger an approval step yet.
- The resource template `mcp://db/{table}` is declared but has no implementation yet.

## Target picture

The planned extensions (PostgreSQL, mail and Telegram connectors, audit log, human-in-the-loop approval, container
and Kubernetes deployment) are listed in the [README](../README.md#roadmap) and described in
[`projektbeschreibung-de.pdf`](projektbeschreibung-de.pdf).
