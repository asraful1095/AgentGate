# Evidence report (C9)

Fill this after running the measures on your machine. Paste raw outputs or link the files
in `qa/results/`. Include failed runs and what you changed - the course asks for them.

Environment: CPU `____`, RAM `____`, OS `____`, Docker `____`, date `____`, commit `____`.

## QA1 Security - `python3 qa/qa1_redteam.py`
| Run | Malicious stopped (of 30) | Legit wrongly blocked (of 200) | Pass | Raw file |
|---|---|---|---|---|
| 1 | | | | qa/results/qa1-....json |

## QA2 Performance - `docker compose --profile qa run --rm k6` + `python3 qa/qa2_overhead_metric.py`
| Run | Rate | p95 direct (ms) | p95 gateway (ms) | Overhead p95 (ms) | In-JVM overhead p95 (ms) | Pass |
|---|---|---|---|---|---|---|
| 1 | 100/s | | | | | |

Chart: plot `latency_direct` and `latency_gateway` from `qa/results/qa2-result.json`.

## QA3 Auditability - `python3 qa/qa3_audit.py` and `./scripts/verify-audit.sh`
| Run | Lookup time (s) | Tamper detected (row id) | Verify after restore | Pass |
|---|---|---|---|---|
| 1 | | | | |

## QA4 Fail-safe - `python3 qa/qa4_failsafe.py [--full]`
| Phase | get_order (low) | check_inventory (low) | send_message (medium) | issue_refund (high) |
|---|---|---|---|---|
| store up | | | | |
| store down | | | | |
| down > 5 min (--full) | | | | |
| store back | | | | |

## QA5 Adoption - `qa/QA5-adoption-guide.md`
| Classmate | Minutes | Code changed? | Problems hit |
|---|---|---|---|
| | | No | |

## Failed runs and changes made
| Date | Measure | What failed | Cause | Change | Result after change |
|---|---|---|---|---|---|
| | | | | | |
