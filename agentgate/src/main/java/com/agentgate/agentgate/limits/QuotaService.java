package com.agentgate.agentgate.limits;

import com.agentgate.agentgate.common.AgentGateProperties;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * FR6 daily quotas per agent (all tools), per tool (all agents) and per
 * agent-tool pair.
 *
 * <p>Counting happens in memory with atomic compare-and-increment, so the
 * hot path never waits on a row lock (QA2) and keeps working when the
 * database is down (QA4). Each counter is seeded from PostgreSQL the first
 * time it is used on a day, and increments are flushed to PostgreSQL every
 * 2 seconds, so counts survive restarts. Trade-off: with several instances a
 * quota can be overshot by at most what the other instances counted in the
 * last flush interval.
 */
@Service
public class QuotaService {

    private static final Logger log = LoggerFactory.getLogger(QuotaService.class);
    private static final String ANY = "*";

    record Key(String agentId, String toolName, LocalDate day) {
    }

    static final class Counter {
        final AtomicLong used;
        final AtomicLong unflushed = new AtomicLong();

        Counter(long seed) {
            this.used = new AtomicLong(seed);
        }
    }

    private final JdbcTemplate jdbc;
    private final TaskScheduler scheduler;
    private final AgentGateProperties.Limits limits;
    private final Map<Key, Counter> counters = new ConcurrentHashMap<>();

    public QuotaService(JdbcTemplate jdbc, TaskScheduler scheduler, AgentGateProperties properties) {
        this.jdbc = jdbc;
        this.scheduler = scheduler;
        this.limits = properties.limits();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        scheduler.scheduleWithFixedDelay(this::flush, Duration.ofSeconds(2));
    }

    /** Returns null when the call fits every quota, else which quota is spent. */
    public String consume(String agentId, String toolName) {
        if (agentId == null || agentId.isBlank() || toolName == null || toolName.isBlank()) {
            throw new IllegalArgumentException("Invalid quota identity");
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Key agentKey = new Key(agentId, ANY, today);
        Key toolKey = new Key(ANY, toolName, today);
        Key pairKey = new Key(agentId, toolName, today);
        if (!tryIncrement(agentKey, limits.agentDailyQuota())) {
            return "agent daily quota of " + limits.agentDailyQuota();
        }
        if (!tryIncrement(toolKey, limits.toolDailyQuota())) {
            decrement(agentKey);
            return "tool daily quota of " + limits.toolDailyQuota();
        }
        if (!tryIncrement(pairKey, limits.agentToolDailyQuota())) {
            decrement(agentKey);
            decrement(toolKey);
            return "agent-tool daily quota of " + limits.agentToolDailyQuota();
        }
        return null;
    }

    public long used(String agentId, String toolName) {
        Counter counter = counters.get(new Key(agentId, toolName, LocalDate.now(ZoneOffset.UTC)));
        return counter == null ? 0 : counter.used.get();
    }

    private boolean tryIncrement(Key key, int limit) {
        Counter counter = counters.computeIfAbsent(key, this::seed);
        while (true) {
            long current = counter.used.get();
            if (current >= limit) {
                return false;
            }
            if (counter.used.compareAndSet(current, current + 1)) {
                counter.unflushed.incrementAndGet();
                return true;
            }
        }
    }

    private void decrement(Key key) {
        Counter counter = counters.get(key);
        counter.used.decrementAndGet();
        counter.unflushed.decrementAndGet();
    }

    private Counter seed(Key key) {
        try {
            List<Integer> stored = jdbc.queryForList("""
                    SELECT used_count FROM agent_tool_quota
                    WHERE agent_id = ? AND tool_name = ? AND usage_date = ?
                    """, Integer.class, key.agentId(), key.toolName(), key.day());
            return new Counter(stored.isEmpty() ? 0 : stored.get(0));
        } catch (RuntimeException exception) {
            log.warn("Quota store unavailable; counting {} from zero in memory: {}",
                    key, exception.getMessage());
            return new Counter(0);
        }
    }

    /** Writes counted-but-unsaved increments; keeps them if the database is down. */
    public void flush() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<Key> stale = new ArrayList<>();
        boolean failed = false;
        for (Map.Entry<Key, Counter> entry : counters.entrySet()) {
            Key key = entry.getKey();
            Counter counter = entry.getValue();
            long delta = failed ? 0 : counter.unflushed.getAndSet(0);
            if (delta != 0) {
                try {
                    jdbc.update("""
                            INSERT INTO agent_tool_quota (agent_id, tool_name, usage_date, used_count)
                            VALUES (?, ?, ?, GREATEST(?, 0))
                            ON CONFLICT (agent_id, tool_name, usage_date)
                            DO UPDATE SET used_count = GREATEST(agent_tool_quota.used_count + ?, 0)
                            """, key.agentId(), key.toolName(), key.day(), delta, delta);
                } catch (RuntimeException exception) {
                    counter.unflushed.addAndGet(delta);
                    failed = true;
                    log.warn("Quota flush failed; will retry: {}", exception.getMessage());
                }
            }
            if (key.day().isBefore(today) && counter.unflushed.get() == 0) {
                stale.add(key);
            }
        }
        stale.forEach(counters::remove);
    }

    @PreDestroy
    public void shutdown() {
        flush();
    }
}
