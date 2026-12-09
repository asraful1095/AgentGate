package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.gateway.Outcome;
import com.agentgate.agentgate.limits.LimitBreachedEvent;
import com.agentgate.agentgate.limits.RateLimiter;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** FR6: calls per minute per agent and per tool. */
@Component
@Order(60)
public class RateLimitGuard implements CallGuard {

    private final RateLimiter limiter;
    private final ApplicationEventPublisher events;

    public RateLimitGuard(RateLimiter limiter, ApplicationEventPublisher events) {
        this.limiter = limiter;
        this.events = events;
    }

    @Override
    public GuardResult check(GuardContext context) {
        String breached = limiter.tryAcquire(context.agentId(), context.tool().name());
        if (breached == null) {
            return GuardResult.proceed();
        }
        events.publishEvent(new LimitBreachedEvent("RATE_LIMIT", context.agentId(),
                context.tool().name(), "Exceeded " + breached));
        return GuardResult.block(Outcome.RATE_LIMITED, "Exceeded " + breached, "RATE_LIMIT");
    }

    @Override
    public boolean appliesOnResume() {
        return false;
    }
}
