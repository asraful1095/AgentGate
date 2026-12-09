package com.agentgate.agentgate.policy;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

import static com.agentgate.agentgate.policy.PolicyEngine.*;

class PolicyEngineTest {

    private final PolicyEngine engine = new PolicyEngine();

    private PolicyRequest request(
            String agent,
            String tool,
            Object amount
    ) {
        return new PolicyRequest(
                agent,
                tool,
                Map.of("amountBdt", amount)
        );
    }

    @Test
    void shouldDenyByDefault() {
        PolicyDecision decision = engine.evaluate(
                request("agent1", "refund", 500)
        );

        assertFalse(decision.allowed());
        assertEquals("DEFAULT_DENY", decision.ruleId());
    }

    @Test
    void shouldAllowMatchingAgentAndTool() {
        engine.replacePolicies(1, List.of(
                new PolicyRule(
                        "rule1",
                        "agent1",
                        "check_inventory",
                        Effect.ALLOW,
                        null
                )
        ));

        PolicyDecision decision = engine.evaluate(
                new PolicyRequest(
                        "agent1",
                        "check_inventory",
                        Map.of()
                )
        );

        assertTrue(decision.allowed());
        assertEquals("rule1", decision.ruleId());
    }

    @Test
    void shouldRejectOtherAgent() {
        engine.replacePolicies(1, List.of(
                new PolicyRule(
                        "rule1",
                        "agent1",
                        "check_inventory",
                        Effect.ALLOW,
                        null
                )
        ));

        assertFalse(engine.evaluate(
                new PolicyRequest(
                        "agent2",
                        "check_inventory",
                        Map.of()
                )
        ).allowed());
    }

    @Test
    void shouldEnforceRefundAmountLimit() {
        engine.replacePolicies(1, List.of(
                new PolicyRule(
                        "refund_limit",
                        "agent1",
                        "refund",
                        Effect.ALLOW,
                        new BigDecimal("2000")
                )
        ));

        assertTrue(engine.evaluate(
                request("agent1", "refund", 1500)
        ).allowed());

        assertFalse(engine.evaluate(
                request("agent1", "refund", 2500)
        ).allowed());

        assertFalse(engine.evaluate(
                new PolicyRequest(
                        "agent1",
                        "refund",
                        Map.of()
                )
        ).allowed());
    }

    @Test
    void explicitDenyShouldOverrideAllow() {
        engine.replacePolicies(1, List.of(
                new PolicyRule(
                        "allow_refund",
                        "agent1",
                        "refund",
                        Effect.ALLOW,
                        new BigDecimal("2000")
                ),
                new PolicyRule(
                        "block_refund",
                        "agent1",
                        "refund",
                        Effect.DENY,
                        null
                )
        ));

        PolicyDecision decision = engine.evaluate(
                request("agent1", "refund", 500)
        );

        assertFalse(decision.allowed());
        assertEquals("block_refund", decision.ruleId());
    }

    @Test
    void shouldRejectOldPolicyVersion() {
        engine.replacePolicies(2, List.of());

        assertThrows(
                IllegalArgumentException.class,
                () -> engine.replacePolicies(1, List.of())
        );
    }

    @Test
    void shouldRejectMalformedAmount() {
        engine.replacePolicies(1, List.of(
                new PolicyRule(
                        "refund_limit",
                        "agent1",
                        "refund",
                        Effect.ALLOW,
                        new BigDecimal("2000")
                )
        ));

        assertFalse(engine.evaluate(
                request("agent1", "refund", "invalid")
        ).allowed());
    }
}
