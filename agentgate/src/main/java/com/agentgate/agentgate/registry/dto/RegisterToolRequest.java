package com.agentgate.agentgate.registry.dto;

import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterToolRequest(
        @NotBlank(message = "Tool name is required")
        @Size(max = 120)
        @Pattern(regexp = "^[a-z][a-z0-9_]*$", message = "Invalid tool name")
        String name,
        @NotBlank(message = "Description is required") @Size(max = 500) String description,
        @NotBlank(message = "Endpoint URL is required") @Size(max = 2048) String endpointUrl,
        @NotBlank(message = "Input schema is required") String inputSchema,
        @NotNull(message = "Risk level is required") RiskLevel riskLevel,
        @NotBlank(message = "Owning team is required") @Size(max = 120) String owningTeam,
        @NotNull(message = "Tool type is required") ToolType toolType,
        @Pattern(regexp = "^(GET|POST|PUT|PATCH|DELETE)$", message = "Invalid HTTP method")
        String httpMethod,
        Boolean writeOperation,
        @Min(100) @Max(60000) Integer timeoutMs,
        @Size(max = 120) String remoteToolName) {

    /** Compatibility constructor: defaults for invocation settings. */
    public RegisterToolRequest(
            String name,
            String description,
            String endpointUrl,
            String inputSchema,
            RiskLevel riskLevel,
            String owningTeam,
            ToolType toolType) {
        this(name, description, endpointUrl, inputSchema, riskLevel,
                owningTeam, toolType, null, null, null, null);
    }

    public String effectiveHttpMethod() {
        return httpMethod == null ? "POST" : httpMethod;
    }

    public boolean effectiveWriteOperation() {
        if (writeOperation != null) {
            return writeOperation;
        }
        return !"GET".equals(effectiveHttpMethod());
    }

    public int effectiveTimeoutMs() {
        return timeoutMs == null ? 3000 : timeoutMs;
    }
}
