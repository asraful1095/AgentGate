package com.agentgate.agentgate;

import com.agentgate.agentgate.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AgentgateApplicationTests extends IntegrationTestBase {

    @Test
    void contextLoadsAndReadinessIsUp() {
        assertEquals(200, send(HttpMethod.GET, "/actuator/health/readiness", null, null, null, null).status());
    }

    @Test
    void openApiDocumentationIsPublished() {
        Response docs = send(HttpMethod.GET, "/v3/api-docs", null, null, null, null);
        assertEquals(200, docs.status());
    }
}
