
package com.agentgate.agentgate.registry.controller;

import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
@AutoConfigureTestRestTemplate
class ToolRegistryControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private RegisterToolRequest request(String name) {
        return new RegisterToolRequest(
                name,
                "Refund customer payments",
                "http://localhost:8081/refund",
                "{\"type\":\"object\"}",
                RiskLevel.HIGH,
                "Finance",
                ToolType.REST);
    }

    private String uniqueName() {
        return "tool_" + UUID.randomUUID()
                .toString()
                .replace("-", "");
    }

    @Test
    void shouldRegisterTool() {
        String name = uniqueName();

        ResponseEntity<ToolDefinition> response = restTemplate.postForEntity(
                "/api/tools",
                request(name),
                ToolDefinition.class);

        assertEquals(
                HttpStatus.CREATED,
                response.getStatusCode());

        assertNotNull(response.getBody());
        assertNotNull(response.getBody().id());
        assertEquals(name, response.getBody().name());
    }

    @Test
    void shouldListTools() {
        ResponseEntity<ToolDefinition[]> response = restTemplate.getForEntity(
                "/api/tools",
                ToolDefinition[].class);

        assertEquals(
                HttpStatus.OK,
                response.getStatusCode());

        assertNotNull(response.getBody());
    }

    @Test
    void shouldFindToolById() {
        ResponseEntity<ToolDefinition> created = restTemplate.postForEntity(
                "/api/tools",
                request(uniqueName()),
                ToolDefinition.class);

        assertEquals(
                HttpStatus.CREATED,
                created.getStatusCode());
        assertNotNull(created.getBody());

        String id = created.getBody().id();

        ResponseEntity<ToolDefinition> found = restTemplate.getForEntity(
                "/api/tools/" + id,
                ToolDefinition.class);

        assertEquals(
                HttpStatus.OK,
                found.getStatusCode());

        assertNotNull(found.getBody());
        assertEquals(id, found.getBody().id());
    }

    @Test
    void shouldRejectDuplicateToolName() {
        RegisterToolRequest request = request(uniqueName());

        ResponseEntity<String> first = restTemplate.postForEntity(
                "/api/tools",
                request,
                String.class);

        assertEquals(
                HttpStatus.CREATED,
                first.getStatusCode());

        ResponseEntity<String> second = restTemplate.postForEntity(
                "/api/tools",
                request,
                String.class);

        assertEquals(
                HttpStatus.CONFLICT,
                second.getStatusCode());
    }

    @Test
    void shouldRejectInvalidToolName() {
        ResponseEntity<String> response = restTemplate.postForEntity(
                "/api/tools",
                request("Invalid Tool!"),
                String.class);

        assertEquals(
                HttpStatus.BAD_REQUEST,
                response.getStatusCode());
    }
}
