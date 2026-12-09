package com.agentgate.agentgate.mcp;

import com.agentgate.agentgate.support.IntegrationTestBase;
import com.agentgate.agentgate.support.MockToolServer;
import com.agentgate.agentgate.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings("unchecked")
class McpEndpointIntegrationTest extends IntegrationTestBase {

    private Response rpc(String agent, String method, Map<String, Object> params) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jsonrpc", "2.0");
        body.put("id", 1);
        body.put("method", method);
        body.put("params", params);
        return send(HttpMethod.POST, "/mcp", agent, TestJwt.AGENT_SCOPE, body, null);
    }

    @Test
    void listsOnlyPermittedToolsAndCallsDownstreamMcpServer() {
        String agent = unique("bot");
        String allowed = unique("kb");
        String hidden = unique("hidden");
        for (String name : List.of(allowed, hidden)) {
            assertEquals(201, admin(HttpMethod.POST, "/api/tools", Map.of(
                    "name", name, "description", "kb", "endpointUrl", MockToolServer.get().url("/mcp"),
                    "inputSchema", "{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\"}}}",
                    "riskLevel", "LOW", "owningTeam", "qa", "toolType", "MCP",
                    "writeOperation", false)).status());
        }
        Number version = (Number) admin(HttpMethod.GET, "/api/policies", null).body().get("version");
        admin(HttpMethod.POST, "/api/policies/publish", Map.of("expectedVersion", version.longValue(),
                "rules", List.of(Map.of("id", "kb", "agentId", agent, "toolName", allowed, "effect", "ALLOW"))));

        Response init = rpc(agent, "initialize", Map.of("protocolVersion", "2025-06-18"));
        assertEquals("2025-06-18", ((Map<String, Object>) init.body().get("result")).get("protocolVersion"));

        String list = rpc(agent, "tools/list", Map.of()).raw();
        assertTrue(list.contains(allowed));
        assertFalse(list.contains(hidden));
        assertTrue(list.contains("agentgate_call_status"));

        Map<String, Object> called = (Map<String, Object>) rpc(agent, "tools/call",
                Map.of("name", allowed, "arguments", Map.of("query", "refunds"))).body().get("result");
        assertEquals(false, called.get("isError"));
        assertTrue(called.toString().contains("answer for"));

        Map<String, Object> denied = (Map<String, Object>) rpc(agent, "tools/call",
                Map.of("name", hidden, "arguments", Map.of())).body().get("result");
        assertEquals(true, denied.get("isError"));

        Map<String, Object> unknown = rpc(agent, "no/such", Map.of()).body();
        assertEquals(-32601, ((Number) ((Map<String, Object>) unknown.get("error")).get("code")).intValue());
    }
}
