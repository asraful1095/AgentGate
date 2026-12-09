package com.agentgate.agentgate.audit;

import org.slf4j.MDC;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Application event describing one governed step of a tool call (FR7).
 * Published by the gateway, the approval service and the kill switch;
 * persisted by {@link AuditEventListener} through {@link AuditWriter}.
 * {@code argumentsJson} must already be redacted.
 */
public record AuditEvent(
        UUID callId,
        String agentId,
        String endUserId,
        String toolName,
        String riskLevel,
        String argumentsJson,
        String decision,
        String ruleId,
        Long policyVersion,
        UUID approvalId,
        String approver,
        Long latencyMs,
        String detail,
        String traceId,
        Instant occurredAt) {

    public AuditEvent {
        if (agentId == null || agentId.isBlank()) {
            agentId = "unknown";
        }
        if (toolName == null || toolName.isBlank()) {
            toolName = "unknown";
        }
        if (decision == null || decision.isBlank()) {
            throw new IllegalArgumentException("decision is required");
        }
        agentId = cut(agentId, 120);
        toolName = cut(toolName, 120);
        endUserId = cut(endUserId, 120);
        decision = cut(decision, 40);
        ruleId = cut(ruleId, 120);
        approver = cut(approver, 120);
        detail = cut(detail, 1000);
        traceId = cut(traceId, 64);
        occurredAt = (occurredAt == null ? Instant.now() : occurredAt)
                .truncatedTo(ChronoUnit.MICROS);
    }

    /** Captures the current trace ID from the logging context. */
    public static String currentTraceId() {
        return MDC.get("traceId");
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
