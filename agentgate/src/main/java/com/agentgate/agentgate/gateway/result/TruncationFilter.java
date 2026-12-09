package com.agentgate.agentgate.gateway.result;

import com.agentgate.agentgate.common.AgentGateProperties;
import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.gateway.GuardContext;
import com.agentgate.agentgate.gateway.ResultFilter;
import com.agentgate.agentgate.gateway.invoke.ToolResult;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** FR5: results larger than the limit are cut and the agent is told so. */
@Component
@Order(20)
public class TruncationFilter implements ResultFilter {

    private final int maxBytes;

    public TruncationFilter(AgentGateProperties properties) {
        this.maxBytes = properties.guards().maxResultBytes();
    }

    @Override
    public ToolResult apply(ToolResult result, GuardContext context) {
        if (result.body() == null) {
            return result;
        }
        String json = Json.write(result.body());
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return result;
        }
        String notice = "Result truncated by AgentGate from " + bytes.length + " to "
                + maxBytes + " bytes";
        String preview = cut(result.body() instanceof String text ? text : json, maxBytes);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("truncated", true);
        body.put("notice", notice);
        body.put("originalBytes", bytes.length);
        body.put("preview", preview);
        return result.truncatedWith(body, notice);
    }

    /** Cuts to at most maxBytes of UTF-8 without splitting a character. */
    static String cut(String text, int maxBytes) {
        StringBuilder out = new StringBuilder();
        int used = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int size = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
            if (used + size > maxBytes) {
                break;
            }
            out.appendCodePoint(cp);
            used += size;
            i += Character.charCount(cp);
        }
        return out.toString();
    }
}
