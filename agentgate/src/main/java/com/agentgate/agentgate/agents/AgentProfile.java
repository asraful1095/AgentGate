package com.agentgate.agentgate.agents;

import com.agentgate.agentgate.common.Clearance;

import java.time.Instant;

public record AgentProfile(
        String agentId,
        String displayName,
        Clearance clearance,
        String updatedBy,
        Instant updatedAt) {
}
