# Changelog

## 1.0.0 (not published yet)

The first version with all parts of the [plan](docs/plan/2026-12-29-improvement-plan.md).

- **Protocol:** MCP 2026-07-28 without sessions, 2025-11-25 and 2025-06-18 with sessions, at the same endpoint; own engine
- **SPI:** tools, resources, prompts and completion as Spring beans; starter for other applications
- **Files:** released directories, search, resources with change notifications
- **Database:** PostgreSQL with query guard, masked personal data, a catalog that explains the tables, text-to-SQL prompt
- **Mail:** search, read, summarise a conversation; drafts and sending with switches of their own
- **Security:** API keys or built-in OAuth 2.1 server, scopes, approval of risky calls by a person, clients without registration
- **Operation:** container image, Compose file, OpenAPI contract, Swagger UI, metrics, traces, audit log lines

Corrected since 1.0.0-rc.1: each log record appears once on the console (JSON; plain lines with the profile `debug`), and the
settings of database and mail no longer show their passwords when printed.
