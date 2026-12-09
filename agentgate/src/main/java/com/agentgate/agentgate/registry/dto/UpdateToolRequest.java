package com.agentgate.agentgate.registry.dto;

import com.agentgate.agentgate.registry.model.RiskLevel;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** Partial update: null fields are left unchanged. */
public record UpdateToolRequest(
        RiskLevel riskLevel,
        @Size(min = 1, max = 120) String owningTeam,
        @Size(min = 1, max = 500) String description,
        Boolean writeOperation,
        @Min(100) @Max(60000) Integer timeoutMs) {
}
