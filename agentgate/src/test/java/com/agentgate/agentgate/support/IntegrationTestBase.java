package com.agentgate.agentgate.support;

import com.agentgate.agentgate.common.Json;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.UUID;

/** Full application on a random port, real PostgreSQL, real JWT validation. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTestBase {

    public record Response(int status, Map<String, Object> body, String raw) {
    }

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected JdbcTemplate jdbc;

    protected static String unique(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    protected Response send(HttpMethod method, String path, String subject, String scope,
                            Object body, Map<String, String> extraHeaders) {
        HttpHeaders headers = new HttpHeaders();
        if (subject != null) {
            headers.setBearerAuth(TestJwt.token(subject, scope));
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (extraHeaders != null) {
            extraHeaders.forEach(headers::set);
        }
        HttpEntity<String> entity = new HttpEntity<>(body == null ? null : Json.write(body), headers);
        ResponseEntity<String> response = rest.exchange(path, method, entity, String.class);
        String raw = response.getBody();
        Map<String, Object> parsed = null;
        if (raw != null && raw.strip().startsWith("{")) {
            parsed = Json.readMap(raw);
        }
        return new Response(response.getStatusCode().value(), parsed, raw);
    }

    protected Response admin(HttpMethod method, String path, Object body) {
        return send(method, path, "test-admin", TestJwt.ADMIN_SCOPE, body, null);
    }

    protected Response agentCall(String agent, String tool, Map<String, Object> args, String onBehalfOf) {
        return send(HttpMethod.POST, "/api/gateway/calls", agent, TestJwt.AGENT_SCOPE,
                Map.of("toolName", tool, "arguments", args),
                onBehalfOf == null ? null : Map.of("X-On-Behalf-Of", onBehalfOf));
    }
}
