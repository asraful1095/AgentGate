package com.agentgate.agentgate.agents;

import com.agentgate.agentgate.common.Clearance;
import com.agentgate.agentgate.common.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Agent profiles (FR2/FR5). Identity comes from OAuth2 client credentials;
 * this directory only adds the clearance that decides result redaction.
 * Agents without a profile get PUBLIC clearance (most redaction).
 */
@Service
public class AgentDirectory {

    private static final Logger log = LoggerFactory.getLogger(AgentDirectory.class);

    private static final RowMapper<AgentProfile> MAPPER = (rs, row) -> new AgentProfile(
            rs.getString("agent_id"),
            rs.getString("display_name"),
            Clearance.valueOf(rs.getString("clearance")),
            rs.getString("updated_by"),
            rs.getTimestamp("updated_at").toInstant());

    private final JdbcTemplate jdbc;
    private final TaskScheduler scheduler;
    private final AtomicReference<Map<String, Clearance>> cache = new AtomicReference<>(Map.of());

    public AgentDirectory(JdbcTemplate jdbc, TaskScheduler scheduler) {
        this.jdbc = jdbc;
        this.scheduler = scheduler;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        refresh();
        scheduler.scheduleWithFixedDelay(this::refresh, Duration.ofSeconds(10));
    }

    public void refresh() {
        try {
            Map<String, Clearance> next = new HashMap<>();
            jdbc.query("SELECT agent_id, clearance FROM agent_profiles",
                    rs -> {
                        next.put(rs.getString(1), Clearance.valueOf(rs.getString(2)));
                    });
            cache.set(Map.copyOf(next));
        } catch (RuntimeException exception) {
            log.warn("Agent directory refresh failed; using cached clearances: {}",
                    exception.getMessage());
        }
    }

    public Clearance clearanceOf(String agentId) {
        return cache.get().getOrDefault(agentId, Clearance.PUBLIC);
    }

    public List<AgentProfile> page(int page, int size) {
        return jdbc.query("""
                SELECT agent_id, display_name, clearance, updated_by, updated_at
                FROM agent_profiles ORDER BY agent_id LIMIT ? OFFSET ?
                """, MAPPER, size, (long) page * size);
    }

    public long count() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM agent_profiles", Long.class);
        return total == null ? 0 : total;
    }

    public AgentProfile get(String agentId) {
        return jdbc.query("""
                SELECT agent_id, display_name, clearance, updated_by, updated_at
                FROM agent_profiles WHERE agent_id = ?
                """, MAPPER, agentId).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Agent profile not found: " + agentId));
    }

    public AgentProfile upsert(String agentId, String displayName, Clearance clearance, String by) {
        jdbc.update("""
                INSERT INTO agent_profiles(agent_id, display_name, clearance, updated_by, updated_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (agent_id) DO UPDATE
                SET display_name = EXCLUDED.display_name,
                    clearance = EXCLUDED.clearance,
                    updated_by = EXCLUDED.updated_by,
                    updated_at = EXCLUDED.updated_at
                """, agentId, displayName, clearance.name(), by,
                Timestamp.from(java.time.Instant.now()));
        refresh();
        return get(agentId);
    }
}
