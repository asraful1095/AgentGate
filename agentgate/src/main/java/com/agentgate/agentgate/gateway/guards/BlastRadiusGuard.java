package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.gateway.Outcome;
import com.agentgate.agentgate.limits.BlastRadiusLimiter;
import com.agentgate.agentgate.limits.LimitBreachedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** FR6: caps write calls per agent per hour and raises an alert on breach. */
@Component
@Order(80)
public class BlastRadiusGuard implements CallGuard {

    private final BlastRadiusLimiter limiter;
    private final ApplicationEventPublisher events;

    public BlastRadiusGuard(BlastRadiusLimiter limiter, ApplicationEventPublisher events) {
        this.limiter = limiter;
        this.events = events;
    }

    @Override
    public GuardResult check(GuardContext context) {
        if (!context.tool().writeOperation() || limiter.tryAcquire(context.agentId())) {
            return GuardResult.proceed();
        }
        String message = "Write cap of " + limiter.limit() + " per hour reached for agent "
                + context.agentId() + "; further writes are blocked";
        events.publishEvent(new LimitBreachedEvent("BLAST_RADIUS", context.agentId(),
                context.tool().name(), message));
        return GuardResult.block(Outcome.BLAST_RADIUS_EXCEEDED, message, "BLAST_RADIUS");
    }

    @Override
    public boolean appliesOnResume() {
        return false;
    }
}
