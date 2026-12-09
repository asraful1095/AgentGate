package com.agentgate.agentgate.security;

import com.agentgate.agentgate.support.IntegrationTestBase;
import com.agentgate.agentgate.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SecurityAccessTest extends IntegrationTestBase {

    @Test
    void healthIsPublic() {
        assertEquals(200, send(HttpMethod.GET, "/actuator/health", null, null, null, null).status());
    }

    @Test
    void everythingElseNeedsAToken() {
        assertEquals(401, send(HttpMethod.GET, "/api/tools", null, null, null, null).status());
        assertEquals(401, send(HttpMethod.POST, "/mcp", null, null, Map.of(), null).status());
        assertEquals(401, send(HttpMethod.POST, "/api/gateway/calls", null, null, Map.of(), null).status());
    }

    @Test
    void agentsCannotUseAdminOrApprovalApis() {
        assertEquals(403, send(HttpMethod.GET, "/api/tools", "bot", TestJwt.AGENT_SCOPE, null, null).status());
        assertEquals(403, send(HttpMethod.GET, "/api/approvals", "bot", TestJwt.AGENT_SCOPE, null, null).status());
        assertEquals(403, send(HttpMethod.GET, "/api/audit", "bot", TestJwt.AGENT_SCOPE, null, null).status());
    }

    @Test
    void approversSeeApprovalsButNotPolicies() {
        assertEquals(200, send(HttpMethod.GET, "/api/approvals", "alice", TestJwt.APPROVER_SCOPE, null, null).status());
        assertEquals(403, send(HttpMethod.GET, "/api/policies", "alice", TestJwt.APPROVER_SCOPE, null, null).status());
    }

    @Test
    void adminsCannotCallToolsAsAgents() {
        assertEquals(403, send(HttpMethod.POST, "/api/gateway/calls", "root", TestJwt.ADMIN_SCOPE,
                Map.of("toolName", "x", "arguments", Map.of()), null).status());
    }
}
