package com.agentgate.agentgate.gateway.invoke;

import com.agentgate.agentgate.common.CallContext;
import com.agentgate.agentgate.health.ToolHealthService;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Decorator around the protocol strategies: every downstream call runs
 * inside the tool's circuit breaker (FR10). Per-tool timeouts are enforced
 * by the HTTP client's read timeout; timeouts count as breaker failures.
 */
@Service
public class ToolInvocationService {

    private final List<ToolInvoker> invokers;
    private final ToolHealthService health;

    public ToolInvocationService(List<ToolInvoker> invokers, ToolHealthService health) {
        this.invokers = invokers;
        this.health = health;
    }

    public ToolResult invoke(ToolDefinition tool, Map<String, Object> arguments,
                             CallContext context, UUID callId) {
        ToolInvoker invoker = invokers.stream()
                .filter(candidate -> candidate.supports(tool.toolType()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No invoker for " + tool.toolType()));
        CircuitBreaker breaker = health.breakerFor(tool.name());
        try {
            return breaker.executeCallable(() -> invoker.invoke(tool, arguments, context, callId));
        } catch (CallNotPermittedException exception) {
            throw new ToolUnavailableException(tool.name());
        } catch (DownstreamFailureException | IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new DownstreamFailureException("Tool call failed: " + exception.getMessage(),
                    false, exception);
        }
    }
}
