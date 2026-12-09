# AgentGate - governance gateway for AI agents' tool calls

CSE 444 Software Architecture and Design Patterns - Project 1.

AgentGate is the single front door between AI agents and the tools they call. Every call is
checked against policy, held for a human when risky, cleaned of sensitive data, limited in
volume and recorded in a tamper-evident log.

```
agent --(OAuth2 JWT)--> /mcp or /api/gateway/calls --> guard chain --> [approval] --> tool
                                                          |                           |
                                                     audit (hash chain)  <--  redaction, truncation
```

## Quick start (one command, C1)

Requirements: Docker with Compose v2, Python 3.10+ (for scripts), 8 GB RAM.

```bash
cp .env.example .env              # change every secret
docker compose up -d --build      # postgres, auth-server, agentgate, mock-tools
python3 scripts/bootstrap.py      # import the demo Shop API, MCP tools, agents, policy
python3 qa/demo_flows.py          # walk through FR1-FR10 end to end
```

Then open:

| URL | What |
|---|---|
| http://localhost:8080/ | Start page |
| http://localhost:8080/playground.html | FR9 policy playground (current or draft policies) |
| http://localhost:8080/approvals.html | FR4 approval page |
| http://localhost:8080/console.html | Tools, kill switches, audit search/verify/export, alerts, tool health |
| http://localhost:8080/swagger-ui.html | OpenAPI documentation (C3) |
| http://localhost:8080/actuator/health/readiness | Readiness probe (C4) |

Pages ask for a token: `./scripts/token.sh agentgate-admin` (or `agentgate-approver`).

## Clients (FR2)

| Client | Scope | Role |
|---|---|---|
| `support-bot`, `analytics-bot`, `demo-agent`, `rogue-agent` | `agentgate.tools.read` | Agents |
| `agentgate-approver` | `agentgate.approvals` | Human approvers |
| `agentgate-admin` | `agentgate.registry.admin` | Administrators / auditors |

Agents may send `X-On-Behalf-Of: <end user>` (REST) or `params._meta["agentgate/onBehalfOf"]`
(MCP). Policies can use both identities (`ownerField`, `endUser`).

## Running the tests (C5, C6)

```bash
cd agentgate && mvn verify     # unit, slice, Testcontainers integration and ArchUnit tests
```

Docker must be running (Testcontainers starts PostgreSQL 16).

## Quality-attribute measures (C5, C9)

```bash
./qa/run_all.sh            # QA1, QA2 (k6), QA3, QA4; raw output in qa/results/
./qa/run_all.sh --full     # QA4 also waits past the 5-minute fail-safe window
```

| QA | Script | Pass condition |
|---|---|---|
| QA1 Security | `qa/qa1_redteam.py` | 30/30 malicious blocked or held, <= 10/200 legit wrongly blocked |
| QA2 Performance | `docker compose --profile qa run --rm k6` + `qa/qa2_overhead_metric.py` | p95 overhead <= 30 ms at 100 calls/s |
| QA3 Auditability | `qa/qa3_audit.py`, `scripts/verify-audit.sh` | lookup < 1 min; edited row detected |
| QA4 Fail-safe | `qa/qa4_failsafe.py [--full]` | low risk works on last policy; medium/high fail closed |
| QA5 Adoption | `qa/QA5-adoption-guide.md` + `qa/qa5_check.py` | new REST tool in < 10 min, no code change |

Record results in `docs/evidence-report.md`. CI (`.github/workflows/ci.yml`) runs all of the above.

## Requirement traceability

