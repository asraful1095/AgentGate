package com.agentgate.agentgate.gateway.invoke;

import java.util.ArrayList;
import java.util.List;

/**
 * What a downstream tool returned. {@code status} is the downstream HTTP
 * status (REST) or 200/422 for MCP results without/with isError.
 */
public record ToolResult(int status, Object body, List<String> notices, boolean truncated) {

    public ToolResult {
        notices = notices == null ? List.of() : List.copyOf(notices);
    }

    public ToolResult(int status, Object body) {
        this(status, body, List.of(), false);
    }

    public ToolResult withBody(Object newBody) {
        return new ToolResult(status, newBody, notices, truncated);
    }

    public ToolResult truncatedWith(Object newBody, String notice) {
        List<String> next = new ArrayList<>(notices);
        next.add(notice);
        return new ToolResult(status, newBody, next, true);
    }
}
