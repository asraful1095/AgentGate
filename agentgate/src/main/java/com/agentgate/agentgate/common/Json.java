package com.agentgate.agentgate.common;

import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/** Small JSON helper with one shared, thread-safe mapper. */
public final class Json {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private Json() {
    }

    public static String write(Object value) {
        return value == null ? null : MAPPER.writeValueAsString(value);
    }

    public static Object read(String json) {
        return json == null ? null : MAPPER.readValue(json, Object.class);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        Object value = MAPPER.readValue(json, Object.class);
        if (!(value instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("JSON object expected");
        }
        return (Map<String, Object>) value;
    }

    /** Size of the value when serialised as UTF-8 JSON. */
    public static int byteSize(Object value) {
        return MAPPER.writeValueAsBytes(value).length;
    }
}
