# 6. OpenAPI by hand, checked against real traffic

**Situation.** The plan was to generate the description with springdoc and compare it with a file. But `/mcp` has one method that
reads bytes and answers with JSON or a stream: a generator would see no parameters, status codes or schemas.

**Decision.** `openapi.yaml` is written by hand and is the only source. The tests compare each exchange of the protocol scenarios with
it. The server can publish it, completed by the schemas of its tools, with Swagger UI.

**Consequences.**
- A status or header that is not documented breaks the build, if a test triggers it.
- No dependency on springdoc and its versions of Spring Boot.
- What no scenario touches can still be described wrongly.
