package com.agentgate.agentgate.audit;

import java.time.Instant;
import java.util.UUID;

/** One stored, hash-chained audit row as returned by search and export. */
public record AuditRecord(
        long id,
        Instant createdAt,
        UUID callId,
        String agentId,
        String endUserId,
        String toolName,
        String riskLevel,
        String decision,
        String ruleId,
        Long policyVersion,
        UUID approvalId,
        String approver,
        Long latencyMs,
        String argumentsRedacted,
        String detail,
        String traceId,
        int hashVersion,
        String previousHash,
        String entryHash) {
}
