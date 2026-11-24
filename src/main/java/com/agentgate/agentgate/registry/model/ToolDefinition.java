
package com.agentgate.agentgate.registry.model;

import java.util.Map;

public record ToolDefinition(
        String id,
        String name,
        String description,
        String endpointUrl,
        String inputSchema,
        RiskLevel riskLevel,
        String owningTeam,
        ToolType toolType) {
    public enum ToolType {
        REST,
        MCP
    }
}
