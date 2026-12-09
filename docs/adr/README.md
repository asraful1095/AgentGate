# Architecture Decision Records

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-mvc-with-virtual-threads.md) | Spring MVC on virtual threads instead of WebFlux | Accepted |
| [0002](0002-own-mcp-endpoint.md) | Hand-written MCP endpoint and MCP client adapter instead of the Spring AI starters | Accepted |
| [0003](0003-modular-monolith-guard-chain.md) | Modular monolith; governance as an ordered chain of guard beans | Accepted |
| [0004](0004-hash-chained-audit-single-writer.md) | Hash-chained audit table written by one asynchronous writer | Accepted |
| [0005](0005-in-memory-policy-cache-fail-safe.md) | Policies evaluated from an in-memory cache with a risk-based fail-safe | Accepted |
| [0006](0006-approval-state-machine.md) | Approval lifecycle as an enum State machine with compare-and-set transitions | Accepted |

Every ADR has an **Evidence** section. Items marked `TODO(evidence)` must be filled with
numbers from `qa/results/` after running `./qa/run_all.sh` on your machine; the course
requires measured evidence, so do not leave them as estimates.
