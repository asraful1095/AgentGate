
package com.agentgate.agentgate.registry.service;

import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.exception.DuplicateToolException;
import com.agentgate.agentgate.registry.exception.ToolNotFoundException;
import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ToolRegistryServiceTest {

    private ToolRegistryService service;

    @BeforeEach
    void setUp() {
        service = new ToolRegistryService();
    }

    private RegisterToolRequest validRequest() {
        return new RegisterToolRequest(
                "issue_refund",
                "Refund customer payments",
                "https://example.com/refund",
                "{\"type\":\"object\"}",
                RiskLevel.HIGH,
                "Finance",
                ToolType.REST
        );
    }

    @Test
    void shouldRegisterTool() {
        ToolDefinition tool = service.register(validRequest());

        assertNotNull(tool.id());
        assertEquals("issue_refund", tool.name());
        assertEquals(RiskLevel.HIGH, tool.riskLevel());
        assertEquals("Finance", tool.owningTeam());
        assertEquals("https://example.com/refund", tool.endpointUrl());
    }

    @Test
    void shouldRejectDuplicateToolName() {
        service.register(validRequest());

        DuplicateToolException exception = assertThrows(
                DuplicateToolException.class,
                () -> service.register(validRequest())
        );

        assertEquals(
                "Tool name already registered: issue_refund",
                exception.getMessage()
        );
    }

    @Test
    void shouldListRegisteredTools() {
        service.register(validRequest());

        var tools = service.findAll();

        assertEquals(1, tools.size());
        assertEquals("issue_refund", tools.get(0).name());
    }

    @Test
    void shouldFindToolById() {
        ToolDefinition registered =
                service.register(validRequest());

        ToolDefinition found =
                service.findById(registered.id());

        assertEquals(registered, found);
    }

    @Test
    void shouldRejectUnknownToolId() {
        assertThrows(
                ToolNotFoundException.class,
                () -> service.findById("unknown-tool")
        );
    }
}
