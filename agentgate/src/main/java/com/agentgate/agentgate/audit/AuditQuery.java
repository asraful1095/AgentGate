package com.agentgate.agentgate.audit;

import java.time.Instant;
import java.util.UUID;

/** Search filters; every field is optional. */
public record AuditQuery(
        String agentId,
        String endUserId,
        String toolName,
        String decision,
        String ruleId,
        UUID callId,
        UUID approvalId,
        Instant from,
        Instant to) {
}
