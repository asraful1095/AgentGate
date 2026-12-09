package com.agentgate.agentgate.limits;

import com.agentgate.agentgate.common.AgentGateProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * FR6 blast-radius cap: at most N write calls per agent per rolling hour
 * (default 20). Once the cap is reached every further write by that agent
 * is blocked until older writes leave the window.
 */
@Component
public class BlastRadiusLimiter {

    private final SlidingWindowCounter perHour = new SlidingWindowCounter(Duration.ofHours(1));
    private final int limit;

    public BlastRadiusLimiter(AgentGateProperties properties) {
        this.limit = properties.limits().writeCallsPerHour();
    }

    public boolean tryAcquire(String agentId) {
        return perHour.tryAcquire("writes:" + agentId, limit);
    }

    public int used(String agentId) {
        return perHour.count("writes:" + agentId);
    }

    public int limit() {
        return limit;
    }

    public void reset() {
        perHour.reset();
    }
}
