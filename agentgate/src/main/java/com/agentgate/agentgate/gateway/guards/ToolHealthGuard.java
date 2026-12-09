package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.gateway.Outcome;
import com.agentgate.agentgate.health.ToolHealthService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** FR10: fails fast when the tool's circuit breaker is open. */
@Component
@Order(30)
public class ToolHealthGuard implements CallGuard {

    private final ToolHealthService health;

    public ToolHealthGuard(ToolHealthService health) {
        this.health = health;
    }

    @Override
    public GuardResult check(GuardContext context) {
        return health.isAvailable(context.tool().name())
                ? GuardResult.proceed()
                : GuardResult.block(Outcome.TOOL_UNAVAILABLE,
                        "Tool is down (circuit open); retry later");
    }
}
