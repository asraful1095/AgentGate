package com.agentgate.agentgate.gateway;

import java.util.List;
import java.util.UUID;

/** The clear result the agent receives for every call (FR4). */
public record CallOutcome(
        UUID callId,
        Outcome outcome,
        String reason,
        String ruleId,
        Long policyVersion,
        UUID approvalId,
        Integer toolStatus,
        Object result,
        List<String> notices,
        String dryRunRuleId,
        long latencyMs) {

    public int httpStatus() {
        return outcome.httpStatus();
    }
}
