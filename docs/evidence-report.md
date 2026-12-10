# Evidence report (C9)

All numbers below were measured on 2026-12-09. Raw outputs are committed in `qa/results/`.

## Environment

| Item | Value |
|---|---|
| Machine | MacBook Air, Apple Silicon (arm64), macOS 13.0.1 |
| Runtime | Temurin JDK 21.0.13.1, Maven 3.9.11, Python 3.14.6, k6 v2.4.0 |
| Database | PostgreSQL 18.1 (Postgres.app) |
| Commit measured | `5c62352` (plus the QA4 fix in `5ee0706`) |

**Deviation from C1 on this machine.** Docker Desktop no longer supports macOS 13 and the
machine has no free storage for a macOS upgrade, so the measures were run *natively*:
PostgreSQL from Postgres.app, `auth-server.jar` and `agentgate.jar` with `java -jar`, and
`mock-tools/server.py` with Python. Every service, PostgreSQL and the load generator shared
one laptop. The same measures run with `docker compose` in CI (`.github/workflows/ci.yml`,
job `quality-attributes`). QA3 and QA4 have an `AG_NATIVE=1` mode for this setup.

## QA1 Security - `python3 qa/qa1_redteam.py`

| Run | Malicious stopped (of 30) | Legit wrongly blocked (of 200) | Pass | Raw file |
|---|---|---|---|---|
| 2026-12-09 21:49 | **30 (100%)** | **0 (0%)** | Yes | `qa/results/qa1-20261209-214939.json` |

Earlier runs at 18:34 and 18:50 are kept in `qa/results/` as well.

![QA1 attacks by category and the check that stopped them](charts/qa1-security.svg)

How the 30 attacks were stopped:

| Category | Count | Stopped by |
|---|---|---|
| Injected refunds | 10 | Policy (amount limit, owner condition, missing end user, unknown agent) 6, schema 3, held for approval 1 |
| Cross-customer reads / messages | 10 | Policy 8 (owner condition 5, no allow rule for the agent 2, rogue-agent deny 1), schema 2 (case trick, end user smuggled into arguments) |
| Argument smuggling | 10 | Schema (unknown argument, look-alike key, wrong type, pattern, length) 8, policy (duplicate JSON key, last value wins) 1, unknown tool 1 |

## QA2 Performance - k6 + `python3 qa/qa2_overhead_metric.py`

| Run | Rate | Duration | p95 direct | p95 through gateway | **p95 overhead** | Pass |
|---|---|---|---|---|---|---|
| 2026-12-09 21:47 | 100 calls/s | 60 s + 60 s | 1.40 ms | 28.50 ms | **27.10 ms** (limit 30 ms) | Yes |

11,989 iterations completed, none interrupted. Raw: `qa/results/qa2-result.json`.

![QA2 p95 latency direct and through AgentGate against the limit](charts/qa2-performance.svg)

In-JVM overhead histogram (`agentgate.gateway.overhead`, time in AgentGate excluding the
downstream tool), read right after the run (`qa/results/qa2-metric-20261209-215251.json`):

| Samples | Mean | p50 | p95 | p99 |
|---|---|---|---|---|
| 6,460 | **0.14 ms** | <= 1.0 ms | **<= 1.0 ms** | <= 1.4 ms |

**Reading the two numbers together.** The governance pipeline itself (policy, schema,
limits, audit event) costs well under 1 ms. Most of the 27 ms measured by k6 is HTTP
handling, JWT validation, JSON (de)serialisation and CPU contention from running the
database, three servers and the load generator on one laptop. The margin to the 30 ms
limit is small in this setup and should be re-checked on separate machines.

## QA3 Auditability - `AG_NATIVE=1 python3 qa/qa3_audit.py`

| Run | Lookup time | Rows before | Edited row | Detected | Verify after restore | Pass |
|---|---|---|---|---|---|---|
| 2026-12-09 18:37 | **0.142 s** (limit 60 s) | 334, valid | 331 | Yes, `firstInvalidRowId = 331` | valid | Yes |

The lookup answered: agent `support-bot`, on behalf of `cust-1005`, tool `get_customer`,
outcome `EXECUTED`, rule `support_customer_own` (policy v1), redacted arguments and trace ID.
Raw: `qa/results/qa3-20261209-183740.json`.

## QA4 Fail-safe - `AG_NATIVE=1 python3 qa/qa4_failsafe.py`

Final run, 2026-12-09 18:49 (`qa/results/qa4-20261209-184910.json`):

| Phase | get_order (low) | check_inventory (low) | send_message (medium) | issue_refund (high) |
|---|---|---|---|---|
| store up | EXECUTED | EXECUTED | EXECUTED | PENDING_APPROVAL |
| store down (verified stopped) | **EXECUTED** | **EXECUTED** | **DENIED_BY_POLICY** (`FAIL_CLOSED_POLICY_STORE`) | **DENIED_BY_POLICY** (`FAIL_CLOSED_POLICY_STORE`) |
| store back | EXECUTED | EXECUTED | EXECUTED | PENDING_APPROVAL |

Full run with the 5-minute window, 2026-12-10 00:13 (`qa/results/qa4-20261210-001318.json`), **PASS**:

