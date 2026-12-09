package com.agentgate.agentgate.registry.controller;

import com.agentgate.agentgate.support.IntegrationTestBase;
import com.agentgate.agentgate.support.MockToolServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolRegistryControllerTest extends IntegrationTestBase {

    private Map<String, Object> tool(String name, String url) {
        return Map.of("name", name, "description", "Refund customer payments",
                "endpointUrl", url, "inputSchema", "{\"type\":\"object\"}",
                "riskLevel", "HIGH", "owningTeam", "Finance", "toolType", "REST");
    }

    @Test
    void registersListsUpdatesAndRejectsDuplicates() {
        String name = unique("tool");
        Response created = admin(HttpMethod.POST, "/api/tools", tool(name, "https://example.com/refund"));
        assertEquals(201, created.status());
        String id = (String) created.body().get("id");

        assertEquals(409, admin(HttpMethod.POST, "/api/tools", tool(name, "https://example.com/refund")).status());

        Response page = admin(HttpMethod.GET, "/api/tools?page=0&size=200", null);
        assertEquals(200, page.status());
        assertTrue(((List<?>) page.body().get("content")).size() >= 1);

        Response patched = admin(HttpMethod.PATCH, "/api/tools/" + id, Map.of("riskLevel", "MEDIUM"));
        assertEquals("MEDIUM", patched.body().get("riskLevel"));
    }

    @Test
    void rejectsInternalOrPlainHttpEndpointsAsProblemDetails() {
        Response response = admin(HttpMethod.POST, "/api/tools", tool(unique("bad"), "http://10.0.0.5/x"));
        assertEquals(400, response.status());
        assertTrue(response.raw().contains("\"title\""));
    }

    @Test
    void importsOpenApiDocument() {
        String spec = """
                {"openapi":"3.0.3","info":{"title":"T","version":"1"},
                 "paths":{"/customers/{customerId}":{"get":{"operationId":"%s",
                   "parameters":[{"name":"customerId","in":"path","required":true,"schema":{"type":"string"}}]}}}}
                """.formatted(unique("getCustomer"));
        Response result = admin(HttpMethod.POST, "/api/tools/import/openapi",
                Map.of("spec", spec, "baseUrl", MockToolServer.get().url("")));
        assertEquals(201, result.status());
        assertEquals(1, ((List<?>) result.body().get("imported")).size());
    }

    @Test
    void paginationIsBounded() {
        assertEquals(400, admin(HttpMethod.GET, "/api/tools?size=5000", null).status());
    }
}
