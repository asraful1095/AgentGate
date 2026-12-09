package com.agentgate.agentgate.audit;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Search, export and tamper verification of the audit trail (FR7, QA3). */
@Service
public class AuditService {

    public record Verification(
            boolean valid,
            long rowsChecked,
            Long firstInvalidRowId,
            String reason) {
    }

    private final AuditRepository repository;
    private final AuditWriter writer;

    public AuditService(AuditRepository repository, AuditWriter writer) {
        this.repository = repository;
        this.writer = writer;
    }

    public List<AuditRecord> search(AuditQuery query, int page, int size) {
        return repository.search(query, page, size);
    }

    public long count(AuditQuery query) {
        return repository.count(query);
    }

    public List<AuditRecord> forCall(UUID callId) {
        writer.flush(Duration.ofSeconds(2));
        List<AuditRecord> rows = repository.search(
                new AuditQuery(null, null, null, null, null, callId, null, null, null), 0, 200);
        return rows.reversed();
    }

    /** Recomputes every hash in order; any edited, inserted or deleted row fails. */
    public Verification verify() {
        writer.flush(Duration.ofSeconds(5));
        String[] expectedPrevious = {AuditHasher.GENESIS};
        long[] checked = {0};
        Long[] broken = {null};
        String[] reason = {null};
        repository.streamAll(row -> {
            if (broken[0] != null) {
                return;
            }
            checked[0]++;
            if (!expectedPrevious[0].equals(row.previousHash())) {
                broken[0] = row.id();
                reason[0] = "previous_hash does not match the preceding row";
                return;
            }
            String expected = row.hashVersion() == 1
                    ? AuditHasher.v1(expectedPrevious[0], row.agentId(), row.toolName(), row.decision())
                    : AuditHasher.v2(expectedPrevious[0], row);
            if (!expected.equals(row.entryHash())) {
                broken[0] = row.id();
                reason[0] = "row content does not match its entry_hash";
                return;
            }
            expectedPrevious[0] = expected;
        });
        if (broken[0] != null) {
            return new Verification(false, checked[0], broken[0], reason[0]);
        }
        if (!expectedPrevious[0].equals(repository.head())) {
            return new Verification(false, checked[0], null,
                    "chain head does not match the last row (rows deleted or appended out of band)");
        }
        return new Verification(true, checked[0], null, null);
    }

    public void export(AuditQuery query, String format, Writer out) {
        writer.flush(Duration.ofSeconds(2));
        try {
            if ("csv".equals(format)) {
                out.write("id,created_at,call_id,agent_id,end_user_id,tool_name,risk_level,"
                        + "decision,rule_id,policy_version,approval_id,approver,latency_ms,"
                        + "arguments_redacted,detail,trace_id,entry_hash\n");
            }
            repository.stream(query, row -> {
                try {
                    out.write("csv".equals(format) ? csv(row) : json(row));
                    out.write('\n');
                } catch (IOException exception) {
                    throw new UncheckedIOException(exception);
                }
            });
            out.flush();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String csv(AuditRecord r) {
        Object[] fields = {r.id(), r.createdAt(), r.callId(), r.agentId(), r.endUserId(),
                r.toolName(), r.riskLevel(), r.decision(), r.ruleId(), r.policyVersion(),
                r.approvalId(), r.approver(), r.latencyMs(), r.argumentsRedacted(), r.detail(),
                r.traceId(), r.entryHash()};
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                line.append(',');
            }
            if (fields[i] != null) {
                String value = fields[i].toString();
                if (value.startsWith("=") || value.startsWith("+")
                        || value.startsWith("-") || value.startsWith("@")) {
                    value = "'" + value;
                }
                line.append('"').append(value.replace("\"", "\"\"")).append('"');
            }
        }
        return line.toString();
    }

    private static String json(AuditRecord r) {
        StringBuilder out = new StringBuilder("{");
        Object[][] fields = {
                {"id", r.id()}, {"createdAt", r.createdAt()}, {"callId", r.callId()},
                {"agentId", r.agentId()}, {"endUserId", r.endUserId()}, {"toolName", r.toolName()},
                {"riskLevel", r.riskLevel()}, {"decision", r.decision()}, {"ruleId", r.ruleId()},
                {"policyVersion", r.policyVersion()}, {"approvalId", r.approvalId()},
                {"approver", r.approver()}, {"latencyMs", r.latencyMs()},
                {"argumentsRedacted", r.argumentsRedacted()}, {"detail", r.detail()},
                {"traceId", r.traceId()}, {"entryHash", r.entryHash()}};
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append('"').append(fields[i][0]).append("\":");
            Object value = fields[i][1];
            if (value == null) {
                out.append("null");
            } else if (value instanceof Number) {
                out.append(value);
            } else {
                out.append('"').append(escape(value.toString())).append('"');
            }
        }
        return out.append('}').toString();
    }

    private static String escape(String value) {
        StringBuilder out = new StringBuilder();
        for (char ch : value.toCharArray()) {
            switch (ch) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
                }
            }
        }
        return out.toString();
    }
}
