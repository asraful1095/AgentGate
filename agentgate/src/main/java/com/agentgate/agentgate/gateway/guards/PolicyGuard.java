package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.gateway.Outcome;
import com.agentgate.agentgate.gateway.PolicyAuthorizationManager;
import com.agentgate.agentgate.gateway.PolicyAuthorizationManager.PolicyAuthorizationDecision;
import org.springframework.core.annotation.Order;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** FR3: delegates to the Spring Security AuthorizationManager for policy. */
@Component
@Order(50)
public class PolicyGuard implements CallGuard {

    private final PolicyAuthorizationManager authorization;

    public PolicyGuard(PolicyAuthorizationManager authorization) {
        this.authorization = authorization;
    }

    @Override
    public GuardResult check(GuardContext context) {
        AuthorizationResult result = authorization.authorize(
                () -> SecurityContextHolder.getContext().getAuthentication(), context);
        PolicyAuthorizationDecision decision = (PolicyAuthorizationDecision) result;
        context.policy(decision.policy());
        if (decision.isGranted()) {
            return GuardResult.proceed();
        }
        return GuardResult.block(Outcome.DENIED_BY_POLICY, decision.policy().reason(),
                decision.policy().ruleId());
    }
}
