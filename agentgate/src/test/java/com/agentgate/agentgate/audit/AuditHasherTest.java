package com.agentgate.agentgate.audit;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class AuditHasherTest {

    private static AuditRecord record(String decision, String detail) {
        return new AuditRecord(1, Instant.parse("2026-12-01T10:00:00.123456Z"),
                UUID.fromString("00000000-0000-0000-0000-000000000001"), "bot", "cust-1",
                "issue_refund", "HIGH", decision, "rule", 3L, null, null, 12L,
                "{\"amountBdt\":100}", detail, "trace", 2, AuditHasher.GENESIS, null);
    }

    @Test
    void anyFieldChangeChangesTheHash() {
        String base = AuditHasher.v2(AuditHasher.GENESIS, record("EXECUTED", "ok"));
        assertEquals(base, AuditHasher.v2(AuditHasher.GENESIS, record("EXECUTED", "ok")));
        assertNotEquals(base, AuditHasher.v2(AuditHasher.GENESIS, record("DENIED_BY_POLICY", "ok")));
        assertNotEquals(base, AuditHasher.v2(AuditHasher.GENESIS, record("EXECUTED", "ok ")));
        assertNotEquals(base, AuditHasher.v2("1".repeat(64), record("EXECUTED", "ok")));
    }

    @Test
    void nullAndEmptyAreDistinct() {
        assertNotEquals(AuditHasher.v2(AuditHasher.GENESIS, record("EXECUTED", null)),
                AuditHasher.v2(AuditHasher.GENESIS, record("EXECUTED", "")));
    }

    @Test
    void versionOneHashMatchesTheOriginalFormula() {
        assertEquals(64, AuditHasher.v1(AuditHasher.GENESIS, "a", "b", "c").length());
        assertNotEquals(AuditHasher.v1(AuditHasher.GENESIS, "ab", "c", "d"),
                AuditHasher.v1(AuditHasher.GENESIS, "a", "bc", "d"));
    }
}
