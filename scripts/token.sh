#!/usr/bin/env bash
# Prints an access token for a registered client, e.g.
#   ./scripts/token.sh agentgate-admin
#   TOKEN=$(./scripts/token.sh support-bot)
set -euo pipefail
cd "$(dirname "$0")/.."
python3 -c "import sys; sys.path.insert(0, 'qa'); import aglib; print(aglib.token(sys.argv[1]))" "${1:-agentgate-admin}"
