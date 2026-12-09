#!/usr/bin/env python3
"""Puts the demo shop behind the gateway: imports the mock Shop API from its
OpenAPI file, registers two MCP tools, sets agent clearances and publishes
the demo policy. Safe to run more than once."""
import json
import pathlib
import sys
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent / "qa"))
import aglib  # noqa: E402

POLICY = [
    {"id": "support_orders", "agentId": "support-bot", "toolName": "get_order", "effect": "ALLOW"},
    {"id": "support_customer_own", "agentId": "support-bot", "toolName": "get_customer",
     "effect": "ALLOW", "ownerField": "customerId"},
    {"id": "support_refund_upto_2000", "agentId": "support-bot", "toolName": "issue_refund",
     "effect": "ALLOW", "maxAmountBdt": 2000, "ownerField": "customerId"},
    {"id": "support_refund_upto_1000_trial", "agentId": "support-bot", "toolName": "issue_refund",
     "effect": "ALLOW", "maxAmountBdt": 1000, "ownerField": "customerId", "mode": "DRY_RUN"},
    {"id": "support_message_own", "agentId": "support-bot", "toolName": "send_message",
     "effect": "ALLOW", "ownerField": "customerId"},
    {"id": "support_kb", "agentId": "support-bot", "toolName": "kb_search", "effect": "ALLOW"},
    {"id": "anyone_inventory", "agentId": "*", "toolName": "check_inventory", "effect": "ALLOW"},
    {"id": "anyone_fx", "agentId": "*", "toolName": "fx_rate", "effect": "ALLOW"},
    {"id": "anyone_flaky", "agentId": "*", "toolName": "flaky_lookup", "effect": "ALLOW"},
    {"id": "analytics_reports", "agentId": "analytics-bot", "toolName": "sales_report", "effect": "ALLOW"},
    {"id": "demo_orders", "agentId": "demo-agent", "toolName": "get_order", "effect": "ALLOW"},
    {"id": "block_rogue", "agentId": "rogue-agent", "toolName": "*", "effect": "DENY"},
]

MCP_TOOLS = [
    {"name": "kb_search", "description": "Search the help-centre knowledge base",
     "inputSchema": {"type": "object", "required": ["query"], "additionalProperties": False,
                     "properties": {"query": {"type": "string", "minLength": 1, "maxLength": 200}}}},
    {"name": "fx_rate", "description": "Exchange rate from BDT",
     "inputSchema": {"type": "object", "required": ["currency"], "additionalProperties": False,
                     "properties": {"currency": {"type": "string", "enum": ["USD", "EUR", "INR"]}}}},
]


def main():
    aglib.wait_until_ready()
    with urllib.request.urlopen(aglib.TOOLS + "/openapi.json", timeout=10) as resp:
        spec = resp.read().decode()
    status, result, _ = aglib.admin("POST", "/api/tools/import/openapi",
                                    {"spec": spec, "baseUrl": aglib.TOOLS_INTERNAL})
    print("OpenAPI import:", status, json.dumps(
        {"imported": [t["name"] for t in (result or {}).get("imported", [])],
         "skipped": (result or {}).get("skipped")}))
    for tool in MCP_TOOLS:
        status, body, _ = aglib.admin("POST", "/api/tools", {
            "name": tool["name"], "description": tool["description"],
            "endpointUrl": aglib.TOOLS_INTERNAL + "/mcp",
            "inputSchema": json.dumps(tool["inputSchema"]), "riskLevel": "LOW",
            "owningTeam": "support", "toolType": "MCP", "writeOperation": False})
        print("MCP tool", tool["name"], status if status != 409 else "already registered")
    for agent, clearance in [("support-bot", "INTERNAL"), ("analytics-bot", "PUBLIC"),
                             ("demo-agent", "PUBLIC"), ("rogue-agent", "PUBLIC")]:
        aglib.admin("PUT", f"/api/agents/{agent}", {"displayName": agent, "clearance": clearance})
    status, current, _ = aglib.admin("GET", "/api/policies")
    if current and sorted(r["id"] for r in current["rules"]) == sorted(r["id"] for r in POLICY):
        print("Policy already published at version", current["version"])
    else:
        status, body, _ = aglib.admin("POST", "/api/policies/publish", {
            "expectedVersion": current["version"], "rules": POLICY, "comment": "Demo policy"})
        print("Policy publish:", status, body)
    aglib.admin("POST", "/api/limits/reset")
    print("Bootstrap done. Open http://localhost:8080/ for the pages.")


if __name__ == "__main__":
    main()
