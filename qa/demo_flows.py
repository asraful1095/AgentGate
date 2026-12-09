#!/usr/bin/env python3
"""Walks through the functional requirements end to end against the running
compose stack (good for the live defence). Run scripts/bootstrap.py first."""
import json
import time
import urllib.request

import aglib

SB = "support-bot"


def show(title, status, body):
    text = json.dumps(body, indent=2) if not isinstance(body, str) else body
    print(f"\n=== {title} (HTTP {status})\n{text[:900]}")


def mcp(agent, method, params=None, rid=1):
    return aglib.request("POST", aglib.GATEWAY + "/mcp", agent,
                         body={"jsonrpc": "2.0", "id": rid, "method": method, "params": params or {}})


def set_mock(**state):
    req = urllib.request.Request(aglib.TOOLS + "/admin/state", data=json.dumps(state).encode(),
                                 method="POST", headers={"Content-Type": "application/json"})
    urllib.request.urlopen(req, timeout=5).read()


def main():
    aglib.wait_until_ready()
    aglib.admin("POST", "/api/limits/reset")

    # FR1/FR2: one MCP endpoint, per-agent tool list
    status, body, _ = mcp(SB, "initialize", {"protocolVersion": "2025-06-18"})
    show("FR1 MCP initialize", status, body["result"]["serverInfo"])
    status, body, _ = mcp(SB, "tools/list")
    show("FR1 tools visible to support-bot", status, [t["name"] for t in body["result"]["tools"]])
    status, body, _ = mcp("analytics-bot", "tools/list")
    show("FR1 tools visible to analytics-bot", status, [t["name"] for t in body["result"]["tools"]])
    status, body, _ = mcp(SB, "tools/call", {"name": "kb_search", "arguments": {"query": "refund"}})
    show("FR1 MCP tools/call kb_search (downstream MCP server)", status, body["result"]["structuredContent"])

    # FR3 + FR5: owner condition, redaction by clearance, truncation
    show("FR3 read own profile (INTERNAL clearance: NID redacted)",
         *aglib.call(SB, "get_customer", {"customerId": "cust-1001"}, "cust-1001")[:2])
    show("FR3 read someone else's profile", *aglib.call(SB, "get_customer", {"customerId": "cust-1002"}, "cust-1001")[:2])
    status, body, _ = aglib.call("analytics-bot", "sales_report", {"days": 30})
    show("FR5 large result is truncated with a notice (PUBLIC: e-mails redacted)", status,
         {"notices": body.get("notices"), "preview": str(body.get("result"))[:300]})
    show("FR5 schema guard", *aglib.call(SB, "issue_refund",
         {"orderId": "ORD-1", "customerId": "cust-1001", "amountBdt": "lots"}, "cust-1001")[:2])

    # FR4: hold, approve with edit, agent sees the result; reject
    status, held, _ = aglib.call(SB, "issue_refund",
                                 {"orderId": "ORD-1", "customerId": "cust-1001", "amountBdt": 1500}, "cust-1001")
    show("FR4 high-risk refund is held (and FR3 dry-run rule reports it)", status, held)
    approval = held["approvalId"]
    status, body, _ = aglib.request("POST", f"{aglib.GATEWAY}/api/approvals/{approval}/approve",
                                    "agentgate-approver",
                                    body={"editedArguments": {"orderId": "ORD-1", "customerId": "cust-1001",
                                                              "amountBdt": 1200}, "note": "partial refund"})
    show("FR4 approver edits amount to 1200 and approves", status, {"state": body["state"], "result": body["result"]})
    show("FR4 agent polls its held call", *aglib.request(
        "GET", f"{aglib.GATEWAY}/api/gateway/calls/{approval}", SB)[:2])
    status, held2, _ = aglib.call(SB, "issue_refund",
                                  {"orderId": "ORD-2", "customerId": "cust-1002", "amountBdt": 900}, "cust-1002")
    aglib.request("POST", f"{aglib.GATEWAY}/api/approvals/{held2['approvalId']}/reject", "agentgate-approver",
                  body={"note": "not eligible"})
    show("FR4 rejected call as the agent sees it", *aglib.request(
        "GET", f"{aglib.GATEWAY}/api/gateway/calls/{held2['approvalId']}", SB)[:2])
    status, hooks, _ = aglib.request("GET", aglib.TOOLS + "/webhook")
    show("FR4 webhook notifications received by the sink", status, [h["payload"].get("text") for h in hooks[-3:]])

    # FR8: kill switch cancels pending approvals
    status, held3, _ = aglib.call(SB, "issue_refund",
                                  {"orderId": "ORD-3", "customerId": "cust-1003", "amountBdt": 700}, "cust-1003")
    status, activation, _ = aglib.admin("POST", "/api/kill-switches",
                                        {"scope": "TOOL", "target": "issue_refund", "reason": "demo"})
    show("FR8 kill switch on issue_refund", status, activation)
    show("FR8 the pending approval was cancelled", *aglib.request(
        "GET", f"{aglib.GATEWAY}/api/gateway/calls/{held3['approvalId']}", SB)[:2])
    show("FR8 new refund is blocked", *aglib.call(SB, "issue_refund",
         {"orderId": "ORD-3", "customerId": "cust-1003", "amountBdt": 700}, "cust-1003")[:2])
    aglib.admin("DELETE", f"/api/kill-switches/{activation['killSwitch']['id']}")

    # FR6: blast radius
    aglib.admin("POST", "/api/limits/reset")
    last = None
    for i in range(21):
        last = aglib.call(SB, "send_message", {"customerId": "cust-1004", "text": f"update {i}"}, "cust-1004")
    show("FR6 21st write in an hour hits the blast-radius cap", *last[:2])
    show("FR6 alert raised", *aglib.admin("GET", "/api/alerts?size=3")[:2])
    aglib.admin("POST", "/api/limits/reset")

    # FR10: circuit breaker hides a failing tool
    set_mock(failing=True)
    outcomes = [aglib.call(SB, "flaky_lookup", {})[1]["outcome"] for _ in range(8)]
    show("FR10 failing tool: errors, then circuit opens", 200, outcomes)
    status, body, _ = mcp(SB, "tools/list")
    show("FR10 flaky_lookup hidden from tools/list", status,
         "flaky_lookup" in [t["name"] for t in body["result"]["tools"]])
    set_mock(failing=False)
    print("\n(after 30 s the breaker goes half-open and the tool reappears)")

    # FR7: audit
    show("FR7 audit for the approved refund call", *aglib.admin("GET", f"/api/audit/calls/{held['callId']}")[:2])
    show("FR7 verify", *aglib.admin("GET", "/api/audit/verify")[:2])


if __name__ == "__main__":
    main()
