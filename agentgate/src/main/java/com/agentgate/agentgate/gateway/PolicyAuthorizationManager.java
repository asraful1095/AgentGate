package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.policy.PolicyCache;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyDecision;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRequest;
import com.agentgate.agentgate.registry.model.RiskLevel;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * Custom Spring Security {@link AuthorizationManager} that turns the policy
 * engine's decision into an authorization result (FR3). It also checks that
 * the authenticated principal is the agent the call claims to come from.
 */
@Component
public class PolicyAuthorizationManager implements AuthorizationManager<GuardContext> {

    /** Carries the full policy decision (rule, version, reason) to the caller. */
    public static final class PolicyAuthorizationDecision extends AuthorizationDecision {

        private final PolicyDecision policy;

        public PolicyAuthorizationDecision(PolicyDecision policy) {
            super(policy.allowed());
            this.policy = policy;
        }

        public PolicyDecision policy() {
            return policy;
        }
    }

    private final PolicyCache policies;

    public PolicyAuthorizationManager(PolicyCache policies) {
        this.policies = policies;
    }

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> authentication,
                                         GuardContext context) {
        if (!context.isResumedAfterApproval()) {
            Authentication caller = authentication.get();
            if (caller != null && !(caller instanceof AnonymousAuthenticationToken)
                    && caller.isAuthenticated()
                    && !caller.getName().equals(context.agentId())) {
                return new PolicyAuthorizationDecision(new PolicyDecision(false, "IDENTITY_MISMATCH",
                        policies.version(), "Authenticated client is not the calling agent"));
            }
        }
        PolicyDecision decision = policies.evaluate(
                new PolicyRequest(context.agentId(), context.tool().name(),
                        context.arguments(), context.endUserId()),
                context.tool().riskLevel() == RiskLevel.LOW);
        return new PolicyAuthorizationDecision(decision);
    }
}
