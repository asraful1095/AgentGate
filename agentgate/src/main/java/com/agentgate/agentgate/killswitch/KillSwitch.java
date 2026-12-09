package com.agentgate.agentgate.killswitch;

import java.time.Instant;

public record KillSwitch(
        long id,
        KillSwitchScope scope,
        String target,
        boolean active,
        String reason,
        String createdBy,
        Instant createdAt,
        String releasedBy,
        Instant releasedAt) {

    public boolean blocks(String agentId, String toolName, boolean writeOperation) {
        if (!active) {
            return false;
        }
        return switch (scope) {
            case GLOBAL -> true;
            case AGENT -> target.equals(agentId);
            case TOOL -> target.equals(toolName);
            case ALL_WRITES -> writeOperation;
        };
    }

    public String describe() {
        return target == null ? scope.name() : scope.name() + ":" + target;
    }
}
