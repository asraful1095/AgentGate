package com.agentgate.agentgate.approval;

import java.util.Map;
import java.util.UUID;

/** What the gateway hands over when it holds a high-risk call. */
public record ApprovalDraft(
        UUID callId,
        String agentId,
        String endUserId,
        String toolName,
        String riskLevel,
        String ruleId,
        long policyVersion,
        Map<String, Object> arguments) {
}