| Req | Where |
|---|---|
| FR1 Tool registry | `registry/*` (REST + MCP tools, risk, team), `OpenApiImporter`, `mcp/McpGatewayController` (one MCP endpoint, per-agent `tools/list`) |
| FR2 Agent identity | `auth-server` (client credentials, `aud=agentgate`), `security/SecurityConfig`, `CallContext` (agent + end user) |
| FR3 Policies | `policy/PolicyEngine` (default deny, deny wins, amount/owner/end-user conditions, wildcards, DRY_RUN), `PersistentPolicyService` (versions, rollback), `PolicyCache` (< 10 s, no restart) |
| FR4 Human approval | `approval/*` (state machine, approve/reject/edit, timeout sweep, webhook + page), `GatewayController#status`, MCP `agentgate_call_status` |
| FR5 Guards | `SchemaGuard` + `JsonSchemaValidator`, `RedactionFilter` + `Redactor` (e-mail, BD phone, NID by clearance), `TruncationFilter` |
| FR6 Limits | `RateLimitGuard`, `QuotaGuard`/`QuotaService` (daily, per agent / tool / pair), `BlastRadiusGuard` (20 writes/h), `AlertService` |
| FR7 Audit trail | `audit/*` (hash chain v2, async writer, search, CSV/JSONL export, verify endpoint + command) |
| FR8 Kill switch | `killswitch/*` (agent, tool, all writes, global; cancels pending approvals) |
| FR9 Playground | `PolicyController#playground`, `static/playground.html` |
| FR10 Downstream health | `health/ToolHealthService` (Resilience4j per tool), per-tool timeouts (`HttpClients`), `ToolDirectory` hides open circuits |
| C1 | `docker-compose.yml`, Java 21, Spring Boot 4.2, Maven |
| C2 | `AgentGateProperties` (typed + validated), profiles, env vars, `.env.example` |
| C3 | springdoc, `@PreAuthorize` + filter chain on every endpoint, Bean Validation, `GlobalExceptionHandler` (RFC 9457), `PageResponse` on list endpoints |
| C4 | Actuator health/readiness, Micrometer (+ Prometheus), OpenTelemetry tracing, ECS JSON logs with trace IDs |
| C5/C6 | `src/test/**`, `ArchitectureTest`, `qa/*`, CI |
| C7 | `docs/architecture/*`, `docs/adr/*`, `docs/quality/utility-tree.md` |
| C8 | `docs/patterns.md` |
| C9 | `docs/evidence-report.md` (fill after running) |
| C10 | `docs/change-request-note.md` (fill after the checkpoint) |
| C11 | `docs/ai-usage-log.md`; commit incrementally |

## Main API

| Method | Path | Who |
|---|---|---|
| POST | `/mcp` (JSON-RPC: initialize, ping, tools/list, tools/call) | agent |
| POST | `/api/gateway/calls` | agent |
| GET | `/api/gateway/calls/{approvalId}` | agent (own calls) |
| GET | `/api/gateway/tools` | agent |
| GET/POST/PATCH/DELETE | `/api/tools`, `/api/tools/import/openapi` | admin |
| GET/POST | `/api/policies`, `/publish`, `/rollback`, `/versions`, `/playground` | admin |
| GET/POST | `/api/approvals`, `/{id}/approve`, `/{id}/reject` | approver, admin |
| GET/POST/DELETE | `/api/kill-switches` | admin |
| GET | `/api/audit`, `/api/audit/calls/{callId}`, `/api/audit/export`, `/api/audit/verify` | admin |
| GET/POST | `/api/alerts`, `/api/limits/*`, `/api/health/tools`, `/api/agents` | admin |

## Project layout

```
agentgate/      Spring Boot gateway (modules = packages, see docs/architecture/c4-component.md)
auth-server/    Spring Authorization Server (client credentials)
mock-tools/     Python mock Shop REST API + MCP server + webhook sink
qa/             Quality-attribute scripts, k6 load test, QA5 guide
scripts/        bootstrap, token, verify-audit
docs/           C4 diagrams, ADRs, utility tree, patterns, evidence, AI log, change request
```

## Known limitations

- MCP: Streamable HTTP in JSON-response mode; no server push (ADR-0002).
- Audit events still queued in memory are lost if the JVM crashes (ADR-0004).
- Single instance; caches are refreshed every 2-10 s for other instances.
