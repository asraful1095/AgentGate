#!/usr/bin/env bash
# QA3 verify command. Runs the jar in "verify and exit" mode inside the
# running agentgate container and prints VALID or TAMPERED (exit code 2).
set -euo pipefail
cd "$(dirname "$0")/.."
docker compose exec -T agentgate java -jar /app/app.jar \
  --agentgate.audit.verify-and-exit=true --server.port=0 --logging.level.root=WARN
