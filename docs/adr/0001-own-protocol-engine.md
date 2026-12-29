# 1. Own protocol engine instead of an SDK

**Situation.** There are an official MCP SDK for Java and Spring AI. Both hide JSON-RPC, sessions and streams. Charon is also a
project for learning how the protocol works.

**Decision.** `charon-mcp-core` implements the protocol itself, without Spring and without HTTP. The official SDK and the MCP
Inspector are used only as clients in the tests.

**Consequences.**
- Every new revision of the protocol is our work.
- Mistakes in understanding the specification are possible. Three things find them: the official JSON Schema checks every message in
  the tests, and two foreign clients run against the packaged server.
- Rules such as the order of scope check, audit and approval are in our hands.
