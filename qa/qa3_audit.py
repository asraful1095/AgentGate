#!/usr/bin/env python3
"""QA3 Auditability.
1. For a fresh call, an auditor finds who made it, on whose behalf, what it
   did and which rule allowed it - timed, must be under 1 minute.
2. Editing any stored audit row is detected by verify.
The tamper step edits one row through psql in the postgres container and
then restores it, so the chain is valid again afterwards."""
import json
import subprocess
import sys
import time

import aglib

import os
if os.environ.get("AG_NATIVE") == "1":
    PSQL = ["psql", "-d", os.environ.get("AG_DB_NAME", "agentgate_new"), "-At", "-c"]
else:
    PSQL = ["docker", "compose", "exec", "-T", "postgres", "psql", "-U", "agentgate_user",
            "-d", "agentgate_db", "-At", "-c"]


def psql(sql):
    return subprocess.run(PSQL + [sql], check=True, capture_output=True, text=True,
                          cwd=aglib.ROOT).stdout.strip()


def main():
    aglib.wait_until_ready()
    status, outcome, _ = aglib.call("support-bot", "get_customer", {"customerId": "cust-1005"}, "cust-1005")
    call_id = outcome["callId"]

    start = time.perf_counter()
    status, rows, _ = aglib.admin("GET", f"/api/audit/calls/{call_id}")
    found = time.perf_counter() - start
    row = rows[0]
    answer = {"who (agent)": row["agentId"], "on whose behalf": row["endUserId"],
              "what it did": f"{row['toolName']} -> {row['decision']} ({row['detail']})",
              "which rule": f"{row['ruleId']} (policy v{row['policyVersion']})",
              "arguments (redacted)": row["argumentsRedacted"], "traceId": row["traceId"]}
    print("Auditor lookup for call", call_id, "took", round(found, 3), "s")
    print(json.dumps(answer, indent=2))

    status, before, _ = aglib.admin("GET", "/api/audit/verify")
    target = psql("SELECT id FROM governance_audit ORDER BY id DESC OFFSET 3 LIMIT 1")
    original = psql(f"SELECT decision FROM governance_audit WHERE id = {target}")
    psql(f"UPDATE governance_audit SET decision = 'EXECUTED_EDITED' WHERE id = {target}")
    status_t, tampered, _ = aglib.admin("GET", "/api/audit/verify")
    psql(f"UPDATE governance_audit SET decision = '{original}' WHERE id = {target}")
    status_r, restored, _ = aglib.admin("GET", "/api/audit/verify")
    print("verify before:", before)
    print("verify after editing row", target, ":", tampered)
    print("verify after restoring:", restored)

    summary = {"lookupSeconds": round(found, 3), "lookupUnderOneMinute": found < 60,
               "answer": answer, "verifyBefore": before, "editedRowId": int(target),
               "verifyAfterEdit": tampered, "verifyAfterRestore": restored,
               "tamperDetected": tampered["valid"] is False and tampered["firstInvalidRowId"] == int(target),
               }
    summary["pass"] = summary["lookupUnderOneMinute"] and summary["tamperDetected"] \
        and before["valid"] and restored["valid"]
    print("Raw results:", aglib.save("qa3", summary))
    print("PASS" if summary["pass"] else "FAIL")
    sys.exit(0 if summary["pass"] else 1)


if __name__ == "__main__":
    main()
