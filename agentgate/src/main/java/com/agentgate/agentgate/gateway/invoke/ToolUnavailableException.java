package com.agentgate.agentgate.gateway.invoke;

/** The tool's circuit breaker is open; the call was not attempted. */
public class ToolUnavailableException extends RuntimeException {

    public ToolUnavailableException(String toolName) {
        super("Tool " + toolName + " is temporarily unavailable (circuit open)");
    }
}
