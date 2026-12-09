# ADR-0003: Modular monolith with governance as an ordered guard chain

## Context
FR3, FR5, FR6, FR8 and FR10 are independent checks on the same call. The course asks that
"a new guard is a new bean rather than an edit". QA2 forbids extra network hops.

## Options
1. **Microservices** (policy service, audit service, ...): independent scaling, but every
   call would cross several network hops - incompatible with a 30 ms p95 budget on a laptop.
2. **One service class with all checks inline** (the state before this ADR:
   `GovernedSubmissionService`): fast, but each new check edits the core and the order is implicit.
3. **Modular monolith; checks as `CallGuard` beans ordered with `@Order`** (Chain of
   Responsibility), result handling as `ResultFilter` beans (Decorator), downstream protocols
   as `ToolInvoker` beans (Strategy + Adapter), modules = top-level packages.

## Decision
Option 3. Order: tool resolution (10), kill switch (20), tool health (30), schema (40),
policy (50), rate limit (60), quota (70), blast radius (80), approval hold (90). Each guard
says whether it runs again when an approved call is executed (`appliesOnResume`).
ArchUnit enforces: no module cycles; `common` depends on no feature; only `gateway` and
`mcp` use the gateway; `approval` and `audit` do not know the gateway; guards live in
`gateway.guards`; controllers do not use repositories.

## Consequences
- + Adding a guard (e.g. a prompt-injection classifier) is one new class with `@Order`.
- + Cheap checks run first; quota is consumed only after policy allowed the call.
- − Order is a convention expressed in numbers; documented here and in `CallGuard`.
- − One deployable: a crash takes down all governance (acceptable: fail-closed is the safe default).

## Evidence
- `ArchitectureTest` passes in CI.
- Change-request note (`docs/change-request-note.md`) lists core files touched versus new
  components: `TODO(evidence)` after the instructor's change request.
