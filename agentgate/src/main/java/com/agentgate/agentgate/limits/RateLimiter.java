package com.agentgate.agentgate.limits;

import com.agentgate.agentgate.common.AgentGateProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** FR6: per-agent and per-tool calls-per-minute limits (in memory). */
@Component
public class RateLimiter {

    private final SlidingWindowCounter perMinute = new SlidingWindowCounter(Duration.ofMinutes(1));
    private final AgentGateProperties.Limits limits;

    public RateLimiter(AgentGateProperties properties) {
        this.limits = properties.limits();
    }

    /** Returns null when allowed, otherwise which limit was hit. */
    public String tryAcquire(String agentId, String toolName) {
        String agentKey = "agent:" + agentId;
        String toolKey = "tool:" + toolName;
        if (!perMinute.wouldAllow(agentKey, limits.agentRatePerMinute())) {
            return "agent rate limit of " + limits.agentRatePerMinute() + "/min";
        }
        if (!perMinute.wouldAllow(toolKey, limits.toolRatePerMinute())) {
            return "tool rate limit of " + limits.toolRatePerMinute() + "/min";
        }
        perMinute.tryAcquire(agentKey, limits.agentRatePerMinute());
        perMinute.tryAcquire(toolKey, limits.toolRatePerMinute());
        return null;
    }

    public void reset() {
        perMinute.reset();
    }
}
