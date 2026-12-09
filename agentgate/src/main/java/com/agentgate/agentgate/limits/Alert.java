package com.agentgate.agentgate.limits;

import java.time.Instant;

public record Alert(
        long id,
        String kind,
        String agentId,
        String toolName,
        String message,
        Instant createdAt,
        String acknowledgedBy,
        Instant acknowledgedAt) {
}
