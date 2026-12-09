# ADR-0004: Hash-chained audit table written by one asynchronous writer

## Context
FR7/QA3: every call is recorded; editing any stored row must be detected by a verify
command. QA2 limits the latency added by the gateway. QA4 requires low-risk calls to keep
working while the database is unreachable.

## Options
1. **Synchronous insert with a row lock on the chain head** (the state before this ADR):
   correct ordering, but every call serialises on one row lock inside the request.
2. **Append-only log file with per-file signatures**: no database dependency, but hard to
   search and export, and file rotation complicates verification.
3. **Application events + `@TransactionalEventListener` + one writer thread** that appends
   batches to PostgreSQL. Each row stores `previous_hash` and `entry_hash = SHA-256` over a
   length-prefixed encoding of every audited column; the chain head is updated in the same
   transaction.

## Decision
Option 3. Events are published only after the business transaction commits (a rolled-back
approval is never audited). The writer drains up to 200 events per transaction and retries
failed batches in order, so an outage delays but does not reorder or drop records. Rows
written before V7 keep their original (version 1) hash formula so the existing chain still verifies.
Verify: `GET /api/audit/verify` or `scripts/verify-audit.sh` (exit code 2 on tamper).

## Consequences
- + No lock contention on the request path; batching amortises the head update.
- + Searchable, paginated, exportable (CSV / JSON lines) with indexes on agent, user, tool, call.
- − Events held in memory are lost if the JVM crashes before they are written
  (bounded by the queue; the gauge `agentgate.audit.queue.size` makes it visible). A
  transactional outbox table would remove this risk at the cost of one more insert per call.
- − A database administrator can rewrite the whole chain consistently; anchoring the head
  hash externally (e.g. daily to a WORM store) is the next step and out of scope.

## Evidence
- QA3 run (2026-12-09): lookup 0.142 s; editing row 331 was reported as `firstInvalidRowId = 331`;
  the chain verified again after restoring the row (`qa/results/qa3-20261209-183740.json`).
- `AuditHasherTest`, `GatewayFlowIntegrationTest.truncationDryRunAndTamperDetection`.
