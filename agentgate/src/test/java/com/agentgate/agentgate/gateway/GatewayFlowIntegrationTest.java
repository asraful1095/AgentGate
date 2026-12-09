package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.approval.ApprovalService;
import com.agentgate.agentgate.support.IntegrationTestBase;
import com.agentgate.agentgate.support.MockToolServer;
import com.agentgate.agentgate.support.TestJwt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** End-to-end governance pipeline against a real database and a mock tool. */
@SuppressWarnings("unchecked")
class GatewayFlowIntegrationTest extends IntegrationTestBase {

    private static final String REFUND_SCHEMA = """
            {"type":"object","required":["customerId","amountBdt"],
             "properties":{"customerId":{"type":"string"},"amountBdt":{"type":"number","minimum":1}}}""";

    private final MockToolServer mock = MockToolServer.get();

    @Autowired
    private ApprovalService approvals;

    @BeforeEach
    void reset() {
        mock.failing.set(false);
        admin(HttpMethod.POST, "/api/limits/reset", null);
    }

    private String tool(String path, String method, String risk, boolean write, String schema) {
        String name = unique("t");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", "test tool " + path);
        body.put("endpointUrl", mock.url(path));
        body.put("inputSchema", schema);
        body.put("riskLevel", risk);
        body.put("owningTeam", "qa");
        body.put("toolType", "REST");
        body.put("httpMethod", method);
        body.put("writeOperation", write);
        assertEquals(201, admin(HttpMethod.POST, "/api/tools", body).status());
        return name;
    }

    private void publish(Map<String, Object>... rules) {
        Number version = (Number) admin(HttpMethod.GET, "/api/policies", null).body().get("version");
        Response published = admin(HttpMethod.POST, "/api/policies/publish",
                Map.of("expectedVersion", version.longValue(), "rules", List.of(rules)));
        assertEquals(200, published.status(), published.raw());
    }

    private static Map<String, Object> allow(String id, String agent, String tool) {
        return Map.of("id", id, "agentId", agent, "toolName", tool, "effect", "ALLOW");
    }

    private Response approver(String path, Object body) {
        return send(HttpMethod.POST, path, "alice", TestJwt.APPROVER_SCOPE, body, null);
    }

    @Test
    void executesWithOwnerPolicyRedactionAndAudit() {
        String agent = unique("bot");
        String getCustomer = tool("/customers/{customerId}", "GET", "LOW", false,
                "{\"type\":\"object\",\"required\":[\"customerId\"],\"properties\":{\"customerId\":{\"type\":\"string\"}}}");
        publish(Map.of("id", "own_profile", "agentId", agent, "toolName", getCustomer,
                "effect", "ALLOW", "ownerField", "customerId"));
        admin(HttpMethod.PUT, "/api/agents/" + agent, Map.of("clearance", "INTERNAL"));

        Response ok = agentCall(agent, getCustomer, Map.of("customerId", "c-1"), "c-1");
        assertEquals(200, ok.status(), ok.raw());
        assertEquals("EXECUTED", ok.body().get("outcome"));
        Map<String, Object> result = (Map<String, Object>) ok.body().get("result");
        assertEquals("rahim@example.com", result.get("email"));
        assertEquals("[REDACTED_NID]", result.get("nid"));

        Response other = agentCall(agent, getCustomer, Map.of("customerId", "c-2"), "c-1");
        assertEquals(403, other.status());
        assertEquals("DENIED_BY_POLICY", other.body().get("outcome"));

        String callId = (String) ok.body().get("callId");
        Response audit = admin(HttpMethod.GET, "/api/audit/calls/" + callId, null);
        assertEquals(200, audit.status());
        assertTrue(audit.raw().contains("\"endUserId\":\"c-1\""));
        assertTrue(audit.raw().contains("\"ruleId\":\"own_profile\""));
        assertTrue(audit.raw().contains("\"decision\":\"EXECUTED\""));
        assertEquals(true, admin(HttpMethod.GET, "/api/audit/verify", null).body().get("valid"));
    }

