
package com.agentgate.agentgate.registry.dto;

import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterToolRequest(

        @NotBlank(message = "Tool name is required") @Pattern(regexp = "^[a-z][a-z0-9_]*$", message = "Invalid tool name") String name,

        @NotBlank(message = "Description is required") @Size(max = 500) String description,

        @NotBlank(message = "Endpoint URL is required") String endpointUrl,

        @NotBlank(message = "Input schema is required") String inputSchema,

        @NotNull(message = "Risk level is required") RiskLevel riskLevel,

        @NotBlank(message = "Owning team is required") String owningTeam,

        @NotNull(message = "Tool type is required") ToolType toolType) {
}
