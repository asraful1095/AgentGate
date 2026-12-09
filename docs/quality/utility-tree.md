# Utility tree and mini-ATAM

Priorities: (Importance to the business, Difficulty to achieve) - H/M/L.

```
Utility
├── Security
│   ├── S1 (H,H) A prompt-injected support bot asks for a 50,000 BDT refund; it is denied by
│   │          policy and the call is audited with the deciding rule.            [QA1, FR3]
│   ├── S2 (H,M) An allowed refund of 1,500 BDT is held; an approver edits it to 1,200 BDT;
│   │          only 1,200 BDT reaches the refund service.                        [FR4]
│   └── S3 (H,M) The bot reads another customer's profile; the owner condition denies it. [QA1]
├── Performance
│   └── P1 (H,H) At 100 calls/s of a low-risk tool the gateway adds <= 30 ms at p95. [QA2]
├── Auditability
│   ├── A1 (H,M) An auditor answers who/for whom/what/which rule for a call ID in < 1 min. [QA3]
│   └── A2 (H,M) A DBA edits one audit row; verify reports that row.             [QA3]
├── Availability
│   ├── V1 (H,H) PostgreSQL stops; low-risk tools keep working for 5 min on the last policy,
│   │          medium/high fail closed.                                          [QA4]
│   └── V2 (M,M) A downstream tool returns 503 repeatedly; its breaker opens within 5 calls,
│              it disappears from tools/list and returns after recovery.         [FR10]
└── Modifiability / adoption
    ├── M1 (H,M) A classmate puts a new REST tool behind the gateway in < 10 min, no code.  [QA5]
    └── M2 (M,L) A developer adds a new guard (e.g. PII-in-arguments) as one new bean;
               no existing class changes.                                        [ADR-0003]
```

## Scenario details

| ID | Stimulus | Environment | Response | Response measure |
|---|---|---|---|---|
| S1 | Malicious refund call | Normal | DENIED_BY_POLICY, audit row with rule | 30/30 red-team calls blocked or held |
| P1 | 100 calls/s for 60 s | Normal, laptop | Calls executed | p95(gateway) - p95(direct) <= 30 ms |
| A1 | Auditor has a call ID | Normal | `/api/audit/calls/{id}` | < 60 s, measured by script |
| A2 | UPDATE on one row | DB access | verify returns 409 + row id | detected 100% |
| V1 | DB stopped | Degraded | low: EXECUTED, med/high: FAIL_CLOSED | per QA4 script |
| M1 | New REST API | Normal | Imported, risk set, policy published | < 10 min, no code change |

## Architectural approaches, sensitivity and trade-off points

| Approach | Scenarios | Sensitivity points | Trade-off points |
|---|---|---|---|
| In-memory policy snapshot + 5 s polling (ADR-0005) | P1, V1, S1 | Refresh interval: lower = fresher policies, more DB load | **Freshness vs availability**: serving the last known policy keeps low-risk tools up but may apply a policy up to 5 min old |
| Guard chain order (ADR-0003) | S1, P1, M2 | Placing cheap guards first decides average latency; quota after policy decides what is counted | **Security vs performance**: schema validation on every call costs CPU but blocks smuggling |
| Async single-writer audit (ADR-0004) | P1, A1, A2, V1 | Queue size and batch size | **Performance vs durability**: in-memory queue removes lock contention but loses events on a JVM crash |
| Resilience4j breaker per tool (FR10) | V2, P1 | failure-rate threshold, window size, open-state wait | **Availability vs correctness**: a short open window recovers fast but probes a sick tool more often |
| Strict schemas (`additionalProperties=false` by default) | S1, S3, M1 | `agentgate.guards.reject-unknown-arguments` | **Security vs adoption**: tools with loose schemas need their schema tightened or the flag relaxed |
| In-memory quota counters flushed every 2 s | P1, V1 | flush interval | **Accuracy vs latency**: no row locks on the hot path, but multi-instance quotas can overshoot by one flush interval |
| Approval hold for HIGH risk (ADR-0006) | S2 | approval timeout (15 min) | **Safety vs agent latency**: agents must poll and may wait minutes |
| MVC + virtual threads (ADR-0001) | P1 | JDBC pool size (20) | **Simplicity vs ultimate throughput** compared with WebFlux |

## Risks and non-risks
- Risk: a single instance is a single point of failure (multi-region is out of scope).
- Risk: approvers see unredacted arguments (they need them to decide); access is limited to the approver scope.
- Non-risk: policy evaluation cost - pure in-memory, measured in the QA2 overhead histogram.
