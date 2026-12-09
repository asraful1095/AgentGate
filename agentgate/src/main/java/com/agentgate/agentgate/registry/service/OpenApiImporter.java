package com.agentgate.agentgate.registry.service;

import com.agentgate.agentgate.registry.dto.OpenApiImportRequest;
import com.agentgate.agentgate.registry.dto.OpenApiImportResult;
import com.agentgate.agentgate.registry.dto.RegisterToolRequest;
import com.agentgate.agentgate.registry.exception.DuplicateToolException;
import com.agentgate.agentgate.registry.model.RiskLevel;
import com.agentgate.agentgate.registry.model.ToolDefinition;
import com.agentgate.agentgate.registry.model.ToolDefinition.ToolType;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Adapter from OpenAPI 3 operations to registry tools (FR1, QA5).
 * Each operation becomes one tool; path and query parameters plus the JSON
 * request body become one flat input schema with additionalProperties=false.
 * Vendor extensions {@code x-agentgate-risk} and {@code x-agentgate-team}
 * on an operation set its risk level and owning team.
 */
@Service
public class OpenApiImporter {

    private static final List<String> METHODS =
            List.of("get", "post", "put", "patch", "delete");
    private static final int MAX_REF_DEPTH = 8;

    private final ToolRegistryService registry;
    private final JsonMapper json = JsonMapper.builder().build();
    private final YAMLMapper yaml = YAMLMapper.builder().build();

    public OpenApiImporter(ToolRegistryService registry) {
        this.registry = registry;
    }

    public OpenApiImportResult importSpec(OpenApiImportRequest request) {
        Map<String, Object> spec = parse(request.spec());
        Object version = spec.get("openapi");
        if (version == null || !version.toString().startsWith("3")) {
            throw new IllegalArgumentException("Only OpenAPI 3.x documents are supported");
        }
        String baseUrl = baseUrl(spec, request.baseUrl());
        String defaultTeam = defaultTeam(spec, request.owningTeam());
        String prefix = request.namePrefix() == null ? "" : request.namePrefix();

        List<ToolDefinition> imported = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        Map<String, Object> paths = map(spec.get("paths"));
        for (Map.Entry<String, Object> pathEntry : paths.entrySet()) {
            String path = pathEntry.getKey();
            Map<String, Object> pathItem = map(pathEntry.getValue());
            for (String method : METHODS) {
                if (!pathItem.containsKey(method)) {
                    continue;
                }
                Map<String, Object> operation = map(pathItem.get(method));
                String name = toolName(prefix, operation, method, path);
                try {
                    RegisterToolRequest tool = toRequest(
                            spec, path, method, pathItem, operation,
                            name, baseUrl, defaultTeam);
                    imported.add(registry.register(tool));
                } catch (DuplicateToolException exception) {
                    skipped.add(name + ": already registered");
                } catch (IllegalArgumentException exception) {
                    skipped.add(name + ": " + exception.getMessage());
                }
            }
        }
        return new OpenApiImportResult(imported, skipped);
    }

    private RegisterToolRequest toRequest(
            Map<String, Object> spec,
            String path,
            String method,
            Map<String, Object> pathItem,
            Map<String, Object> operation,
            String name,
            String baseUrl,
            String defaultTeam) {
        String httpMethod = method.toUpperCase(Locale.ROOT);
        String schema = json.writeValueAsString(
                inputSchema(spec, pathItem, operation));
        String description = description(operation, httpMethod, path);
        RiskLevel risk = risk(operation, httpMethod);
        Object teamExtension = operation.get("x-agentgate-team");
        String team = teamExtension == null ? defaultTeam : teamExtension.toString();
        return new RegisterToolRequest(
                name,
                description,
                baseUrl + path,
                schema,
                risk,
                team,
                ToolType.REST,
                httpMethod,
                !"GET".equals(httpMethod),
                null,
                null);
    }