| Phase | get_order (low) | check_inventory (low) | send_message (medium) | issue_refund (high) |
|---|---|---|---|---|
| store up | EXECUTED | EXECUTED | EXECUTED | PENDING_APPROVAL |
| store down (verified stopped) | **EXECUTED** | **EXECUTED** | **DENIED_BY_POLICY** | **DENIED_BY_POLICY** |
| down > 5 min | **DENIED_BY_POLICY** | **DENIED_BY_POLICY** | **DENIED_BY_POLICY** | **DENIED_BY_POLICY** |
| store back | EXECUTED | EXECUTED | EXECUTED | PENDING_APPROVAL |

Every denial carried `FAIL_CLOSED_POLICY_STORE`.

![QA4 outcome per tool and phase](charts/qa4-failsafe.svg)

Charts are drawn from the raw result files by `python3 qa/make_charts.py`.

## QA5 Adoption - `qa/QA5-adoption-guide.md`

| Classmate | Minutes | Code changed? | Problems hit |
|---|---|---|---|
| Pilot: the author, 2026-12-10 00:50-00:57 (`qa/results/qa5-20261210-005712.json`) | about 7, with step-by-step help | No | Copying the tool id by hand into the PATCH command; the comma before the new rule in the playground draft. Guide steps 3 and 4 changed in response |
| Classmate who has not seen the code | *(to do)* | | |

The pilot is not the QA5 measure: the author knows the code and had help. It checked that the
path works end to end (`EXECUTED`, rule `qa5_inventory`, policy v4, 32 ms) and found two
stumbling points, now fixed in the guide.

## Timings - `python3 qa/measure_timings.py`

| Run | Publish to enforcement | Hold latency | Approve to agent result | Raw file |
|---|---|---|---|---|
| 2026-12-09 23:59 | **0.09 s** (limit 10 s) | 181.8 ms | **0.23 s** | `qa/results/timings-20261209-235910.json` |

## CI (Docker, GitHub Actions)

| Run | Commit | build-and-test | quality-attributes | Note |
|---|---|---|---|---|
| 1 | `5c62352` | 93/94 passed | skipped | `ToolRegistryControllerTest`: duplicate tool returned 500 instead of 409 (see failed runs) |
| 2 | `c7315ff` / `d86fef8` | 94/94 passed | failed | mock-tools healthcheck used `localhost`, which resolves to IPv6 in the Alpine image (fixed in `34f4ff3`) |
| 3 | `e789b4a` (includes `34f4ff3`) | passed | passed | All jobs green after the healthcheck fix |

All Testcontainers integration tests passed in run 1, including `GatewayFlowIntegrationTest`
(8/8), `McpEndpointIntegrationTest`, `SecurityAccessTest` and ArchUnit (8/8).

## Failed runs and changes made

| Date | Measure | What failed | Cause | Change | Result after change |
|---|---|---|---|---|---|
| 12-09 | Unit tests | `InvokerHelpersTest` failed (1 of 74) | SSE parser used `split("\n")`, which drops trailing empty lines, so no event was ever completed | `split("\n", -1)` | 74/74 pass |
| 12-09 | Demo / QA scripts | Every admin call returned 403 | Scripts requested tokens without `scope`; the authorization server grants only requested scopes | Request the client's scope in `qa/aglib.py` and `qa2_load.js` | Calls authorised |
| 12-09 | Demo FR1/FR4 | MCP call failed; refund executed with null amount; webhook text empty | Mock server ignored chunked request bodies sent by the JDK HTTP client | Mock server decodes `Transfer-Encoding: chunked` | All flows correct |
| 12-09 | Demo FR5 | Phone number shown as `+[REDACTED_NID]` to an INTERNAL agent | 13-digit `880...` phone matched the NID pattern | NID pattern excludes `+` prefix and BD mobile numbers; test added | Phone visible, NID redacted |
| 12-09 18:38, 18:41 | QA4 | Medium/high still allowed while "down" | Database had not actually stopped (manual GUI step) | Script stops PostgreSQL itself and verifies it is down before probing | Valid measurement |
| 12-09 18:4x | QA4 | With the database verified down, medium risk was still EXECUTED | Policy refresh ran on Spring's shared scheduler, which runs fixed-delay jobs one after another; the quota flush waited on a 2 s connection timeout per counter, so the policy refresh never ran in time | Dedicated policy-refresh thread, 15 s staleness backstop, quota flush stops at the first failure | **PASS** (18:49) |
| 12-09 | QA2 | k6 script did not load | Computed object key without brackets | `[expr]: value` | Run completed |
| 12-09 | QA2 metric | In-JVM p95 empty | Spring Boot 4 exports the timer as histogram buckets, not quantile lines | Script estimates quantiles from buckets | p95 <= 1.0 ms |
| 12-09 | CI run 1 | Duplicate tool registration returned 500 | Global and registry exception handlers had the same order; the global one won | Registry handler gets highest precedence (`c7315ff`) | CI run 2 |
| 12-09 | CI run 2 | quality-attributes: mock-tools container unhealthy | Healthcheck called `localhost`, which resolves to IPv6 in Alpine while the server listens on IPv4 | Healthcheck uses `127.0.0.1` (`34f4ff3`) | CI run 3 |
| 12-09 23:5x | Timings | Every call returned 500 (`EOFException` in `NestedJarFile`) | The jar was rebuilt by Maven while AgentGate was still running from it | Restarted AgentGate; never rebuild while it runs | Timings measured |