    @Test
    void highRiskCallIsHeldThenApprovedWithEditsOrRejected() {
        String agent = unique("bot");
        String refund = tool("/refunds", "POST", "HIGH", true, REFUND_SCHEMA);
        publish(Map.of("id", "refund_2000", "agentId", agent, "toolName", refund,
                "effect", "ALLOW", "maxAmountBdt", 2000));

        Response held = agentCall(agent, refund, Map.of("customerId", "c-1", "amountBdt", 1500), "c-1");
        assertEquals(202, held.status(), held.raw());
        String approvalId = (String) held.body().get("approvalId");
        Response pending = send(HttpMethod.GET, "/api/gateway/calls/" + approvalId, agent,
                TestJwt.AGENT_SCOPE, null, null);
        assertEquals("PENDING", pending.body().get("state"));

        Response approved = approver("/api/approvals/" + approvalId + "/approve",
                Map.of("editedArguments", Map.of("customerId", "c-1", "amountBdt", 1200), "note", "partial"));
        assertEquals(200, approved.status(), approved.raw());
        assertEquals("EXECUTED", approved.body().get("state"));
        assertTrue(approved.raw().contains("1200"));
        Response seen = send(HttpMethod.GET, "/api/gateway/calls/" + approvalId, agent,
                TestJwt.AGENT_SCOPE, null, null);
        assertEquals("EXECUTED", seen.body().get("state"));

        Response second = agentCall(agent, refund, Map.of("customerId", "c-1", "amountBdt", 100), "c-1");
        String secondId = (String) second.body().get("approvalId");
        assertEquals("REJECTED", approver("/api/approvals/" + secondId + "/reject",
                Map.of("note", "no")).body().get("state"));
        assertEquals(409, approver("/api/approvals/" + secondId + "/approve", Map.of()).status());

        Response third = agentCall(agent, refund, Map.of("customerId", "c-1", "amountBdt", 100), "c-1");
        Response overLimit = approver("/api/approvals/" + third.body().get("approvalId") + "/approve",
                Map.of("editedArguments", Map.of("customerId", "c-1", "amountBdt", 99999)));
        assertEquals("FAILED", overLimit.body().get("state"), "edited arguments are re-checked by policy");
    }

    @Test
    void unansweredApprovalsExpire() {
        String agent = unique("bot");
        String refund = tool("/refunds", "POST", "HIGH", true, REFUND_SCHEMA);
        publish(allow("refund_any", agent, refund));
        Response held = agentCall(agent, refund, Map.of("customerId", "c-1", "amountBdt", 10), null);
        String approvalId = (String) held.body().get("approvalId");
        jdbc.update("UPDATE approval_requests SET expires_at = now() - interval '1 minute' WHERE id = ?::uuid",
                approvalId);
        approvals.expireOverdue();
        Response seen = send(HttpMethod.GET, "/api/gateway/calls/" + approvalId, agent,
                TestJwt.AGENT_SCOPE, null, null);
        assertEquals("EXPIRED", seen.body().get("state"));
    }

    @Test
    void killSwitchBlocksAndCancelsPendingApprovals() {
        String agent = unique("bot");
        String refund = tool("/refunds", "POST", "HIGH", true, REFUND_SCHEMA);
        publish(allow("refund_any", agent, refund));
        Response held = agentCall(agent, refund, Map.of("customerId", "c-1", "amountBdt", 10), null);
        String approvalId = (String) held.body().get("approvalId");

        Response activation = admin(HttpMethod.POST, "/api/kill-switches",
                Map.of("scope", "AGENT", "target", agent, "reason", "test"));
        assertEquals(201, activation.status(), activation.raw());
        assertEquals(1, ((Number) activation.body().get("cancelledApprovals")).intValue());
        Response approval = send(HttpMethod.GET, "/api/approvals/" + approvalId, "alice",
                TestJwt.APPROVER_SCOPE, null, null);
        assertEquals("CANCELLED", approval.body().get("state"));

        Response blocked = agentCall(agent, refund, Map.of("customerId", "c-1", "amountBdt", 10), null);
        assertEquals(423, blocked.status());
        assertEquals("KILLED", blocked.body().get("outcome"));

        Number id = (Number) ((Map<String, Object>) activation.body().get("killSwitch")).get("id");
        assertEquals(200, admin(HttpMethod.DELETE, "/api/kill-switches/" + id, null).status());
        assertEquals(202, agentCall(agent, refund, Map.of("customerId", "c-1", "amountBdt", 10), null).status());
    }

