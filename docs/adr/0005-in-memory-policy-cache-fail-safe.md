# ADR-0005: In-memory policy cache with a risk-based fail-safe

## Context
FR3: policies are versioned and take effect within 10 s without a restart. QA2: policy
evaluation is on every call. QA4: if the policy store is unreachable, medium- and
high-risk tools fail closed while low-risk tools keep working on the last known policy for
up to 5 minutes.

## Options
1. **Read policies from the database on every call** (the state before this ADR): always
   fresh, but adds a query per call and fails every call when the database is down.
2. **Load at start-up only**: fast, but needs a restart to change policy.
3. **Immutable `PolicyEngine` snapshot in an `AtomicReference`**, reloaded when the stored
   version changes - polled every 5 s and also immediately after a local publish
   (`PolicyPublishedEvent` via `@TransactionalEventListener`).

## Decision
Option 3. `PolicyCache` remembers when it last reached the store. While the store is
unreachable: low-risk calls are evaluated on the snapshot (reason says "last known policy",
age in seconds) as long as the last success is within `agentgate.policy.failsafe-window`
(5 min); everything else is denied with rule `FAIL_CLOSED_POLICY_STORE`. Supporting caches
(tool catalog, kill switches, agent clearances) also keep their last value, quotas are
counted in memory and flushed to PostgreSQL every 2 s (seeded from the stored count on first use),
and audit events wait in the writer queue.

## Consequences
- + Evaluation is a pure in-memory function (~microseconds); 5 s polling gives at most ~5 s
  delay on other instances (10 s budget).
- + Explicit, testable fail-safe (`PolicyCacheFailSafeTest`, `qa/qa4_failsafe.py`).
- − A kill switch or policy change made on another instance during an outage is not seen
  until the store is back (single instance in this project).
- − Quotas are exact on one instance; with several instances they can be overshot by what the
  others counted since their last flush (2 s). During an outage new counters start at zero.

## Evidence
- QA4 run (2026-12-09 18:49): during the outage low-risk calls were EXECUTED on the last known
  policy; medium and high were DENIED with `FAIL_CLOSED_POLICY_STORE`
  (`qa/results/qa4-20261209-184910.json`). `--full` run (2026-12-10 00:13,
  `qa/results/qa4-20261210-001318.json`): after more than 5 minutes down, low risk was
  DENIED too (`FAIL_CLOSED_POLICY_STORE`); all calls recovered when the store came back. PASS.
- The first valid QA4 run failed: the refresh ran on Spring's shared scheduler, where other
  fixed-delay jobs blocked on database timeouts delayed it. Fix: a dedicated refresh thread and
  a staleness backstop (a policy not confirmed for three refresh intervals counts as unreachable).
- Time from publish to enforcement measured **0.09 s** on one instance (2026-12-09 23:59,
  `qa/results/timings-20261209-235910.json`): the publish event refreshes the cache at once.
  The 10 s refresh interval is the upper bound for an instance that misses the event.
