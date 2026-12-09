package com.agentgate.agentgate.health;

import com.agentgate.agentgate.common.AgentGateProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * FR10 downstream health: one Resilience4j circuit breaker per tool.
 * A tool whose breaker is OPEN is hidden from agents' tool lists; after
 * {@code open-state-wait} it moves to HALF_OPEN by itself, becomes
 * visible again and a few trial calls decide whether it has recovered.
 */
@Service
public class ToolHealthService {

    private static final Logger log = LoggerFactory.getLogger(ToolHealthService.class);

    public record ToolHealth(String toolName, String state, float failureRatePercent,
                             int bufferedCalls, boolean available) {
    }

    private final CircuitBreakerRegistry registry;

    public ToolHealthService(AgentGateProperties properties, MeterRegistry meters) {
        AgentGateProperties.Health health = properties.health();
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(health.failureRateThreshold())
                .slidingWindowSize(health.slidingWindowSize())
                .minimumNumberOfCalls(health.minimumCalls())
                .waitDurationInOpenState(health.openStateWait())
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .permittedNumberOfCallsInHalfOpenState(2)
                .build();
        this.registry = CircuitBreakerRegistry.of(config);
        TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(registry).bindTo(meters);
    }

    public CircuitBreaker breakerFor(String toolName) {
        CircuitBreaker breaker = registry.circuitBreaker(toolName);
        return breaker;
    }

    public boolean isAvailable(String toolName) {
        return registry.find(toolName)
                .map(ToolHealthService::available)
                .orElse(true);
    }

    public List<ToolHealth> all() {
        return registry.getAllCircuitBreakers().stream()
                .map(cb -> new ToolHealth(cb.getName(), cb.getState().name(),
                        cb.getMetrics().getFailureRate(),
                        cb.getMetrics().getNumberOfBufferedCalls(), available(cb)))
                .sorted(Comparator.comparing(ToolHealth::toolName))
                .toList();
    }

    /** Test and operations hook: close a breaker by hand. */
    public void reset(String toolName) {
        registry.find(toolName).ifPresent(cb -> {
            cb.reset();
            log.info("Circuit breaker for {} reset", toolName);
        });
    }

    private static boolean available(CircuitBreaker breaker) {
        CircuitBreaker.State state = breaker.getState();
        return state != CircuitBreaker.State.OPEN
                && state != CircuitBreaker.State.FORCED_OPEN;
    }
}
