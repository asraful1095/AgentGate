package com.agentgate.agentgate.registry.service;

import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.registry.ToolRegistryChangedEvent;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * In-memory read model of the registry used on the hot path (QA2) and kept
 * serving the last known tools when the database is down (QA4).
 */
@Component
public class ToolCatalog {

    private static final Logger log = LoggerFactory.getLogger(ToolCatalog.class);

    private final ToolRegistryService registry;
    private final TaskScheduler scheduler;
    private final AgentGateProperties properties;
    private final AtomicReference<Map<String, ToolDefinition>> tools =
            new AtomicReference<>(Map.of());
    private volatile boolean loaded;

    public ToolCatalog(
            ToolRegistryService registry,
            TaskScheduler scheduler,
            AgentGateProperties properties) {
        this.registry = registry;
        this.scheduler = scheduler;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        refresh();
        scheduler.scheduleWithFixedDelay(this::refresh,
                properties.registry().refreshInterval());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onChange(ToolRegistryChangedEvent event) {
        refresh();
    }

    public void refresh() {
        try {
            Map<String, ToolDefinition> next = new LinkedHashMap<>();
            for (ToolDefinition tool : registry.findAll()) {
                next.put(tool.name(), tool);
            }
            tools.set(Map.copyOf(next));
            loaded = true;
        } catch (RuntimeException exception) {
            log.warn("Tool catalog refresh failed; serving last known tools: {}",
                    exception.getMessage());
        }
    }

    public Optional<ToolDefinition> find(String name) {
        if (!loaded) {
            refresh();
        }
        return Optional.ofNullable(tools.get().get(name));
    }

    public Collection<ToolDefinition> all() {
        if (!loaded) {
            refresh();
        }
        return tools.get().values();
    }
}
