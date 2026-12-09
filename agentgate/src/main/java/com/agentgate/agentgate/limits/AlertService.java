package com.agentgate.agentgate.limits;

import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.common.NotFoundException;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * FR6 alerts. Each breach is logged, counted in Micrometer, stored and
 * optionally posted to a webhook. Repeated breaches for the same agent,
 * tool and kind raise at most one alert per minute.
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private static final RowMapper<Alert> MAPPER = (rs, row) -> new Alert(
            rs.getLong("id"), rs.getString("kind"), rs.getString("agent_id"),
            rs.getString("tool_name"), rs.getString("message"),
            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
            rs.getString("acknowledged_by"),
            rs.getObject("acknowledged_at", OffsetDateTime.class) == null ? null
                    : rs.getObject("acknowledged_at", OffsetDateTime.class).toInstant());

    private final JdbcTemplate jdbc;
    private final MeterRegistry meters;
    private final String webhookUrl;
    private final RestClient client;
    private final SlidingWindowCounter dedupe = new SlidingWindowCounter(Duration.ofMinutes(1));

    public AlertService(JdbcTemplate jdbc, MeterRegistry meters, AgentGateProperties properties,
                        RestClient.Builder builder) {
        this.jdbc = jdbc;
        this.meters = meters;
        this.webhookUrl = properties.alerts().webhookUrl();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.clone().requestFactory(factory).build();
    }

    @EventListener
    public void on(LimitBreachedEvent event) {
        meters.counter("agentgate.limits.breaches", "kind", event.kind()).increment();
        String key = event.kind() + "|" + event.agentId() + "|" + event.toolName();
        if (!dedupe.tryAcquire(key, 1)) {
            return;
        }
        log.warn("ALERT {} agent={} tool={}: {}", event.kind(), event.agentId(),
                event.toolName(), event.message());
        try {
            jdbc.update("INSERT INTO alerts(kind, agent_id, tool_name, message) VALUES (?, ?, ?, ?)",
                    event.kind(), event.agentId(), event.toolName(), event.message());
        } catch (RuntimeException exception) {
            log.warn("Could not store alert: {}", exception.getMessage());
        }
        if (webhookUrl != null && !webhookUrl.isBlank()) {
            Map<String, Object> body = Map.of(
                    "type", "agentgate.limit.breached",
                    "text", "AgentGate alert " + event.kind() + ": " + event.message(),
                    "kind", event.kind(),
                    "agentId", String.valueOf(event.agentId()),
                    "toolName", String.valueOf(event.toolName()));
            Thread.ofVirtual().start(() -> {
                try {
                    client.post().uri(webhookUrl).contentType(MediaType.APPLICATION_JSON)
                            .body(body).retrieve().toBodilessEntity();
                } catch (RuntimeException exception) {
                    log.warn("Alert webhook failed: {}", exception.getMessage());
                }
            });
        }
    }

    public List<Alert> page(int page, int size) {
        return jdbc.query("SELECT * FROM alerts ORDER BY id DESC LIMIT ? OFFSET ?",
                MAPPER, size, (long) page * size);
    }

    public long count() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM alerts", Long.class);
        return total == null ? 0 : total;
    }

    public void acknowledge(long id, String by) {
        int updated = jdbc.update("""
                UPDATE alerts SET acknowledged_by = ?, acknowledged_at = CURRENT_TIMESTAMP
                WHERE id = ? AND acknowledged_at IS NULL
                """, by, id);
        if (updated == 0) {
            throw new NotFoundException("Open alert not found: " + id);
        }
    }
}
