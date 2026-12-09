# AI usage log (C11)

Keep this honest and up to date: tools used, key prompts, and at least three cases where
the AI's output was wrong or incomplete, how that was found and how it was fixed.
The entries below are real cases from the AI-assisted completion session; add your own.

## Tools
| Tool | Used for |
|---|---|
| Claude (claude.ai, agent mode) | Gap analysis against the CSE 444 requirements; generating the guard chain, approval lifecycle, audit writer, MCP endpoint, QA scripts and documentation drafts |
| `____` | `____` |

## Key prompts
1. "my project agentgate doc file is requirement and zip file my project code check koro koto tuku complete" - produced the FR/QA/C gap analysis.
2. "puro kaj ta complete kore dao ekta zip kore" - produced the completed code base and docs.
3. `____`

## Cases where the AI was wrong or incomplete
| # | What the AI produced | How it was found | Fix |
|---|---|---|---|
| 1 | A scripted edit to `ToolInputValidator` silently did nothing: the AI matched text without the blank lines that are really in the file | Checked the file with `grep` after the edit; the new method was missing | Re-applied the change with an exact-match edit and re-checked |
| 2 | SQL in `ApprovalRepository.transition` used `CASE WHEN ? IS NULL ...`; PostgreSQL cannot infer the type of an untyped NULL parameter there ("could not determine data type") | Reviewed the statement and ran it with `PREPARE` against a real PostgreSQL 16 using untyped NULLs | Replaced with `COALESCE(?, arguments_sha256)`, verified with `PREPARE`/`EXECUTE` |
| 3 | The quota fallback stored `skipDatabaseUntil` as a `System.nanoTime()` deadline initialised to 0; `nanoTime()` can be negative, which could disable the database permanently | Code review of the fallback path | Replaced with a `databaseDown` flag plus elapsed-time comparison (`now - since < 15 s`) |
| 4 | The quota fallback caught only `DataAccessException`, but a database that is down at transaction start throws `CannotCreateTransactionException` (a `TransactionException`), so QA4 would have failed | Reasoning about the QA4 outage path | Catch `DataAccessException | TransactionException` |
| 5 | The approvals page re-rendered every 3 s and wiped arguments an approver was editing | Read-through of the page logic | Re-render only when the set of pending IDs changes |
| 6 | `____` (add yours, e.g. compile errors you hit when building) | | |

## What I verified myself
- `mvn verify` result: `____`
- `docker compose up` + `qa/run_all.sh` result: `____`
- Parts I can explain in the live defence: `____`
