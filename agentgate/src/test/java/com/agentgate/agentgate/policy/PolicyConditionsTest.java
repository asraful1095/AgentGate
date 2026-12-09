package com.agentgate.agentgate.policy;

import com.agentgate.agentgate.policy.PolicyEngine.Effect;
import com.agentgate.agentgate.policy.PolicyEngine.Mode;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyDecision;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRequest;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolicyConditionsTest {

    private static PolicyRule refundRule(Mode mode, String id, int max) {
        return new PolicyRule(id, "support-bot", "issue_refund", Effect.ALLOW,
                BigDecimal.valueOf(max), null, "customerId", null, mode);
    }

    private static PolicyEngine engine(PolicyRule... rules) {
        PolicyEngine engine = new PolicyEngine();
        engine.replacePolicies(1, List.of(rules));
        return engine;
    }

    @Test
    void ownerConditionAllowsOnlyTheRequestingCustomer() {
        PolicyEngine engine = engine(refundRule(Mode.ENFORCE, "refund", 2000));
        assertTrue(engine.evaluate(new PolicyRequest("support-bot", "issue_refund",
                Map.of("customerId", "c1", "amountBdt", 100), "c1")).allowed());
        PolicyDecision other = engine.evaluate(new PolicyRequest("support-bot", "issue_refund",
                Map.of("customerId", "c2", "amountBdt", 100), "c1"));
        assertFalse(other.allowed());
        assertEquals(PolicyEngine.DEFAULT_DENY, other.ruleId());
        assertTrue(other.reason().contains("customerId"));
        assertFalse(engine.evaluate(new PolicyRequest("support-bot", "issue_refund",
                Map.of("customerId", "c1", "amountBdt", 100), null)).allowed());
    }

    @Test
    void amountLimitIsInclusiveAndRejectsNonNumbers() {
        PolicyEngine engine = engine(refundRule(Mode.ENFORCE, "refund", 2000));
        assertTrue(engine.evaluate(new PolicyRequest("support-bot", "issue_refund",
                Map.of("customerId", "c1", "amountBdt", 2000), "c1")).allowed());
        assertFalse(engine.evaluate(new PolicyRequest("support-bot", "issue_refund",
                Map.of("customerId", "c1", "amountBdt", 2000.01), "c1")).allowed());
        assertFalse(engine.evaluate(new PolicyRequest("support-bot", "issue_refund",
                Map.of("customerId", "c1", "amountBdt", List.of(1)), "c1")).allowed());
    }

    @Test
    void wildcardDenyBeatsSpecificAllow() {
        PolicyEngine engine = engine(
                new PolicyRule("any_inventory", "*", "check_inventory", Effect.ALLOW, null),
                new PolicyRule("block_rogue", "rogue", "*", Effect.DENY, null));
        assertTrue(engine.evaluate(new PolicyRequest("bot", "check_inventory", Map.of())).allowed());
        PolicyDecision rogue = engine.evaluate(new PolicyRequest("rogue", "check_inventory", Map.of()));
        assertFalse(rogue.allowed());
        assertEquals("block_rogue", rogue.ruleId());
        assertFalse(engine.mayEverAllow("rogue", "check_inventory"));
        assertTrue(engine.mayEverAllow("bot", "check_inventory"));
    }

    @Test
    void dryRunRuleReportsButDoesNotBlock() {
        PolicyEngine engine = engine(
                refundRule(Mode.ENFORCE, "refund_2000", 2000),
                refundRule(Mode.DRY_RUN, "refund_1000_trial", 1000));
        PolicyDecision small = engine.evaluate(new PolicyRequest("support-bot", "issue_refund",
                Map.of("customerId", "c1", "amountBdt", 500), "c1"));
        assertTrue(small.allowed());
        assertNull(small.dryRunRuleId());

        PolicyDecision medium = engine.evaluate(new PolicyRequest("support-bot", "issue_refund",
                Map.of("customerId", "c1", "amountBdt", 1500), "c1"));
        assertTrue(medium.allowed());
        assertEquals("refund_2000", medium.ruleId());
        assertEquals("refund_1000_trial", medium.dryRunRuleId());
    }

    @Test
    void dryRunDenyIsReportedForAllowedCall() {
        PolicyEngine engine = engine(
                new PolicyRule("orders", "bot", "get_order", Effect.ALLOW, null),
                new PolicyRule("planned_block", "bot", "get_order", Effect.DENY, null,
                        null, null, null, Mode.DRY_RUN));
        PolicyDecision decision = engine.evaluate(new PolicyRequest("bot", "get_order", Map.of()));
        assertTrue(decision.allowed());
        assertEquals("planned_block", decision.dryRunRuleId());
    }

    @Test
    void endUserScopedRuleAppliesOnlyToThatUser() {
        PolicyEngine engine = engine(new PolicyRule("vip", "bot", "get_order", Effect.ALLOW, null,
                null, null, "vip-1", Mode.ENFORCE));
        assertTrue(engine.evaluate(new PolicyRequest("bot", "get_order", Map.of(), "vip-1")).allowed());
        assertFalse(engine.evaluate(new PolicyRequest("bot", "get_order", Map.of(), "other")).allowed());
    }
}
