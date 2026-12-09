
package com.agentgate.agentgate.registry.validation;

import com.agentgate.agentgate.registry.dto.RegisterToolRequest;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class ToolInputValidator {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private static final int MAX_URL_LENGTH = 2048;
    private static final int MAX_SCHEMA_LENGTH = 65536;

    private ToolInputValidator() {
    }

    public static void validate(RegisterToolRequest request) {
        validate(request, Set.of());
    }

    /**
     * Validates a registration. Hosts listed in {@code allowedInternalHosts}
     * (for example the docker-compose service name of a mock tool server)
     * may use plain HTTP and any port; every other host must be a public
     * HTTPS endpoint, which blocks SSRF towards internal addresses.
     */
    public static void validate(
            RegisterToolRequest request,
            Set<String> allowedInternalHosts) {
        if (request == null) {
            throw new IllegalArgumentException(
                    "Tool registration request is required");
        }
        validateEndpointUrl(
                withoutPathTemplates(request.endpointUrl()),
                allowedInternalHosts);
        validateInputSchema(request.inputSchema());
    }

    /** OpenAPI path templates such as /orders/{orderId} are filled at call time. */
    static String withoutPathTemplates(String value) {
        return value == null
                ? null
                : value.replaceAll("\\{[A-Za-z0-9_]{1,64}\\}", "p");
    }

    public static void validateEndpointUrl(
            String value,
            Set<String> allowedInternalHosts) {
        if (value != null && allowedInternalHosts != null
                && !allowedInternalHosts.isEmpty()
                && value.length() <= MAX_URL_LENGTH) {
            try {
                URI uri = URI.create(value);
                String scheme = uri.getScheme();
                String host = uri.getHost();
                if (host != null
                        && ("http".equalsIgnoreCase(scheme)
                            || "https".equalsIgnoreCase(scheme))
                        && uri.getRawUserInfo() == null
                        && uri.getRawFragment() == null
                        && allowedInternalHosts.contains(
                                host.toLowerCase(Locale.ROOT))) {
                    return;
                }
            } catch (IllegalArgumentException ignored) {
                // fall through to the strict checks, which report the error
            }
        }
        validateEndpointUrl(value);
    }

    public static void validateEndpointUrl(String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Endpoint URL is required");
        }

        if (value.length() > MAX_URL_LENGTH) {
            throw new IllegalArgumentException(
                    "Endpoint URL is too long");
        }

        URI uri;

        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Invalid endpoint URL");
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException(
                    "Endpoint must use HTTPS");
        }

        if (uri.isOpaque()
                || uri.getHost() == null
                || uri.getRawUserInfo() != null
                || uri.getRawFragment() != null) {
            throw new IllegalArgumentException(
                    "Invalid endpoint URL");
        }

        String host = uri.getHost()
                .toLowerCase(Locale.ROOT);

        if (host.length() > 253
                || host.equals("localhost")
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal")
                || host.startsWith("[")
                || host.matches("[0-9.]+")) {

            throw new IllegalArgumentException(
                    "Local or IP-based endpoints are not allowed");
        }

        if (!host.matches(
                "^[a-z0-9-]+(\\.[a-z0-9-]+)+$")) {
            throw new IllegalArgumentException(
                    "Invalid endpoint hostname");
        }

        String[] labels = host.split("\\.");

        for (String label : labels) {
            if (label.isEmpty()
                    || label.length() > 63
                    || label.startsWith("-")
                    || label.endsWith("-")) {
                throw new IllegalArgumentException(
                        "Invalid hostname label");
            }
        }

        if (uri.getPort() != -1
                && uri.getPort() != 443) {
            throw new IllegalArgumentException(
                    "Only HTTPS port 443 is allowed");
        }

        if (uri.getRawAuthority() == null) {
            throw new IllegalArgumentException(
                    "Endpoint authority is required");
        }
    }

    public static void validateInputSchema(String value) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Input schema is required");
        }

        if (value.length() > MAX_SCHEMA_LENGTH) {
            throw new IllegalArgumentException(
                    "Input schema is too large");
        }

        JsonNode schema;

        try {
            schema = JSON_MAPPER.readTree(value);
        } catch (Exception exception) {
            throw new IllegalArgumentException(
                    "Input schema must contain valid JSON");
        }

        if (schema == null || !schema.isObject()) {
            throw new IllegalArgumentException(
                    "Input schema must be a JSON object");
        }

        JsonNode type = schema.get("type");

        if (type == null
                || !type.isTextual()
                || !"object".equals(type.asText())) {
            throw new IllegalArgumentException(
                    "Input schema must declare type object");
        }

        JsonNode properties = schema.get("properties");

        if (properties != null && !properties.isObject()) {
            throw new IllegalArgumentException(
                    "Schema properties must be a JSON object");
        }

        JsonNode required = schema.get("required");

        if (required != null) {

            if (!required.isArray()) {
                throw new IllegalArgumentException(
                        "Schema required must be an array");
            }

            java.util.Set<String> seen = new java.util.HashSet<>();

            for (JsonNode item : required) {

                if (!item.isTextual()) {
                    throw new IllegalArgumentException(
                            "Required fields must be strings");
                }

                String field = item.asText();

                if (!seen.add(field)) {
                    throw new IllegalArgumentException(
                            "Duplicate required field");
                }

                if (properties == null
                        || !properties.has(field)) {
                    throw new IllegalArgumentException(
                            "Required field missing from properties");
                }
            }
        }
    }
}
