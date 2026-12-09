package com.agentgate.agentgate.gateway.guards;

import com.agentgate.agentgate.gateway.CallGuard;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.GuardResult;
import com.agentgate.agentgate.gateway.Outcome;
import com.agentgate.agentgate.registry.service.ToolCatalog;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Resolves the tool name against the registry. */
@Component
@Order(10)
public class ToolResolutionGuard implements CallGuard {

    private final ToolCatalog catalog;

    public ToolResolutionGuard(ToolCatalog catalog) {
        this.catalog = catalog;
    }

    @Override
    public GuardResult check(GuardContext context) {
        return catalog.find(context.call().toolName())
                .map(tool -> {
                    context.tool(tool);
                    return GuardResult.proceed();
                })
                .orElseGet(() -> GuardResult.block(Outcome.UNKNOWN_TOOL,
                        "No tool named " + context.call().toolName()));
    }
}
