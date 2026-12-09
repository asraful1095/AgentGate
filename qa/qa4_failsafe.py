#!/usr/bin/env python3
"""QA4 Fail-safe availability. Stops PostgreSQL (the policy store) and checks:
medium- and high-risk tools fail closed; low-risk tools keep working on the
last known policy. With --full it also waits past the 5-minute window and
checks that low-risk tools then fail closed too. PostgreSQL is restarted
at the end."""
import subprocess
import sys
import time

import aglib


def compose(*args):
    import os
    if os.environ.get("AG_NATIVE") == "1":
        pg_bin = "/Applications/Postgres.app/Contents/Versions/18/bin"
        data = os.path.expanduser("~/Library/Application Support/Postgres/var-18")
        if args[0] == "stop":
            subprocess.run([pg_bin + "/pg_ctl", "-D", data, "stop", "-m", "fast"], check=True)
            if subprocess.run([pg_bin + "/psql", "-d", "postgres", "-c", "select 1"],
                              capture_output=True).returncode == 0:
                raise SystemExit("PostgreSQL is still running - QA4 aborted, result not valid")
            print("PostgreSQL stopped (verified)")
        else:
            subprocess.run([pg_bin + "/pg_ctl", "-D", data, "-l", "/tmp/agentgate-pg.log", "-w", "start"], check=True)
        return
    subprocess.run(["docker", "compose", *args], check=True, cwd=aglib.ROOT,
                   capture_output=True, text=True)


def probe(label):
    rows = []
    for name, agent, tool, args, user in [
            ("low  get_order", "support-bot", "get_order", {"orderId": "ORD-3"}, "cust-1003"),
            ("low  check_inventory", "analytics-bot", "check_inventory", {"sku": "SKU-9"}, None),
            ("med  send_message", "support-bot", "send_message",
             {"customerId": "cust-1003", "text": "hello"}, "cust-1003"),
            ("high issue_refund", "support-bot", "issue_refund",
             {"orderId": "ORD-3", "customerId": "cust-1003", "amountBdt": 100}, "cust-1003")]:
        status, body, elapsed = aglib.call(agent, tool, args, user)
        outcome = (body.get("outcome") if isinstance(body, dict) else None) or f"HTTP_{status}"
        rows.append({"phase": label, "call": name, "outcome": outcome,
                     "rule": body.get("ruleId") if isinstance(body, dict) else None,
                     "ms": round(elapsed * 1000)})
        print(f"[{label}] {name:22} {outcome:20} {rows[-1]['rule']}  {rows[-1]['ms']} ms")
    return rows


def main():
    full = "--full" in sys.argv
    aglib.wait_until_ready()
    aglib.token("support-bot"), aglib.token("analytics-bot")  # fetch tokens before the outage
    aglib.admin("POST", "/api/limits/reset")
    rows = probe("store up")
    compose("stop", "postgres")
    try:
        time.sleep(12)  # > two policy refresh intervals
        down = probe("store down")
        rows += down
        ok = (down[0]["outcome"] == "EXECUTED" and down[1]["outcome"] == "EXECUTED"
              and down[2]["outcome"] == "DENIED_BY_POLICY" and down[3]["outcome"] == "DENIED_BY_POLICY")
        if full:
            print("Waiting 5 minutes for the fail-safe window to pass ...")
            time.sleep(300)
            late = probe("down > 5 min")
            rows += late
            ok = ok and late[0]["outcome"] == "DENIED_BY_POLICY"
    finally:
        compose("start", "postgres")
    time.sleep(15)
    rows += probe("store back")
    result = {"pass": ok, "rows": rows}
    print("Raw results:", aglib.save("qa4", result))
    print("PASS" if ok else "FAIL")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
