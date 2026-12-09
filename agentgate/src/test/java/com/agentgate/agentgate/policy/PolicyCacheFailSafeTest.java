package com.agentgate.agentgate.policy;

import com.agentgate.agentgate.policy.PolicyEngine.Effect;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyDecision;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRequest;
import com.agentgate.agentgate.policy.PolicyEngine.PolicyRule;
import com.agentgate.agentgate.policy.persistence.PersistentPolicyService;
import com.agentgate.agentgate.support.TestProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.scheduling.TaskScheduler;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** QA4 logic: low risk keeps the last known policy; medium/high fail closed. */
class PolicyCacheFailSafeTest {

    @Test
    void storeOutageFailsClosedExceptForLowRisk() {
        PersistentPolicyService store = mock(PersistentPolicyService.class);
        when(store.currentVersion()).thenReturn(1L);
        when(store.rulesOf(1L)).thenReturn(List.of(
                new PolicyRule("orders", "bot", "get_order", Effect.ALLOW, null),
                new PolicyRule("messages", "bot", "send_message", Effect.ALLOW, null)));
        PolicyCache cache = new PolicyCache(store, mock(TaskScheduler.class),
                TestProperties.defaults(), new SimpleMeterRegistry());
        cache.refresh();
        assertTrue(cache.isStoreReachable());

        when(store.currentVersion()).thenThrow(new DataAccessResourceFailureException("db down"));
        cache.refresh();
        assertFalse(cache.isStoreReachable());

        PolicyDecision low = cache.evaluate(new PolicyRequest("bot", "get_order", Map.of()), true);
        assertTrue(low.allowed());
        assertTrue(low.reason().contains("last known policy"));

        PolicyDecision medium = cache.evaluate(new PolicyRequest("bot", "send_message", Map.of()), false);
        assertFalse(medium.allowed());
        assertEquals(PolicyCache.FAIL_CLOSED_RULE, medium.ruleId());
    }

    @Test
    void neverLoadedPolicyFailsClosedForEverything() {
        PersistentPolicyService store = mock(PersistentPolicyService.class);
        when(store.currentVersion()).thenThrow(new DataAccessResourceFailureException("db down"));
        PolicyCache cache = new PolicyCache(store, mock(TaskScheduler.class),
                TestProperties.defaults(), new SimpleMeterRegistry());
        cache.refresh();
        assertFalse(cache.evaluate(new PolicyRequest("bot", "get_order", Map.of()), true).allowed());
    }
}
