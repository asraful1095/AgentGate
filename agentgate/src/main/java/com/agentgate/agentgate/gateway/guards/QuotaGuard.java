package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.gateway.Outcome;
import com.agentgate.agentgate.limits.LimitBreachedEvent;
import com.agentgate.agentgate.limits.QuotaService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** FR6: daily quotas per agent, per tool and per agent-tool pair. */
@Component
@Order(70)
public class QuotaGuard implements CallGuard {

    private final QuotaService quotas;
    private final ApplicationEventPublisher events;

    public QuotaGuard(QuotaService quotas, ApplicationEventPublisher events) {
        this.quotas = quotas;
        this.events = events;
    }

    @Override
    public GuardResult check(GuardContext context) {
        String spent = quotas.consume(context.agentId(), context.tool().name());
        if (spent == null) {
            return GuardResult.proceed();
        }
        events.publishEvent(new LimitBreachedEvent("DAILY_QUOTA", context.agentId(),
                context.tool().name(), "Used up " + spent));
        return GuardResult.block(Outcome.QUOTA_EXCEEDED, "Used up " + spent, "DAILY_QUOTA");
    }

    @Override
    public boolean appliesOnResume() {
        return false;
    }
}
