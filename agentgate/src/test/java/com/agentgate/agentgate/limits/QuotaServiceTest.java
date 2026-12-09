package com.agentgate.agentgate.limits;

import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.support.TestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.TaskScheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuotaServiceTest {

    private static AgentGateProperties limits(int agentDaily, int toolDaily, int pairDaily) {
        AgentGateProperties d = TestProperties.defaults();
        return new AgentGateProperties(d.policy(), d.approval(),
                new AgentGateProperties.Limits(1000, 1000, agentDaily, toolDaily, pairDaily, 20),
                d.guards(), d.registry(), d.health(), d.audit(), d.alerts());
    }

    @Test
    void enforcesThePairQuotaWithoutConsumingTheOthers() {
        QuotaService quotas = new QuotaService(mock(JdbcTemplate.class), mock(TaskScheduler.class),
                limits(100, 100, 2));
        assertNull(quotas.consume("bot", "refund"));
        assertNull(quotas.consume("bot", "refund"));
        String spent = quotas.consume("bot", "refund");
        assertNotNull(spent);
        assertTrue(spent.contains("agent-tool"));
        assertEquals(2, quotas.used("bot", "*"), "a refused call must not count against the agent quota");
        assertNull(quotas.consume("bot", "lookup"));
    }

    @Test
    void seedsFromTheDatabaseAndSurvivesAnOutage() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(Integer.class), eq("bot"), eq("*"), org.mockito.ArgumentMatchers.any()))
                .thenReturn(java.util.List.of(5));
        QuotaService quotas = new QuotaService(jdbc, mock(TaskScheduler.class), limits(5, 100, 100));
        assertNotNull(quotas.consume("bot", "lookup"), "already used 5 of 5 today according to the database");

        JdbcTemplate down = mock(JdbcTemplate.class, invocation -> {
            throw new org.springframework.dao.DataAccessResourceFailureException("down");
        });
        QuotaService offline = new QuotaService(down, mock(TaskScheduler.class), limits(5, 100, 100));
        assertNull(offline.consume("bot", "lookup"));
    }

    @Test
    void rejectsBlankIdentity() {
        QuotaService quotas = new QuotaService(mock(JdbcTemplate.class), mock(TaskScheduler.class),
                TestProperties.defaults());
        assertThrows(IllegalArgumentException.class, () -> quotas.consume("", "x"));
    }
}
