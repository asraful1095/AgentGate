#!/usr/bin/env python3
"""Measures two timings for the ADRs:
  ADR-0005: policy publish -> first call that sees the new rule
  ADR-0006: approver clicks approve -> agent's status shows EXECUTED
Run against the running stack (python3 qa/measure_timings.py)."""
import time

import aglib

POLL = 0.1


def get_order():
    return aglib.call("demo-agent", "get_order", {"orderId": "ORD-1"})


def measure_publish():
    status, body, _ = get_order()
    if body.get("outcome") != "EXECUTED":
        raise SystemExit(f"demo-agent get_order should work before the test, got {status} {body}")
    _, current, _ = aglib.admin("GET", "/api/policies")
    old_version = current["version"]
    rules = current["rules"] + [{"id": "timing_block", "agentId": "demo-agent",
                                 "toolName": "get_order", "effect": "DENY"}]
    start = time.perf_counter()
    status, published, _ = aglib.admin("POST", "/api/policies/publish",
                                       {"expectedVersion": old_version, "rules": rules,
                                        "comment": "timing test"})
    if status != 200:
        raise SystemExit(f"publish failed: {status} {published}")
    seconds = None
    while time.perf_counter() - start < 60:
        _, body, _ = get_order()
        if body.get("outcome") == "DENIED_BY_POLICY":
            seconds = time.perf_counter() - start
            break
        time.sleep(POLL)
    status, rolled, _ = aglib.admin("POST", "/api/policies/rollback", {"targetVersion": old_version})
    print(f"rollback to version {old_version}: HTTP {status} {rolled}")
    return {"oldVersion": old_version, "publishedVersion": published["publishedVersion"],
            "publishToEnforcementSeconds": None if seconds is None else round(seconds, 2)}


def measure_approval():
    aglib.admin("POST", "/api/limits/reset")
    start = time.perf_counter()
    status, held, _ = aglib.call("support-bot", "issue_refund",
                                 {"orderId": "ORD-5", "customerId": "cust-1005", "amountBdt": 500},
                                 "cust-1005")
    hold_ms = (time.perf_counter() - start) * 1000
    if held.get("outcome") != "PENDING_APPROVAL":
        raise SystemExit(f"refund should be held, got {status} {held}")
    approval = held["approvalId"]
    start = time.perf_counter()
    status, body, _ = aglib.request("POST", f"{aglib.GATEWAY}/api/approvals/{approval}/approve",
                                    "agentgate-approver", body={"note": "timing test"})
    if status != 200:
        raise SystemExit(f"approve failed: {status} {body}")
    seconds, state = None, None
    while time.perf_counter() - start < 60:
        _, view, _ = aglib.request("GET", f"{aglib.GATEWAY}/api/gateway/calls/{approval}", "support-bot")
        state = view.get("state") if isinstance(view, dict) else None
        if state in ("EXECUTED", "FAILED"):
            seconds = time.perf_counter() - start
            break
        time.sleep(POLL)
    return {"approvalId": approval, "finalState": state, "holdLatencyMs": round(hold_ms, 1),
            "approveToAgentResultSeconds": None if seconds is None else round(seconds, 2)}


def main():
    aglib.wait_until_ready()
    result = {**measure_publish(), **measure_approval()}
    for key, value in result.items():
        print(f"{key}: {value}")
    print("saved:", aglib.save("timings", result))


if __name__ == "__main__":
    main()
