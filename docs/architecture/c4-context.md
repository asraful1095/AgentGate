# C4 Level 1 - System context

```mermaid
flowchart LR
    agent["AI agent<br/>(scripted MCP client, e.g. support-bot)"]
    approver["Approver<br/>(human)"]
    admin["Administrator / security reviewer"]
    auditor["Auditor"]
    dev["Tool developer"]
    ag[["AgentGate<br/>governance gateway"]]
    idp["Authorization server<br/>(OAuth2 client credentials)"]
    tools["Downstream tools<br/>REST APIs and MCP servers"]
    hook["Chat / webhook receiver"]

    agent -- "MCP tools/list, tools/call<br/>or REST /api/gateway/calls" --> ag
    agent -- "client credentials" --> idp
    ag -- "validates JWT (JWKS)" --> idp
    ag -- "governed, redacted calls" --> tools
    ag -- "approval requests, alerts" --> hook
    approver -- "approve / reject / edit" --> ag
    admin -- "policies, tools, kill switch" --> ag
    auditor -- "search, export, verify" --> ag
    dev -- "import OpenAPI, set risk" --> ag
```

AgentGate is the single front door between agents and tools. Agents never talk to tools
directly; every call is identified, policy-checked, possibly held for a human, limited,
redacted and recorded.
