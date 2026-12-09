package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.health.ToolHealthService;
import com.agentgate.agentgate.killswitch.KillSwitchService;
import com.agentgate.agentgate.policy.PolicyCache;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.service.ToolCatalog;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * The tools one agent can see (FR1, FR10): some policy may allow it, no
 * kill switch covers it, and its circuit breaker is not open.
 */
@Service
public class ToolDirectory {

    private final ToolCatalog catalog;
    private final PolicyCache policies;
    private final ToolHealthService health;
    private final KillSwitchService killSwitches;

    public ToolDirectory(ToolCatalog catalog, PolicyCache policies, ToolHealthService health,
                         KillSwitchService killSwitches) {
        this.catalog = catalog;
        this.policies = policies;
        this.health = health;
        this.killSwitches = killSwitches;
    }

    public List<ToolDefinition> visibleTo(String agentId) {
        return catalog.all().stream()
                .filter(tool -> policies.mayEverAllow(agentId, tool.name()))
                .filter(tool -> health.isAvailable(tool.name()))
                .filter(tool -> killSwitches.blocking(agentId, tool.name(),
                        tool.writeOperation()).isEmpty())
                .sorted(Comparator.comparing(ToolDefinition::name))
                .toList();
    }
}
