# 5. Queries are parsed, and personal data is masked before the query

**Situation.** `db.query` accepts SQL written by a model. A read-only role prevents changes, but not the reading of personal data, and
masking the result can be evaded with an alias, an expression or a comparison.

**Decision.** `SqlGuard` parses each statement and allows only known elements, functions and tables. Tables with personal data are
replaced by subqueries that no longer contain it. The database runs the text of the parser, not that of the model. Read-only
transaction and role remain as further lines of defence.

**Consequences.**
- Valid but unusual SQL is refused; each new element must be allowed deliberately.
- Nobody can filter or join by personal data.
- Only PostgreSQL. Another database needs a guard of its own.
