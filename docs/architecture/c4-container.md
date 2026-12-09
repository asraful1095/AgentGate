# C4 Level 2 - Containers (docker-compose)

```mermaid
flowchart TB
    subgraph compose["docker compose (8 GB laptop, ~1.6 GB used)"]
        auth["auth-server<br/>Spring Boot 4, Spring Authorization Server<br/>:9000"]
        gw["agentgate<br/>Spring Boot 4, Spring MVC on virtual threads<br/>:8080 - MCP, REST, web pages, actuator"]
        db[("postgres 16<br/>registry, policies, approvals,<br/>quotas, kill switches, audit chain")]
        mock["mock-tools<br/>Python - Shop REST API, MCP server,<br/>webhook sink :8081"]
        k6["k6 (profile qa)<br/>load generator for QA2"]
    end
    agent["agents / QA scripts"] --> gw
    agent --> auth
    gw -- "JWKS" --> auth
    gw -- "JDBC (Hikari)" --> db
    gw -- "HTTP + W3C traceparent" --> mock
    gw -- "webhooks" --> mock
    k6 --> gw
    k6 --> mock
```

| Container | Technology | Responsibility |
|---|---|---|
| agentgate | Java 21, Spring Boot 4.2, MVC + virtual threads | Governance pipeline, MCP endpoint, admin APIs, web pages |
| auth-server | Spring Authorization Server | Issues client-credentials JWTs with `aud=agentgate` |
| postgres | PostgreSQL 16, Flyway migrations V1-V7 | Durable state; single source of truth for policies |
| mock-tools | Python stdlib | Stand-in downstream tools for demos and QA runs |
