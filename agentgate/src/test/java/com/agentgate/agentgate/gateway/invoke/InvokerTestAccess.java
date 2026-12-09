package com.agentgate.agentgate.gateway.invoke;

import java.util.Map;

/** Exposes package-private helpers to tests in other packages. */
public final class InvokerTestAccess {

    private InvokerTestAccess() {
    }

    public static String fillTemplate(String url, Map<String, Object> args) {
        return RestToolInvoker.fillTemplate(url, args);
    }

    public static Map<String, Object> fromEventStream(String text, Object id) {
        return McpToolInvoker.fromEventStream(text, id);
    }
}
