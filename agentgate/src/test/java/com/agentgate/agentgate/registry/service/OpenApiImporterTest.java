package com.agentgate.agentgate.registry.service;

import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.registry.dto.OpenApiImportRequest;
import com.agentgate.agentgate.registry.dto.OpenApiImportResult;
import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpenApiImporterTest {

    private static final String SPEC = """
            openapi: 3.0.3
            info: {title: Shop API, version: "1"}
            servers: [{url: "https://shop.example.com/api/"}]
            paths:
              /orders/{orderId}:
                get:
                  operationId: getOrder
                  summary: Look up an order
                  parameters:
                    - {name: orderId, in: path, required: true, schema: {type: string}}
                    - {name: expand, in: query, schema: {type: boolean}}
              /refunds:
                post:
                  operationId: issueRefund
                  x-agentgate-risk: HIGH
                  x-agentgate-team: finance
                  requestBody:
                    content:
                      application/json:
                        schema: {$ref: "#/components/schemas/Refund"}
            components:
              schemas:
                Refund:
                  type: object
                  required: [orderId, amountBdt]
                  properties:
                    orderId: {type: string}
                    amountBdt: {type: number, maximum: 100000}
            """;

    @Test
    @SuppressWarnings("unchecked")
    void importsEachOperationAsATool() {
        ToolRegistryService registry = mock(ToolRegistryService.class);
        when(registry.register(any())).thenAnswer(call -> {
            RegisterToolRequest r = call.getArgument(0);
            return new ToolDefinition("id-" + r.name(), r.name(), r.description(), r.endpointUrl(),
                    r.inputSchema(), r.riskLevel(), r.owningTeam(), r.toolType());
        });
        OpenApiImportResult result = new OpenApiImporter(registry)
                .importSpec(new OpenApiImportRequest(SPEC, null, "support", null));

        assertEquals(2, result.imported().size());
        ArgumentCaptor<RegisterToolRequest> captor = ArgumentCaptor.forClass(RegisterToolRequest.class);
        verify(registry, times(2)).register(captor.capture());
        RegisterToolRequest getOrder = captor.getAllValues().get(0);
        assertEquals("get_order", getOrder.name());
        assertEquals("https://shop.example.com/api/orders/{orderId}", getOrder.endpointUrl());
        assertEquals("GET", getOrder.httpMethod());
        assertEquals(RiskLevel.LOW, getOrder.riskLevel());
        assertFalse(getOrder.writeOperation());
        assertEquals("support", getOrder.owningTeam());
        Map<String, Object> schema = Json.readMap(getOrder.inputSchema());
        assertEquals(List.of("orderId"), schema.get("required"));
        assertEquals(false, schema.get("additionalProperties"));

        RegisterToolRequest refund = captor.getAllValues().get(1);
        assertEquals("issue_refund", refund.name());
        assertEquals(RiskLevel.HIGH, refund.riskLevel());
        assertEquals("finance", refund.owningTeam());
        assertTrue(refund.writeOperation());
        Map<String, Object> refundSchema = Json.readMap(refund.inputSchema());
        assertTrue(((Map<String, Object>) refundSchema.get("properties")).containsKey("amountBdt"));
        assertEquals(List.of("orderId", "amountBdt"), refundSchema.get("required"));
    }

    @Test
    void rejectsSwaggerTwoAndRelativeServers() {
        OpenApiImporter importer = new OpenApiImporter(mock(ToolRegistryService.class));
        assertThrows(IllegalArgumentException.class, () -> importer.importSpec(
                new OpenApiImportRequest("{\"swagger\":\"2.0\"}", null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> importer.importSpec(
                new OpenApiImportRequest("{\"openapi\":\"3.0.0\",\"servers\":[{\"url\":\"/api\"}],\"paths\":{}}",
                        null, null, null)));
    }

    @Test
    void generatesSnakeCaseNames() {
        assertEquals("get_order_items", OpenApiImporter.toolName("", Map.of("operationId", "getOrderItems"), "get", "/x"));
        assertEquals("shop_post_refunds_id", OpenApiImporter.toolName("shop", Map.of(), "post", "/refunds/{id}"));
    }
}
