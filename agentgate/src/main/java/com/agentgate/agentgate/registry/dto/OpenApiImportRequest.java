package com.agentgate.agentgate.registry.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Import REST operations from an OpenAPI 3 document (JSON or YAML text).
 * {@code baseUrl} overrides {@code servers[0].url}; {@code namePrefix}
 * is prepended to every generated tool name.
 */
public record OpenApiImportRequest(
        @NotBlank @Size(max = 2_000_000) String spec,
        @Size(max = 2048) String baseUrl,
        @Size(max = 120) String owningTeam,
        @Pattern(regexp = "^$|^[a-z][a-z0-9_]{0,30}$") String namePrefix) {
}
