# 3. Both generations of the protocol at one endpoint

**Situation.** MCP 2026-07-28 abolishes sessions, `initialize` and requests from the server. Clients change over slowly; many still
speak 2025-11-25.

**Decision.** `/mcp` serves both. A request that carries `_meta` of the new generation, or its headers, goes to `ModernRequests`, every other to the
code with sessions. Method handlers, registries and tools are shared; a handler can say in which generation it exists.

**Consequences.**
- A tool does not notice which client calls it.
- What works differently exists twice: subscriptions, cancelling, questions to the person.
- The older generation can be removed in one place when nobody needs it any more.
