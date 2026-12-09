package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.gateway.invoke.ToolResult;

/**
 * Decorates a tool result before it reaches the agent (FR5): redaction,
 * truncation. Ordered beans, applied in order.
 */
public interface ResultFilter {

    ToolResult apply(ToolResult result, GuardContext context);
}
