package com.agentgate.agentgate.registry.dto;

import com.agentgate.agentgate.registry.model.ToolDefinition;

import java.util.List;

public record OpenApiImportResult(
        List<ToolDefinition> imported,
        List<String> skipped) {
}
