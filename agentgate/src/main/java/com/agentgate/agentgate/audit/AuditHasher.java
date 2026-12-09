package com.agentgate.agentgate.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Hash-chain payloads. Version 1 (rows written before V7) covers the
 * previous hash, agent, tool and decision. Version 2 covers every column
 * an auditor relies on, so editing any of them breaks the chain (QA3).
 * Each field is length-prefixed so values cannot be shifted between fields.
 */
public final class AuditHasher {

    public static final String GENESIS = "0".repeat(64);

    private AuditHasher() {
    }

    public static String v1(String previous, String agent, String tool, String decision) {
        return sha256(lengthPrefixed(previous) + lengthPrefixed(agent)
                + lengthPrefixed(tool) + lengthPrefixed(decision));
    }

    public static String v2(String previous, AuditRecord r) {
        StringBuilder payload = new StringBuilder("v2|");
        for (Object field : new Object[]{
                previous, r.createdAt(), r.callId(), r.agentId(), r.endUserId(),
                r.toolName(), r.riskLevel(), r.argumentsRedacted(), r.decision(),
                r.ruleId(), r.policyVersion(), r.approvalId(), r.approver(),
                r.latencyMs(), r.detail(), r.traceId()}) {
            payload.append(field == null ? "~" : lengthPrefixed(field.toString()));
        }
        return sha256(payload.toString());
    }

    private static String lengthPrefixed(String value) {
        return value.length() + ":" + value;
    }

    private static String sha256(String payload) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
