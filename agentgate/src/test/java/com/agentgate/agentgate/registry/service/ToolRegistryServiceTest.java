
package com.agentgate.agentgate.registry.service;

import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.entity.ToolEntity;
import com.agentgate.agentgate.registry.exception.DuplicateToolException;
import com.agentgate.agentgate.registry.exception.ToolNotFoundException;
import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;
import com.agentgate.agentgate.registry.repository.ToolRepository;
import com.agentgate.agentgate.support.TestProperties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ToolRegistryServiceTest {

    @Mock
    private ToolRepository repository;

    private ToolRegistryService service;

    @BeforeEach
    void setUp() {
        service = new ToolRegistryService(repository, event -> { }, TestProperties.defaults());
    }

    private RegisterToolRequest validRequest() {
        return new RegisterToolRequest(
                "issue_refund",
                "Refund customer payments",
                "https://example.com/refund",
                "{\"type\":\"object\"}",
                RiskLevel.HIGH,
                "Finance",
                ToolType.REST);
    }

    private ToolEntity sampleEntity() {
        ToolDefinition definition = new ToolDefinition(
                "test-id",
                "issue_refund",
                "Refund customer payments",
                "https://example.com/refund",
                "{\"type\":\"object\"}",
                RiskLevel.HIGH,
                "Finance",
                ToolType.REST);

        return new ToolEntity(definition);
    }

    @Test
    void shouldRegisterTool() {

        when(repository.saveAndFlush(any(ToolEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ToolDefinition tool = service.register(validRequest());

        assertNotNull(tool.id());
        assertEquals("issue_refund", tool.name());
        assertEquals(RiskLevel.HIGH, tool.riskLevel());

        verify(repository).saveAndFlush(any(ToolEntity.class));
    }

    @Test
    void shouldRejectDuplicateToolName() {

        when(repository.existsByName("issue_refund"))
                .thenReturn(true);

        assertThrows(
                DuplicateToolException.class,
                () -> service.register(validRequest()));

        verify(repository, never())
                .saveAndFlush(any(ToolEntity.class));
    }

    @Test
    void shouldListRegisteredTools() {

        when(repository.findAll(any(Sort.class)))
                .thenReturn(List.of(sampleEntity()));

        var tools = service.findAll();

        assertEquals(1, tools.size());
        assertEquals("issue_refund", tools.get(0).name());
    }

    @Test
    void shouldFindToolById() {

        when(repository.findById("test-id"))
                .thenReturn(Optional.of(sampleEntity()));

        ToolDefinition tool = service.findById("test-id");

        assertEquals("test-id", tool.id());
        assertEquals("issue_refund", tool.name());
    }

    @Test
    void shouldRejectUnknownToolId() {

        when(repository.findById("unknown-tool"))
                .thenReturn(Optional.empty());

        assertThrows(
                ToolNotFoundException.class,
                () -> service.findById("unknown-tool"));
    }
}