    @Test
    void schemaGuardAndBlastRadiusCap() {
        String agent = unique("bot");
        String message = tool("/messages", "POST", "MEDIUM", true,
                "{\"type\":\"object\",\"required\":[\"text\"],\"properties\":{\"text\":{\"type\":\"string\",\"maxLength\":50}}}");
        publish(allow("messages", agent, message));

        assertEquals(400, agentCall(agent, message, Map.of("text", 5), null).status());
        Response smuggled = agentCall(agent, message, Map.of("text", "hi", "bcc", "everyone"), null);
        assertEquals("INVALID_ARGUMENTS", smuggled.body().get("outcome"));

        for (int i = 0; i < 20; i++) {
            assertEquals(200, agentCall(agent, message, Map.of("text", "m" + i), null).status());
        }
        Response capped = agentCall(agent, message, Map.of("text", "one too many"), null);
        assertEquals(429, capped.status());
        assertEquals("BLAST_RADIUS_EXCEEDED", capped.body().get("outcome"));
        assertTrue(admin(HttpMethod.GET, "/api/alerts", null).raw().contains(agent));
    }

    @Test
    void circuitBreakerHidesFailingToolUntilReset() {
        String agent = unique("bot");
        String flaky = tool("/fail", "GET", "LOW", false, "{\"type\":\"object\"}");
        publish(allow("flaky", agent, flaky));
        mock.failing.set(true);
        for (int i = 0; i < 5; i++) {
            assertEquals("TOOL_ERROR", agentCall(agent, flaky, Map.of(), null).body().get("outcome"));
        }
        assertEquals("TOOL_UNAVAILABLE", agentCall(agent, flaky, Map.of(), null).body().get("outcome"));
        Response tools = send(HttpMethod.GET, "/api/gateway/tools", agent, TestJwt.AGENT_SCOPE, null, null);
        assertFalse(tools.raw().contains(flaky));

        mock.failing.set(false);
        admin(HttpMethod.POST, "/api/health/tools/" + flaky + "/reset", null);
        assertEquals("EXECUTED", agentCall(agent, flaky, Map.of(), null).body().get("outcome"));
    }

    @Test
    void truncationDryRunAndTamperDetection() {
        String agent = unique("bot");
        String big = tool("/big", "GET", "LOW", false, "{\"type\":\"object\"}");
        publish(allow("big", agent, big),
                Map.of("id", "planned_block", "agentId", agent, "toolName", big,
                        "effect", "DENY", "mode", "DRY_RUN"));

        Response response = agentCall(agent, big, Map.of(), null);
        assertEquals(200, response.status());
        assertFalse(((List<?>) response.body().get("notices")).isEmpty());
        assertEquals(true, ((Map<String, Object>) response.body().get("result")).get("truncated"));
        assertEquals("planned_block", response.body().get("dryRunRuleId"));
        String callId = (String) response.body().get("callId");
        assertTrue(admin(HttpMethod.GET, "/api/audit/calls/" + callId, null).raw()
                .contains("DRY_RUN_WOULD_BLOCK"));

        Long rowId = jdbc.queryForObject("SELECT max(id) FROM governance_audit", Long.class);
        assertNotNull(rowId);
        String original = jdbc.queryForObject("SELECT decision FROM governance_audit WHERE id = ?",
                String.class, rowId);
        jdbc.update("UPDATE governance_audit SET decision = 'EDITED' WHERE id = ?", rowId);
        Response tampered = admin(HttpMethod.GET, "/api/audit/verify", null);
        assertEquals(409, tampered.status());
        assertEquals(rowId.intValue(), ((Number) tampered.body().get("firstInvalidRowId")).intValue());
        jdbc.update("UPDATE governance_audit SET decision = ? WHERE id = ?", original, rowId);
        assertEquals(200, admin(HttpMethod.GET, "/api/audit/verify", null).status());
    }

    @Test
    void unknownToolsAndOtherAgentsApprovalsAreNotFound() {
        assertEquals("UNKNOWN_TOOL", agentCall(unique("bot"), "no_such_tool", Map.of(), null)
                .body().get("outcome"));
        String agent = unique("bot");
        String refund = tool("/refunds", "POST", "HIGH", true, REFUND_SCHEMA);
        publish(allow("refund_any", agent, refund));
        String approvalId = (String) agentCall(agent, refund,
                Map.of("customerId", "c-1", "amountBdt", 10), null).body().get("approvalId");
        assertEquals(404, send(HttpMethod.GET, "/api/gateway/calls/" + approvalId, "someone-else",
                TestJwt.AGENT_SCOPE, null, null).status());
    }
}
