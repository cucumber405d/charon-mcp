# 2. Capabilities are modules that know only an SPI

**Situation.** Files, database and mail have nothing in common except that a model uses them. At the beginning the file tools
were part of the server.

**Decision.** Each capability is a Maven module that depends only on `charon-mcp-api` (plain Java) and brings its own
auto-configuration. The engine finds its beans. ArchUnit forbids other dependencies.

**Consequences.**
- A new capability needs no change in the engine or the server, except for its line in `mcp.tools.allowed`.
- What two capabilities need, such as `ToolDescriptor.withApproval()`, must go into the SPI and stay stable there.
- A little code exists twice, for example the encoding of resource URIs.
