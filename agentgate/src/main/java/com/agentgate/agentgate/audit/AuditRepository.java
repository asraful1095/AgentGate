package com.agentgate.agentgate.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** JDBC access to the hash-chained audit table (FR7). */
@Repository
public class AuditRepository {

    static final String COLUMNS = """
            id, created_at, call_id, agent_id, end_user_id, tool_name, risk_level,
            decision, rule_id, policy_version, approval_id, approver, latency_ms,
            arguments_redacted, detail, trace_id, hash_version, previous_hash, entry_hash
            """;

    static final RowMapper<AuditRecord> MAPPER = (rs, row) -> new AuditRecord(
            rs.getLong("id"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getObject("call_id", UUID.class),
            rs.getString("agent_id"),
            rs.getString("end_user_id"),
            rs.getString("tool_name"),
            rs.getString("risk_level"),
            rs.getString("decision"),
            rs.getString("rule_id"),
            (Long) rs.getObject("policy_version", Long.class),
            rs.getObject("approval_id", UUID.class),
            rs.getString("approver"),
            (Long) rs.getObject("latency_ms", Long.class),
            rs.getString("arguments_redacted"),
            rs.getString("detail"),
            rs.getString("trace_id"),
            rs.getInt("hash_version"),
            rs.getString("previous_hash"),
            rs.getString("entry_hash"));

    private final JdbcTemplate jdbc;
    private final TransactionTemplate newTransaction;

    public AuditRepository(JdbcTemplate jdbc, PlatformTransactionManager transactions) {
        this.jdbc = jdbc;
        this.newTransaction = new TransactionTemplate(transactions);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Appends events in order, extending the chain atomically. */
    public void append(List<AuditEvent> events) {
        if (events.isEmpty()) {
            return;
        }
        newTransaction.executeWithoutResult(status -> {
            String previous = jdbc.queryForObject(
                    "SELECT last_hash FROM audit_chain_head WHERE id = 1 FOR UPDATE",
                    String.class);
            if (previous == null) {
                throw new IllegalStateException("Audit chain unavailable");
            }
            for (AuditEvent event : events) {
                AuditRecord record = new AuditRecord(
                        0, event.occurredAt(), event.callId(), event.agentId(),
                        event.endUserId(), event.toolName(), event.riskLevel(),
                        event.decision(), event.ruleId(), event.policyVersion(),
                        event.approvalId(), event.approver(), event.latencyMs(),
                        event.argumentsJson(), event.detail(), event.traceId(),
                        2, previous, null);
                String hash = AuditHasher.v2(previous, record);
                jdbc.update("""
                        INSERT INTO governance_audit
                          (created_at, call_id, agent_id, end_user_id, tool_name, risk_level,
                           decision, rule_id, policy_version, approval_id, approver, latency_ms,
                           arguments_redacted, detail, trace_id, hash_version,
                           previous_hash, entry_hash)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 2, ?, ?)
                        """,
                        OffsetDateTime.ofInstant(record.createdAt(), ZoneOffset.UTC),
                        record.callId(), record.agentId(), record.endUserId(),
                        record.toolName(), record.riskLevel(), record.decision(),
                        record.ruleId(), record.policyVersion(), record.approvalId(),
                        record.approver(), record.latencyMs(), record.argumentsRedacted(),
                        record.detail(), record.traceId(), previous, hash);
                previous = hash;
            }
            jdbc.update("UPDATE audit_chain_head SET last_hash = ? WHERE id = 1", previous);
        });
    }

    public List<AuditRecord> search(AuditQuery query, int page, int size) {
        List<Object> args = new ArrayList<>();
        String where = where(query, args);
        args.add(size);
        args.add((long) page * size);
        return jdbc.query("SELECT " + COLUMNS + " FROM governance_audit" + where
                + " ORDER BY id DESC LIMIT ? OFFSET ?", MAPPER, args.toArray());
    }

    public long count(AuditQuery query) {
        List<Object> args = new ArrayList<>();
        String where = where(query, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM governance_audit" + where,
                Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    public void stream(AuditQuery query, Consumer<AuditRecord> consumer) {
        List<Object> args = new ArrayList<>();
        String where = where(query, args);
        int[] row = {0};
        jdbc.query("SELECT " + COLUMNS + " FROM governance_audit" + where + " ORDER BY id ASC",
                (RowCallbackHandler) rs -> consumer.accept(MAPPER.mapRow(rs, row[0]++)),
                args.toArray());
    }

    public void streamAll(Consumer<AuditRecord> consumer) {
        stream(new AuditQuery(null, null, null, null, null, null, null, null, null), consumer);
    }

    public String head() {
        return jdbc.queryForObject("SELECT last_hash FROM audit_chain_head WHERE id = 1",
                String.class);
    }

    private static String where(AuditQuery q, List<Object> args) {
        StringBuilder sql = new StringBuilder(" WHERE 1=1");
        add(sql, args, "agent_id = ?", q.agentId());
        add(sql, args, "end_user_id = ?", q.endUserId());
        add(sql, args, "tool_name = ?", q.toolName());
        add(sql, args, "decision = ?", q.decision());
        add(sql, args, "rule_id = ?", q.ruleId());
        add(sql, args, "call_id = ?", q.callId());
        add(sql, args, "approval_id = ?", q.approvalId());
        if (q.from() != null) {
            sql.append(" AND created_at >= ?");
            args.add(OffsetDateTime.ofInstant(q.from(), ZoneOffset.UTC));
        }
        if (q.to() != null) {
            sql.append(" AND created_at < ?");
            args.add(OffsetDateTime.ofInstant(q.to(), ZoneOffset.UTC));
        }
        return sql.toString();
    }

    private static void add(StringBuilder sql, List<Object> args, String clause, Object value) {
        if (value != null && !(value instanceof String s && s.isBlank())) {
            sql.append(" AND ").append(clause);
            args.add(value);
        }
    }
}
