package com.agentgate.agentgate.gateway.invoke;

import com.agentgate.agentgate.common.CallContext;
import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Adapter for downstream MCP servers over the Streamable HTTP transport.
 * Performs the initialize handshake once per server, keeps the
 * Mcp-Session-Id, re-initializes when the server forgets the session, and
 * accepts both application/json and text/event-stream responses.
 */
@Component
public class McpToolInvoker implements ToolInvoker {

    static final String PROTOCOL_VERSION = "2025-06-18";

    private record RpcResponse(int status, String sessionId, Map<String, Object> message) {
    }

    private final HttpClients clients;
    private final ConcurrentHashMap<String, String> sessions = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong();

    public McpToolInvoker(HttpClients clients) {
        this.clients = clients;
    }

    @Override
    public boolean supports(ToolType type) {
        return type == ToolType.MCP;
    }

    @Override
    public ToolResult invoke(ToolDefinition tool, Map<String, Object> arguments,
                             CallContext context, UUID callId) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("name", tool.downstreamName());
        params.put("arguments", arguments);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("agentgate/callId", callId.toString());
        meta.put("agentgate/agentId", context.agentId());
        if (context.endUserId() != null) {
            meta.put("agentgate/onBehalfOf", context.endUserId());
        }
        params.put("_meta", meta);

        String url = tool.endpointUrl();
        RpcResponse response = rpc(tool, session(tool), "tools/call", params);
        if (response.status() == 404 || response.status() == 400) {
            sessions.remove(url);
            response = rpc(tool, session(tool), "tools/call", params);
        }
        if (response.status() >= 500) {
            throw new DownstreamFailureException("MCP server returned HTTP " + response.status(),
                    false, null);
        }
        Map<String, Object> message = response.message();
        if (message == null) {
            throw new DownstreamFailureException("MCP server returned no JSON-RPC response",
                    false, null);
        }
        if (message.get("error") != null) {
            return new ToolResult(422, Map.of("error", message.get("error")));
        }
        Map<String, Object> result = map(message.get("result"));
        boolean isError = Boolean.TRUE.equals(result.get("isError"));
        Object body = result.containsKey("structuredContent")
                ? result.get("structuredContent")
                : result.get("content");
        return new ToolResult(isError ? 422 : 200, body);
    }

    private String session(ToolDefinition tool) {
        String existing = sessions.get(tool.endpointUrl());
        if (existing != null) {
            return existing;
        }
        Map<String, Object> params = Map.of(
                "protocolVersion", PROTOCOL_VERSION,
                "capabilities", Map.of(),
                "clientInfo", Map.of("name", "agentgate", "version", "1.0.0"));
        RpcResponse init = rpc(tool, null, "initialize", params);
        if (init.status() >= 400 || init.message() == null || init.message().get("error") != null) {
            throw new DownstreamFailureException("MCP initialize failed (HTTP " + init.status() + ")",
                    false, null);
        }
        String sessionId = init.sessionId() == null ? "" : init.sessionId();
        notifyInitialized(tool, sessionId);
        sessions.put(tool.endpointUrl(), sessionId);
        return sessionId;
    }

    private void notifyInitialized(ToolDefinition tool, String sessionId) {
        Map<String, Object> note = Map.of("jsonrpc", "2.0", "method", "notifications/initialized");
        send(tool, sessionId, note, false);
    }

    private RpcResponse rpc(ToolDefinition tool, String sessionId, String method, Object params) {
        long id = ids.incrementAndGet();
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("jsonrpc", "2.0");
        request.put("id", id);
        request.put("method", method);
        request.put("params", params);
        return send(tool, sessionId, request, true);
    }

    private RpcResponse send(ToolDefinition tool, String sessionId, Map<String, Object> payload,
                             boolean expectResponse) {
        Object id = payload.get("id");
        try {
            return clients.forTimeout(tool.timeoutMs())
                    .post()
                    .uri(URI.create(tool.endpointUrl()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                    .headers(headers -> {
                        headers.set("MCP-Protocol-Version", PROTOCOL_VERSION);
                        if (sessionId != null && !sessionId.isEmpty()) {
                            headers.set("Mcp-Session-Id", sessionId);
                        }
                    })
                    .body(payload)
                    .exchange((req, response) -> {
                        int status = response.getStatusCode().value();
                        String session = response.getHeaders().getFirst("Mcp-Session-Id");
                        String contentType = response.getHeaders().getContentType() == null
                                ? "" : response.getHeaders().getContentType().toString();
                        String text;
                        try (InputStream body = response.getBody()) {
                            text = new String(body.readNBytes(RestToolInvoker.MAX_READ_BYTES),
                                    StandardCharsets.UTF_8);
                        }
                        if (!expectResponse || text.isBlank()) {
                            return new RpcResponse(status, session, null);
                        }
                        Map<String, Object> message = contentType.startsWith("text/event-stream")
                                ? fromEventStream(text, id)
                                : map(Json.read(text));
                        return new RpcResponse(status, session, message);
                    });
        } catch (DownstreamFailureException exception) {
            throw exception;
        } catch (ResourceAccessException exception) {
            boolean timeout = exception.getCause() instanceof HttpTimeoutException;
            throw new DownstreamFailureException(
                    timeout ? "MCP tool timed out after " + tool.timeoutMs() + " ms"
                            : "MCP server unreachable: " + exception.getMessage(),
                    timeout, exception);
        } catch (RuntimeException exception) {
            throw new DownstreamFailureException("MCP call failed: " + exception.getMessage(),
                    false, exception);
        }
    }

    static Map<String, Object> fromEventStream(String text, Object id) {
        StringBuilder data = new StringBuilder();
        for (String line : (text + "\n\n").split("\n", -1)) {
            String trimmed = line.stripTrailing();
            if (trimmed.startsWith("data:")) {
                data.append(trimmed.substring(5).strip());
            } else if (trimmed.isEmpty() && !data.isEmpty()) {
                Map<String, Object> message = map(Json.read(data.toString()));
                data.setLength(0);
                if (id == null || String.valueOf(id).equals(String.valueOf(message.get("id")))) {
                    return message;
                }
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return value instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unused")
    private static List<Object> list(Object value) {
        return value instanceof List<?> l ? List.copyOf(l) : List.of();
    }
}
