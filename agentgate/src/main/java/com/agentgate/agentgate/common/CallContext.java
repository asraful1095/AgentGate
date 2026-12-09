package com.agentgate.agentgate.common;

import java.util.Objects;

/**
 * Who is calling (FR2): the authenticated agent, the optional end user the
 * agent acts for, and the agent's clearance.
 */
public record CallContext(
        String agentId,
        String endUserId,
        Clearance clearance) {

    public CallContext {
        Objects.requireNonNull(agentId, "agentId");
        if (agentId.isBlank() || agentId.length() > 120) {
            throw new IllegalArgumentException("Invalid agent identity");
        }
        if (endUserId != null) {
            endUserId = endUserId.strip();
            if (endUserId.isEmpty()) {
                endUserId = null;
            } else if (endUserId.length() > 120
                    || !endUserId.matches("^[A-Za-z0-9._@:-]+$")) {
                throw new IllegalArgumentException("Invalid end-user identity");
            }
        }
        clearance = clearance == null ? Clearance.PUBLIC : clearance;
    }
}
