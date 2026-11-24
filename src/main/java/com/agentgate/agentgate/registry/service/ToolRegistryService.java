
package com.agentgate.agentgate.registry.service;

import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.model.ToolDefinition;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ToolRegistryService {

    private final Map<String, ToolDefinition> tools = new ConcurrentHashMap<>();

    public synchronized ToolDefinition register(
            RegisterToolRequest request) {

        if (tools.values().stream()
                .anyMatch(tool -> tool.name()
                        .equals(request.name()))) {

            throw new IllegalArgumentException(
                    "Tool name already registered");
        }

        String id = UUID.randomUUID().toString();

        ToolDefinition tool = new ToolDefinition(
                id,
                request.name(),
                request.description(),
                request.endpointUrl(),
                request.inputSchema(),
                request.riskLevel(),
                request.owningTeam(),
                request.toolType());

        tools.put(id, tool);

        return tool;
    }

    public List<ToolDefinition> findAll() {
        return List.copyOf(tools.values());
    }

    public ToolDefinition findById(String id) {
        ToolDefinition tool = tools.get(id);

        if (tool == null) {
            throw new IllegalArgumentException(
                    "Tool not found: " + id);
        }

        return tool;
    }
}
