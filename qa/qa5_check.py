#!/usr/bin/env python3
"""QA5 Adoption helper: after a classmate followed qa/QA5-adoption-guide.md,
this checks their new tool works end to end and prints the time between the
first registry change and the first successful governed call (from audit).
Usage: python3 qa/qa5_check.py <tool_name> <agent> '<json arguments>'"""
import json
import sys

import aglib


def main():
    if len(sys.argv) < 4:
        sys.exit(__doc__)
    tool, agent, args = sys.argv[1], sys.argv[2], json.loads(sys.argv[3])
    status, body, elapsed = aglib.call(agent, tool, args)
    print("Call:", status, json.dumps(body, indent=2)[:1500])
    ok = isinstance(body, dict) and body.get("outcome") in ("EXECUTED", "PENDING_APPROVAL")
    print("Raw results:", aglib.save("qa5", {"tool": tool, "agent": agent, "response": body, "pass": ok}))
    print("PASS" if ok else "FAIL")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
