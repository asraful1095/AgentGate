# ADR-0002: Hand-written MCP endpoint and MCP client adapter

## Context
FR1 requires one MCP endpoint through which agents see *their permitted* tools, and every
`tools/call` must go through the governance pipeline with the caller's verified identity.
Downstream MCP servers must also be callable (consumed) as tools.

## Options
1. **Spring AI MCP server starter** (`spring-ai-starter-mcp-server-webmvc`) with
   `ToolCallback` beans. The tool list is global per server instance, built at start-up; the
   callback receives arguments but not the HTTP request, so per-agent filtering and the
   `X-On-Behalf-Of` end user would need thread-local workarounds, and tools registered at
   runtime need `McpSyncServer.addTool` plus list-changed notifications.
2. **Spring AI MCP client starter** for downstream servers: keeps long-lived client
   sessions configured in properties; tools registered at runtime through the registry would
   need clients created programmatically, outside the starter's configuration model.
3. **Own JSON-RPC endpoint and adapter**: a `@RestController` on `/mcp` implementing
   `initialize`, `ping`, `tools/list`, `tools/call` (Streamable HTTP, JSON response mode), and
   an `McpToolInvoker` adapter that performs the handshake and `tools/call` over `RestClient`.

## Decision
Option 3. The endpoint is ~250 lines, uses the same Spring Security filter chain as the REST
API, filters `tools/list` with `ToolDirectory` (policy + kill switch + circuit breaker) per
agent, and hands `tools/call` to the same `GatewayService` as the REST entry point.
The protocol subset is documented in `McpGatewayController` and covered by
`McpEndpointIntegrationTest`.

## Consequences
- + Per-agent tool lists and end-user identity with no thread-local tricks.
- + Tools added through the registry are visible within 5 s without a restart (QA5).
- + One pipeline for MCP and REST callers; one place to test.
- − We own protocol compatibility (versions 2024-11-05 to 2025-06-18 are accepted); server
  push (SSE streams, `listChanged` notifications) is not offered.
- − The course's "Spring AI starters" focus is not used directly. If the instructor requires
  it, Option 1 can wrap `GatewayService` with a `ToolCallbackProvider`; the pipeline needs no change.

## Evidence
- `McpEndpointIntegrationTest` (tools/list filtering, downstream MCP call, error codes).
- QA5 pilot by the author: a new REST tool imported, set to low risk and allowed by one rule in
  about 7 minutes with no code change, visible to the agent at once (`qa5-20261210-005712.json`).
  Classmate time: `TODO(evidence)` minutes.
