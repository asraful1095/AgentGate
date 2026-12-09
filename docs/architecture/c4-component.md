# C4 Level 3 - Components of the agentgate container

Each box is a top-level package (module). ArchUnit (`ArchitectureTest`) enforces that the
module graph is acyclic and that the arrows below are the only allowed directions.

```mermaid
flowchart TB
    mcp["mcp<br/>McpGatewayController"]
    gwc["gateway<br/>GatewayController, GatewayService (facade),<br/>CallGuard chain, ResultFilters,<br/>PolicyAuthorizationManager, ToolDirectory"]
    inv["gateway.invoke<br/>ToolInvocationService (decorator + circuit breaker)<br/>RestToolInvoker, McpToolInvoker (adapters)"]
    reg["registry<br/>ToolRegistryService, OpenApiImporter, ToolCatalog"]
    pol["policy<br/>PolicyEngine, PolicyCache, PersistentPolicyService"]
    appr["approval<br/>ApprovalService, ApprovalState, notifiers"]
    ks["killswitch<br/>KillSwitchService"]
    lim["limits<br/>RateLimiter, QuotaService, BlastRadiusLimiter, AlertService"]
    hl["health<br/>ToolHealthService (Resilience4j)"]
    aud["audit<br/>AuditEventListener, AuditWriter, AuditService"]
    agt["agents<br/>AgentDirectory (clearance)"]
    cmn["common<br/>CallContext, Redactor, Json, properties, Problem Details"]
    sec["security<br/>SecurityConfig (resource server, method security)"]

    mcp --> gwc
    gwc --> inv
    gwc --> reg & pol & appr & ks & lim & hl & agt
    inv --> hl
    ks --> appr & reg
    appr -. "ApprovedCallExecutor port<br/>(implemented by GatewayService)" .-> gwc
    gwc -- "AuditEvent" --> aud
    appr -- "AuditEvent" --> aud
    ks -- "AuditEvent" --> aud
```

## Request path of one call

```mermaid
sequenceDiagram
    participant A as Agent
    participant S as Spring Security
    participant G as GatewayService
    participant C as Guard chain
    participant P as ApprovalService
    participant T as ToolInvocationService
    participant F as Result filters
    participant L as AuditWriter
    A->>S: tools/call (Bearer JWT, X-On-Behalf-Of)
    S->>G: ToolCall(agent, end user, clearance)
    G->>C: resolve, kill switch, health, schema, policy, rate, quota, blast radius, approval
    alt blocked
        C-->>G: Block(outcome, rule)
    else high risk
        C-->>G: Hold
        G->>P: create PENDING approval (webhook + page)
    else allowed
        G->>T: invoke inside circuit breaker, per-tool timeout
        T-->>G: ToolResult
        G->>F: redact by clearance, truncate
    end
    G-)L: AuditEvent (after commit, hash-chained by single writer)
    G-->>A: CallOutcome (outcome, rule, approvalId, result)
```
