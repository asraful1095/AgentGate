package com.agentgate.agentgate.gateway.invoke;

import com.agentgate.agentgate.common.CallContext;
import com.agentgate.agentgate.common.Json;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adapter for plain REST tools. Path templates such as {orderId} are filled
 * from the arguments; for GET and DELETE the rest become query parameters,
 * otherwise the rest are sent as a JSON body.
 */
@Component
public class RestToolInvoker implements ToolInvoker {

    static final int MAX_READ_BYTES = 8 * 1024 * 1024;
    private static final Pattern TEMPLATE = Pattern.compile("\\{([A-Za-z0-9_]{1,64})\\}");

    private final HttpClients clients;

    public RestToolInvoker(HttpClients clients) {
        this.clients = clients;
    }

    @Override
    public boolean supports(ToolType type) {
        return type == ToolType.REST;
    }

    @Override
    public ToolResult invoke(ToolDefinition tool, Map<String, Object> arguments,
                             CallContext context, UUID callId) {
        Map<String, Object> remaining = new LinkedHashMap<>(arguments);
        String url = fillTemplate(tool.endpointUrl(), remaining);
        HttpMethod method = HttpMethod.valueOf(tool.httpMethod());
        RestClient client = clients.forTimeout(tool.timeoutMs());
        try {
            RestClient.RequestBodySpec request;
            if (method == HttpMethod.GET || method == HttpMethod.DELETE) {
                UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(url);
                remaining.forEach((key, value) -> {
                    if (value instanceof List<?> values) {
                        values.forEach(v -> uri.queryParam(key, String.valueOf(v)));
                    } else if (value != null) {
                        uri.queryParam(key, String.valueOf(value));
                    }
                });
                request = client.method(method).uri(uri.encode().build().toUri());
            } else {
                request = client.method(method).uri(URI.create(url));
                request.contentType(MediaType.APPLICATION_JSON).body(remaining);
            }
            return request
                    .accept(MediaType.APPLICATION_JSON, MediaType.ALL)
                    .header("X-AgentGate-Call-Id", callId.toString())
                    .header("X-AgentGate-Agent", context.agentId())
                    .header("X-AgentGate-On-Behalf-Of",
                            context.endUserId() == null ? "" : context.endUserId())
                    .exchange((req, response) -> {
                        int status = response.getStatusCode().value();
                        byte[] bytes;
                        try (InputStream body = response.getBody()) {
                            bytes = body.readNBytes(MAX_READ_BYTES);
                        }
                        if (status >= 500) {
                            throw new DownstreamFailureException(
                                    "Tool returned HTTP " + status, false, null);
                        }
                        return new ToolResult(status, parse(bytes));
                    });
        } catch (DownstreamFailureException exception) {
            throw exception;
        } catch (ResourceAccessException exception) {
            boolean timeout = hasCause(exception, HttpTimeoutException.class)
                    || hasCause(exception, java.net.SocketTimeoutException.class);
            throw new DownstreamFailureException(
                    timeout ? "Tool timed out after " + tool.timeoutMs() + " ms"
                            : "Tool unreachable: " + exception.getMessage(),
                    timeout, exception);
        } catch (RuntimeException exception) {
            throw new DownstreamFailureException("Tool call failed: " + exception.getMessage(),
                    false, exception);
        }
    }

    static String fillTemplate(String url, Map<String, Object> remaining) {
        Matcher matcher = TEMPLATE.matcher(url);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String name = matcher.group(1);
            Object value = remaining.remove(name);
            if (value == null) {
                throw new IllegalArgumentException("Missing path argument " + name);
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    UriUtils.encodePathSegment(String.valueOf(value), StandardCharsets.UTF_8)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    static Object parse(byte[] bytes) {
        if (bytes.length == 0) {
            return null;
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        try {
            return Json.read(text);
        } catch (RuntimeException notJson) {
            return text;
        }
    }

    private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
