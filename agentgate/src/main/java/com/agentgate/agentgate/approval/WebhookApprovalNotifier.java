package com.agentgate.agentgate.approval;

import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.common.Redactor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Posts new approval requests to {@code agentgate.approval.webhook-url}
 * (Slack-compatible "text" field included). Runs on a virtual thread so a
 * slow webhook never delays the agent's response. Arguments are redacted.
 */
@Component
public class WebhookApprovalNotifier implements ApprovalNotifier {

    private static final Logger log = LoggerFactory.getLogger(WebhookApprovalNotifier.class);

    private final String url;
    private final String consoleUrl;
    private final RestClient client;

    public WebhookApprovalNotifier(AgentGateProperties properties, RestClient.Builder builder) {
        this.url = properties.approval().webhookUrl();
        this.consoleUrl = properties.approval().consoleUrl();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.clone().requestFactory(factory).build();
    }

    @Override
    public void notify(ApprovalRequestedEvent event) {
        if (url == null || url.isBlank()) {
            return;
        }
        ApprovalRequest a = event.approval();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "agentgate.approval.requested");
        body.put("text", "AgentGate approval needed: " + a.agentId() + " wants to call "
                + a.toolName() + " (" + event.riskLevel() + ") - " + consoleUrl + "?id=" + a.id());
        body.put("approvalId", a.id().toString());
        body.put("agentId", a.agentId());
        body.put("endUserId", a.endUserId());
        body.put("toolName", a.toolName());
        body.put("riskLevel", event.riskLevel());
        body.put("arguments", Redactor.redactAll(a.arguments()));
        body.put("expiresAt", a.expiresAt().toString());
        body.put("consoleUrl", consoleUrl + "?id=" + a.id());
        Thread.ofVirtual().name("approval-webhook").start(() -> {
            try {
                client.post().uri(url).contentType(MediaType.APPLICATION_JSON)
                        .body(body).retrieve().toBodilessEntity();
            } catch (RuntimeException exception) {
                log.warn("Approval webhook to {} failed: {}", url, exception.getMessage());
            }
        });
    }
}
