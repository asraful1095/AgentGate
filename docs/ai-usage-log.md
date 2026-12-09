# AI usage log (C11)

## Tools

| Tool | Used for |
|---|---|
| Claude (claude.ai, agent mode) | Gap analysis against the CSE 444 requirements; first version of the guard chain, approval lifecycle, audit writer, MCP endpoint, QA scripts and documentation; diagnosing failures during my test runs |

## What the AI produced and what I did

- **AI-generated:** the completed code base and docs in commit `813d6b9` ("Fix SSE parsing...",
  which also contains the first AI-generated version), built without compiling because the
  AI's environment had no access to Maven Central.
- **Done and verified by me on my machine:** compiling (`mvn clean package`), unit tests,
  running all services natively (Docker Desktop does not support my macOS 13), the demo of
  FR1-FR10, QA1-QA4 measurements, finding and fixing the failures below, git history clean-up,
  and pushing to GitHub where CI runs the Docker-based checks.

## Key prompts

1. "my project agentgate doc file is requirement and zip file my project code check koro koto tuku complete" - gap analysis (about 25-30% complete at the start).
2. "puro kaj ta complete kore dao ekta zip kore" - completed code base and docs.
3. Step-by-step help to build, run and measure on macOS 13 without Docker, pasting real terminal output after each step.

## Cases where the AI was wrong or incomplete

| # | What the AI produced | How it was found | Fix |
|---|---|---|---|
| 1 | A scripted edit to `ToolInputValidator` silently did nothing (text matched without the file's blank lines) | Checked the file with `grep` after the edit | Re-applied as an exact-match edit |
| 2 | SQL `CASE WHEN ? IS NULL` in `ApprovalRepository`; PostgreSQL cannot type an untyped NULL there | Ran the statement with `PREPARE` on PostgreSQL 16 | `COALESCE(?, arguments_sha256)` |
| 3 | Quota fallback compared `System.nanoTime()` with a deadline starting at 0 (nanoTime can be negative) | Code review | Flag plus elapsed-time comparison |
| 4 | Fallback caught only `DataAccessException`; a database down at transaction start throws `CannotCreateTransactionException` | Reasoning about the QA4 path | Catch `TransactionException` too (later replaced by in-memory quotas) |
| 5 | Red-team script had 28 attacks, not 30, and the default rate limit (600/min) would have blocked the QA2 load of 100 calls/s | Counting the list; checking limits against QA2 | Two attacks added; limits raised; quotas counted in memory |
| 6 | SSE parser `split("\n")` dropped the empty line that ends an event | `InvokerHelpersTest` failed on my machine | `split("\n", -1)` |
| 7 | QA scripts asked for tokens without `scope`, so every call got 403 | First live run of `bootstrap.py` | Request the client's scope |
| 8 | Mock tool server ignored chunked request bodies: MCP calls failed, refunds had null amounts, webhooks were empty | Demo output (`amountBdt: null`, "initialize failed HTTP 202") | Decode chunked bodies |
| 9 | NID regex matched 13-digit Bangladeshi phone numbers | Demo showed `+[REDACTED_NID]` in the phone field | Narrower pattern and a new test assertion |
| 10 | Fail-safe depended on Spring's shared scheduler; other jobs blocked on database timeouts delayed outage detection, so medium risk stayed allowed | QA4 with the database verified down | Dedicated refresh thread, staleness backstop, quota flush stops early |
| 11 | k6 script edit used an object key expression without brackets | k6 refused to load the script | `[expr]: value` |
| 12 | Two exception handlers with equal order made a duplicate tool return 500 instead of 409 | CI integration test (`ToolRegistryControllerTest`) | Registry handler gets highest precedence |
| 13 | Docker healthcheck for mock-tools used `localhost`; in the Alpine image that resolves to IPv6, where the server does not listen | CI quality-attributes job: container unhealthy | `127.0.0.1` in the healthcheck |

Not an AI error, but recorded: this Mac had someone else's e-mail in the global git config,
so my first pushed commits showed another account. I set my own identity and rewrote only
those commits' author fields before pushing.

## What I verified myself

- `mvn test` (unit + ArchUnit): 74/74 on macOS; CI run 1: 93/94 with Testcontainers (fixed in `c7315ff`).
- QA1-QA4 results: see `docs/evidence-report.md` and `qa/results/`.
- Parts I can explain in the live defence: `GatewayService` and the guard chain, `PolicyEngine`
  and `PolicyCache` fail-safe, `ApprovalState`, the audit hash chain and its verification.