    Map<String, Object> inputSchema(
            Map<String, Object> spec,
            Map<String, Object> pathItem,
            Map<String, Object> operation) {
        Map<String, Object> properties = new LinkedHashMap<>();
        Set<String> required = new LinkedHashSet<>();

        List<Object> parameters = new ArrayList<>();
        parameters.addAll(list(pathItem.get("parameters")));
        parameters.addAll(list(operation.get("parameters")));
        for (Object raw : parameters) {
            Map<String, Object> parameter = map(resolve(spec, raw, 0));
            String in = String.valueOf(parameter.get("in"));
            if (!"path".equals(in) && !"query".equals(in)) {
                continue;
            }
            String name = String.valueOf(parameter.get("name"));
            Map<String, Object> schema = new LinkedHashMap<>(
                    map(resolve(spec, parameter.getOrDefault(
                            "schema", Map.of("type", "string")), 0)));
            if (parameter.get("description") != null) {
                schema.putIfAbsent("description", parameter.get("description"));
            }
            properties.put(name, schema);
            if ("path".equals(in) || Boolean.TRUE.equals(parameter.get("required"))) {
                required.add(name);
            }
        }

        Map<String, Object> body = map(operation.get("requestBody"));
        Map<String, Object> content = map(map(resolve(spec, body, 0)).get("content"));
        Map<String, Object> jsonBody = map(content.get("application/json"));
        if (jsonBody.containsKey("schema")) {
            Map<String, Object> bodySchema = map(resolve(spec, jsonBody.get("schema"), 0));
            Map<String, Object> bodyProperties = map(bodySchema.get("properties"));
            if ("object".equals(bodySchema.get("type")) || !bodyProperties.isEmpty()) {
                properties.putAll(bodyProperties);
                for (Object field : list(bodySchema.get("required"))) {
                    required.add(String.valueOf(field));
                }
            } else {
                properties.put("body", bodySchema);
                if (Boolean.TRUE.equals(map(resolve(spec, body, 0)).get("required"))) {
                    required.add("body");
                }
            }
        }

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", List.copyOf(required));
        }
        schema.put("additionalProperties", false);
        return schema;
    }

    private Object resolve(Map<String, Object> spec, Object node, int depth) {
        if (depth > MAX_REF_DEPTH) {
            throw new IllegalArgumentException("$ref nesting too deep");
        }
        if (node instanceof Map<?, ?> raw) {
            Map<String, Object> value = map(raw);
            Object ref = value.get("$ref");
            if (ref instanceof String pointer) {
                return resolve(spec, pointer(spec, pointer), depth + 1);
            }
            Map<String, Object> copy = new LinkedHashMap<>();
            value.forEach((key, item) -> copy.put(key, resolve(spec, item, depth + 1)));
            return copy;
        }
        if (node instanceof List<?> items) {
            List<Object> copy = new ArrayList<>();
            items.forEach(item -> copy.add(resolve(spec, item, depth + 1)));
            return copy;
        }
        return node;
    }

    private Object pointer(Map<String, Object> spec, String pointer) {
        if (!pointer.startsWith("#/")) {
            throw new IllegalArgumentException("Only local $ref values are supported");
        }
        Object current = spec;
        for (String part : pointer.substring(2).split("/")) {
            String key = part.replace("~1", "/").replace("~0", "~");
            current = map(current).get(key);
            if (current == null) {
                throw new IllegalArgumentException("Unresolvable $ref " + pointer);
            }
        }
        return current;
    }

    private Map<String, Object> parse(String text) {
        String trimmed = text.strip();
        try {
            Object value = trimmed.startsWith("{")
                    ? json.readValue(trimmed, Map.class)
                    : yaml.readValue(trimmed, Map.class);
            return map(value);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Spec is not valid JSON or YAML");
        }
    }

    private static String baseUrl(Map<String, Object> spec, String override) {
        String url = override;
        if (url == null || url.isBlank()) {
            List<Object> servers = list(spec.get("servers"));
            if (!servers.isEmpty()) {
                Object value = map(servers.get(0)).get("url");
                url = value == null ? null : value.toString();
            }
        }
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            throw new IllegalArgumentException(
                    "An absolute baseUrl is required (servers[0].url or baseUrl)");
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String defaultTeam(Map<String, Object> spec, String requested) {
        if (requested != null && !requested.isBlank()) {
            return requested;
        }
        Object title = map(spec.get("info")).get("title");
        return title == null ? "unassigned" : truncate(title.toString(), 120);
    }

    static String toolName(String prefix, Map<String, Object> operation, String method, String path) {
        Object operationId = operation.get("operationId");
        String raw = operationId != null
                ? operationId.toString()
                : method + "_" + path;
        String snake = raw
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (snake.isEmpty() || !Character.isLetter(snake.charAt(0))) {
            snake = "op_" + snake;
        }
        String name = prefix.isEmpty() ? snake : prefix + "_" + snake;
        return truncate(name, 120);
    }

    private static String description(Map<String, Object> operation, String method, String path) {
        Object summary = operation.get("summary");
        Object description = operation.get("description");
        String text = summary != null ? summary.toString()
                : description != null ? description.toString()
                : method + " " + path;
        return truncate(text, 500);
    }

    private static RiskLevel risk(Map<String, Object> operation, String method) {
        Object extension = operation.get("x-agentgate-risk");
        if (extension != null) {
            return RiskLevel.valueOf(extension.toString().toUpperCase(Locale.ROOT));
        }
        return switch (method) {
            case "GET" -> RiskLevel.LOW;
            case "DELETE" -> RiskLevel.HIGH;
            default -> RiskLevel.MEDIUM;
        };
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object value) {
        return value instanceof List<?> list ? (List<Object>) list : List.of();
    }
}
