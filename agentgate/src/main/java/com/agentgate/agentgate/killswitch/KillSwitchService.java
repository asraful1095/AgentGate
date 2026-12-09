package com.agentgate.agentgate.killswitch;

import com.agentgate.agentgate.approval.ApprovalService;
import com.agentgate.agentgate.audit.AuditEvent;
import com.agentgate.agentgate.common.ConflictException;
import com.agentgate.agentgate.common.NotFoundException;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.service.ToolCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * FR8 kill switch. Active switches are held in memory so the check costs
 * nothing on the hot path and keeps working if the database is down; the
 * cache is updated synchronously on every change ("instantly") and
 * re-read every 2 s for other instances. Activating a switch cancels the
 * pending approvals it covers.
 */
@Service
public class KillSwitchService {

    private static final Logger log = LoggerFactory.getLogger(KillSwitchService.class);

    private static final RowMapper<KillSwitch> MAPPER = (rs, row) -> new KillSwitch(
            rs.getLong("id"),
            KillSwitchScope.valueOf(rs.getString("scope")),
            rs.getString("target"),
            rs.getBoolean("active"),
            rs.getString("reason"),
            rs.getString("created_by"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getString("released_by"),
            rs.getObject("released_at", OffsetDateTime.class) == null ? null
                    : rs.getObject("released_at", OffsetDateTime.class).toInstant());

    private final JdbcTemplate jdbc;
    private final ApprovalService approvals;
    private final ToolCatalog catalog;
    private final ApplicationEventPublisher events;
    private final TaskScheduler scheduler;
    private final AtomicReference<List<KillSwitch>> active = new AtomicReference<>(List.of());

    public KillSwitchService(JdbcTemplate jdbc, ApprovalService approvals, ToolCatalog catalog,
                             ApplicationEventPublisher events, TaskScheduler scheduler) {
        this.jdbc = jdbc;
        this.approvals = approvals;
        this.catalog = catalog;
        this.events = events;
        this.scheduler = scheduler;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        refresh();
        scheduler.scheduleWithFixedDelay(this::refresh, Duration.ofSeconds(2));
    }

    public void refresh() {
        try {
            active.set(List.copyOf(jdbc.query(
                    "SELECT * FROM kill_switches WHERE active ORDER BY id", MAPPER)));
        } catch (RuntimeException exception) {
            log.warn("Kill switch refresh failed; keeping last known switches: {}",
                    exception.getMessage());
        }
    }

    public Optional<KillSwitch> blocking(String agentId, String toolName, boolean writeOperation) {
        return active.get().stream()
                .filter(sw -> sw.blocks(agentId, toolName, writeOperation))
                .findFirst();
    }

    public List<KillSwitch> activeSwitches() {
        return active.get();
    }

    public record Activation(KillSwitch killSwitch, int cancelledApprovals) {
    }

    public Activation activate(KillSwitchScope scope, String target, String reason, String by) {
        String normalized = (scope == KillSwitchScope.GLOBAL || scope == KillSwitchScope.ALL_WRITES)
                ? null : target;
        if (normalized == null && (scope == KillSwitchScope.AGENT || scope == KillSwitchScope.TOOL)) {
            throw new IllegalArgumentException("target is required for scope " + scope);
        }
        KillSwitch created;
        try {
            Long id = jdbc.queryForObject("""
                    INSERT INTO kill_switches(scope, target, reason, created_by)
                    VALUES (?, ?, ?, ?) RETURNING id
                    """, Long.class, scope.name(), normalized, reason, by);
            created = get(id);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("An active kill switch already exists for "
                    + scope + (normalized == null ? "" : ":" + normalized));
        }
        // Update the in-memory view first so new calls are blocked at once.
        List<KillSwitch> next = new java.util.ArrayList<>(active.get());
        next.add(created);
        active.set(List.copyOf(next));

        String why = "Kill switch " + created.describe() + (reason == null ? "" : ": " + reason);
        int cancelled = switch (scope) {
            case GLOBAL -> approvals.cancelAll(why, by);
            case AGENT -> approvals.cancelForAgent(normalized, why, by);
            case TOOL -> approvals.cancelForTools(List.of(normalized), why, by);
            case ALL_WRITES -> approvals.cancelForTools(
                    catalog.all().stream().filter(ToolDefinition::writeOperation)
                            .map(ToolDefinition::name).toList(), why, by);
        };
        audit(created, "KILL_SWITCH_ON", by, why + "; cancelled " + cancelled + " approvals");
        log.warn("{} activated by {} ({} approvals cancelled)", created.describe(), by, cancelled);
        return new Activation(created, cancelled);
    }

    public KillSwitch release(long id, String by) {
        int updated = jdbc.update("""
                UPDATE kill_switches SET active = FALSE, released_by = ?, released_at = CURRENT_TIMESTAMP
                WHERE id = ? AND active
                """, by, id);
        if (updated == 0) {
            throw new NotFoundException("Active kill switch not found: " + id);
        }
        refresh();
        KillSwitch released = get(id);
        audit(released, "KILL_SWITCH_OFF", by, "Released " + released.describe());
        return released;
    }

    public KillSwitch get(long id) {
        return jdbc.query("SELECT * FROM kill_switches WHERE id = ?", MAPPER, id)
                .stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Kill switch not found: " + id));
    }

    public List<KillSwitch> page(boolean onlyActive, int page, int size) {
        return jdbc.query("SELECT * FROM kill_switches" + (onlyActive ? " WHERE active" : "")
                + " ORDER BY id DESC LIMIT ? OFFSET ?", MAPPER, size, (long) page * size);
    }

    public long count(boolean onlyActive) {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM kill_switches"
                + (onlyActive ? " WHERE active" : ""), Long.class);
        return total == null ? 0 : total;
    }

    private void audit(KillSwitch sw, String decision, String by, String detail) {
        events.publishEvent(new AuditEvent(
                UUID.randomUUID(), by, null,
                sw.scope() == KillSwitchScope.TOOL ? sw.target() : "*",
                null, null, decision, "KILL_SWITCH:" + sw.id(), null, null, by, null, detail,
                AuditEvent.currentTraceId(), null));
    }
}
