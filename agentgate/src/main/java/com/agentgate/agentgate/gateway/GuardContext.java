package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.policy.PolicyEngine.PolicyDecision;
import com.agentgate.agentgate.registry.model.ToolDefinition;

import java.util.Map;

/** Mutable state shared by the guards while one call is checked. */
public final class GuardContext {

    private final ToolCall call;
    private final boolean resumedAfterApproval;
    private final Map<String, Object> arguments;
    private ToolDefinition tool;
    private PolicyDecision policy;

    public GuardContext(ToolCall call, Map<String, Object> arguments, boolean resumedAfterApproval) {
        this.call = call;
        this.arguments = arguments;
        this.resumedAfterApproval = resumedAfterApproval;
    }

    public ToolCall call() {
        return call;
    }

    public String agentId() {
        return call.context().agentId();
    }

    public String endUserId() {
        return call.context().endUserId();
    }

    public Map<String, Object> arguments() {
        return arguments;
    }

    public boolean isResumedAfterApproval() {
        return resumedAfterApproval;
    }

    public ToolDefinition tool() {
        return tool;
    }

    public void tool(ToolDefinition tool) {
        this.tool = tool;
    }

    public PolicyDecision policy() {
        return policy;
    }

    public void policy(PolicyDecision policy) {
        this.policy = policy;
    }
}
