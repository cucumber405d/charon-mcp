# Architecture decisions

Each file: the situation, the decision, what follows from it. A decision that no longer holds is replaced by a new file, not
rewritten.

| No. | Decision |
|---|---|
| [1](0001-own-protocol-engine.md) | Own protocol engine instead of an SDK |
| [2](0002-capabilities-are-modules.md) | Capabilities are modules that know only an SPI |
| [3](0003-both-protocol-generations.md) | Both generations of the protocol at one endpoint |
| [4](0004-approval-by-a-person.md) | The server asks a person before risky calls |
| [5](0005-queries-are-parsed.md) | Queries are parsed, and personal data is masked before the query |
| [6](0006-contract-first-openapi.md) | OpenAPI by hand, checked against real traffic |
