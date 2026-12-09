package com.agentgate.agentgate.gateway;

import com.agentgate.agentgate.common.CallContext;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Command object: one requested tool call travelling through the pipeline. */
public record ToolCall(UUID callId, CallContext context, String toolName, Map<String, Object> arguments) {

    public ToolCall {
        Objects.requireNonNull(callId, "callId");
        Objects.requireNonNull(context, "context");
        if (toolName == null || toolName.isBlank() || toolName.length() > 120) {
            throw new IllegalArgumentException("Invalid tool name");
        }
        arguments = arguments == null ? Map.of() : arguments;
    }

    public static ToolCall of(CallContext context, String toolName, Map<String, Object> arguments) {
        return new ToolCall(UUID.randomUUID(), context, toolName, arguments);
    }
}
