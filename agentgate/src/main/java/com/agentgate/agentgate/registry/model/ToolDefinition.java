package com.agentgate.agentgate.registry.model;

/**
 * A tool behind the gateway (FR1). REST tools are called with
 * {@code httpMethod} on {@code endpointUrl}; MCP tools are called with
 * JSON-RPC {@code tools/call} on {@code endpointUrl}, using
 * {@code remoteToolName} (or {@code name}) as the downstream tool name.
 */
public record ToolDefinition(
        String id,
        String name,
        String description,
        String endpointUrl,
        String inputSchema,
        RiskLevel riskLevel,
        String owningTeam,
        ToolType toolType,
        String httpMethod,
        boolean writeOperation,
        int timeoutMs,
        String remoteToolName) {

    public enum ToolType {
        REST,
        MCP
    }

    /** Compatibility constructor used by older callers and tests. */
    public ToolDefinition(
            String id,
            String name,
            String description,
            String endpointUrl,
            String inputSchema,
            RiskLevel riskLevel,
            String owningTeam,
            ToolType toolType) {
        this(id, name, description, endpointUrl, inputSchema, riskLevel,
                owningTeam, toolType, "POST", true, 3000, null);
    }

    public String downstreamName() {
        return remoteToolName == null || remoteToolName.isBlank()
                ? name
                : remoteToolName;
    }
}
