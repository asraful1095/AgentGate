package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.registry.model.RiskLevel;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** FR4: allowed calls to high-risk tools are held for a human. */
@Component
@Order(90)
public class ApprovalGuard implements CallGuard {

    @Override
    public GuardResult check(GuardContext context) {
        if (context.tool().riskLevel() == RiskLevel.HIGH) {
            return GuardResult.hold("High-risk tool requires human approval");
        }
        return GuardResult.proceed();
    }

    @Override
    public boolean appliesOnResume() {
        return false;
    }
}
