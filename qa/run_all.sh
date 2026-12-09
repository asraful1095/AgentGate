#!/usr/bin/env bash
# Runs every quality-attribute measure against the compose stack and leaves
# raw outputs in qa/results/. Usage: ./qa/run_all.sh [--full-qa4]
set -uo pipefail
cd "$(dirname "$0")/.."
status=0
python3 scripts/bootstrap.py || exit 1
echo "== QA1 security";      python3 qa/qa1_redteam.py      || status=1
echo "== QA3 auditability";  python3 qa/qa3_audit.py        || status=1
echo "== QA2 performance";   docker compose --profile qa run --rm k6 || status=1
python3 qa/qa2_overhead_metric.py || status=1
echo "== QA4 fail-safe";     python3 qa/qa4_failsafe.py ${1:+--full} || status=1
echo "QA5 is a timed human test: see qa/QA5-adoption-guide.md"
exit $status
