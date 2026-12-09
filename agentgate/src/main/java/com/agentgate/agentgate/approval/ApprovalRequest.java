package com.agentgate.agentgate.approval;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** A held tool call waiting for, or decided by, a human approver. */
public record ApprovalRequest(
        UUID id,
        UUID callId,
        String agentId,
        String endUserId,
        String toolName,
        String ruleId,
        long policyVersion,
        ApprovalState state,
        Map<String, Object> arguments,
        Map<String, Object> editedArguments,
        Instant createdAt,
        Instant expiresAt,
        Instant decidedAt,
        String decidedBy,
        String note,
        Object result) {

    /** The arguments that were (or will be) executed. */
    public Map<String, Object> finalArguments() {
        return editedArguments != null ? editedArguments : arguments;
    }
}
