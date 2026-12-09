package com.agentgate.agentgate.gateway.invoke;

import com.agentgate.agentgate.common.CallContext;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;

import java.util.Map;
import java.util.UUID;

/**
 * Strategy + Adapter: one implementation per downstream protocol.
 * Adding a protocol means adding a bean, not editing the gateway.
 */
public interface ToolInvoker {

    boolean supports(ToolType type);

    ToolResult invoke(ToolDefinition tool, Map<String, Object> arguments,
                      CallContext context, UUID callId);
}
