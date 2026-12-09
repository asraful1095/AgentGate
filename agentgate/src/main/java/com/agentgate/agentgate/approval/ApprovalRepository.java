package com.agentgate.agentgate.approval;

import com.agentgate.agentgate.common.ArgumentFingerprint;
import com.agentgate.agentgate.common.Json;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class ApprovalRepository {

    private static final String COLUMNS = """
            id, call_id, agent_id, end_user_id, tool_name, rule_id, policy_version, status,
            arguments_json, edited_arguments_json, created_at, expires_at, decided_at,
            decided_by, decision_note, result_json
            """;

    private static final RowMapper<ApprovalRequest> MAPPER = (rs, row) -> new ApprovalRequest(
            rs.getObject("id", UUID.class),
            rs.getObject("call_id", UUID.class),
            rs.getString("agent_id"),
            rs.getString("end_user_id"),
            rs.getString("tool_name"),
            rs.getString("rule_id"),
            rs.getLong("policy_version"),
            ApprovalState.valueOf(rs.getString("status")),
            Json.readMap(rs.getString("arguments_json")),
            rs.getString("edited_arguments_json") == null
                    ? null : Json.readMap(rs.getString("edited_arguments_json")),
            instant(rs.getObject("created_at", OffsetDateTime.class)),
            instant(rs.getObject("expires_at", OffsetDateTime.class)),
            instant(rs.getObject("decided_at", OffsetDateTime.class)),
            rs.getString("decided_by"),
            rs.getString("decision_note"),
            Json.read(rs.getString("result_json")));

    private final JdbcTemplate jdbc;

    public ApprovalRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(ApprovalRequest r) {
        jdbc.update("""
                INSERT INTO approval_requests
                  (id, call_id, agent_id, end_user_id, tool_name, rule_id, policy_version,
                   status, arguments_json, arguments_sha256, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                r.id(), r.callId(), r.agentId(), r.endUserId(), r.toolName(), r.ruleId(),
                r.policyVersion(), r.state().name(), Json.write(r.arguments()),
                ArgumentFingerprint.sha256(r.arguments()),
                utc(r.createdAt()), utc(r.expiresAt()));
    }

    public Optional<ApprovalRequest> find(UUID id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM approval_requests WHERE id = ?", MAPPER, id)
                .stream().findFirst();
    }

    /**
     * Compare-and-set transition: succeeds only if the row is still in
     * {@code from}, so two approvers cannot both decide one request.
     */
    public boolean transition(UUID id, ApprovalState from, ApprovalState to,
                              String decidedBy, String note,
                              Map<String, Object> editedArguments, Object result) {
        from.transitionTo(to);
        boolean decision = from == ApprovalState.PENDING;
        return jdbc.update("""
                UPDATE approval_requests
                SET status = ?,
                    decided_at = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE decided_at END,
                    decided_by = COALESCE(?, decided_by),
                    decision_note = COALESCE(?, decision_note),
                    edited_arguments_json = COALESCE(?, edited_arguments_json),
                    arguments_sha256 = COALESCE(?, arguments_sha256),
                    result_json = COALESCE(?, result_json)
                WHERE id = ? AND status = ?
                """,
                to.name(), decision, decidedBy, note,
                editedArguments == null ? null : Json.write(editedArguments),
                editedArguments == null ? null : ArgumentFingerprint.sha256(editedArguments),
                result == null ? null : Json.write(result),
                id, from.name()) == 1;
    }

    public List<ApprovalRequest> page(ApprovalState state, String agentId, String toolName,
                                      int page, int size) {
        List<Object> args = new ArrayList<>();
        String where = where(state, agentId, toolName, args);
        args.add(size);
        args.add((long) page * size);
        return jdbc.query("SELECT " + COLUMNS + " FROM approval_requests" + where
                + " ORDER BY created_at DESC LIMIT ? OFFSET ?", MAPPER, args.toArray());
    }

    public long count(ApprovalState state, String agentId, String toolName) {
        List<Object> args = new ArrayList<>();
        String where = where(state, agentId, toolName, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM approval_requests" + where,
                Long.class, args.toArray());
        return total == null ? 0 : total;
    }

    public List<UUID> overdue(Instant now) {
        return jdbc.queryForList("""
                SELECT id FROM approval_requests
                WHERE status = 'PENDING' AND expires_at <= ?
                ORDER BY expires_at LIMIT 500
                """, UUID.class, utc(now));
    }

    public List<ApprovalRequest> openForAgent(String agentId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM approval_requests"
                + " WHERE status IN ('PENDING','APPROVED') AND agent_id = ?", MAPPER, agentId);
    }

    public List<ApprovalRequest> openForTools(Collection<String> toolNames) {
        if (toolNames.isEmpty()) {
            return List.of();
        }
        String marks = String.join(",", java.util.Collections.nCopies(toolNames.size(), "?"));
        return jdbc.query("SELECT " + COLUMNS + " FROM approval_requests"
                        + " WHERE status IN ('PENDING','APPROVED') AND tool_name IN (" + marks + ")",
                MAPPER, toolNames.toArray());
    }

    public List<ApprovalRequest> openAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM approval_requests"
                + " WHERE status IN ('PENDING','APPROVED')", MAPPER);
    }

    private static String where(ApprovalState state, String agentId, String toolName, List<Object> args) {
        StringBuilder sql = new StringBuilder(" WHERE 1=1");
        if (state != null) {
            sql.append(" AND status = ?");
            args.add(state.name());
        }
        if (agentId != null && !agentId.isBlank()) {
            sql.append(" AND agent_id = ?");
            args.add(agentId);
        }
        if (toolName != null && !toolName.isBlank()) {
            sql.append(" AND tool_name = ?");
            args.add(toolName);
        }
        return sql.toString();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }
}
