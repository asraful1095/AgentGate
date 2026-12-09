package com.agentgate.agentgate.gateway.guards;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Validates tool arguments against the JSON Schema subset tools declare
 * (FR5): type, properties, required, additionalProperties, enum, const,
 * minimum/maximum (and exclusive forms), minLength/maxLength, pattern,
 * items, minItems/maxItems. Unknown keywords are ignored. When
 * {@code strictObjects} is on, objects that declare properties reject
 * undeclared ones unless additionalProperties says otherwise; this blocks
 * argument smuggling such as an extra "amount_bdt" next to "amountBdt".
 */
public final class JsonSchemaValidator {

    private static final int MAX_DEPTH = 32;
    private static final Map<String, Pattern> PATTERNS = new ConcurrentHashMap<>();

    private JsonSchemaValidator() {
    }

    public static List<String> validate(Map<String, Object> schema, Object value, boolean strictObjects) {
        List<String> errors = new ArrayList<>();
        check(schema, value, "$", strictObjects, errors, 0);
        return errors;
    }

    @SuppressWarnings("unchecked")
    private static void check(Map<String, Object> schema, Object value, String path,
                              boolean strict, List<String> errors, int depth) {
        if (errors.size() >= 20) {
            return;
        }
        if (depth > MAX_DEPTH) {
            errors.add(path + ": nesting too deep");
            return;
        }
        if (schema == null || schema.isEmpty()) {
            return;
        }
        Object type = schema.get("type");
        if (type != null && !matchesType(type, value)) {
            errors.add(path + ": expected " + type + " but got " + typeName(value));
            return;
        }
        if (schema.containsKey("const") && !jsonEquals(schema.get("const"), value)) {
            errors.add(path + ": must equal " + schema.get("const"));
        }
        if (schema.get("enum") instanceof List<?> options
                && options.stream().noneMatch(option -> jsonEquals(option, value))) {
            errors.add(path + ": must be one of " + options);
        }
        if (value instanceof Number number) {
            BigDecimal n = new BigDecimal(number.toString());
            compare(schema, "minimum", n, path, errors, c -> c >= 0, ">=");
            compare(schema, "maximum", n, path, errors, c -> c <= 0, "<=");
            compare(schema, "exclusiveMinimum", n, path, errors, c -> c > 0, ">");
            compare(schema, "exclusiveMaximum", n, path, errors, c -> c < 0, "<");
        }
        if (value instanceof String text) {
            int length = text.codePointCount(0, text.length());
            if (schema.get("minLength") instanceof Number min && length < min.intValue()) {
                errors.add(path + ": shorter than " + min);
            }
            if (schema.get("maxLength") instanceof Number max && length > max.intValue()) {
                errors.add(path + ": longer than " + max);
            }
            if (schema.get("pattern") instanceof String regex) {
                Pattern pattern = compile(regex);
                if (pattern == null) {
                    errors.add(path + ": schema pattern is invalid");
                } else if (!pattern.matcher(text).find()) {
                    errors.add(path + ": does not match pattern " + regex);
                }
            }
        }
        if (value instanceof List<?> items) {
            if (schema.get("minItems") instanceof Number min && items.size() < min.intValue()) {
                errors.add(path + ": fewer than " + min + " items");
            }
            if (schema.get("maxItems") instanceof Number max && items.size() > max.intValue()) {
                errors.add(path + ": more than " + max + " items");
            }
            if (schema.get("items") instanceof Map<?, ?> itemSchema) {
                for (int i = 0; i < items.size(); i++) {
                    check((Map<String, Object>) itemSchema, items.get(i), path + "[" + i + "]",
                            strict, errors, depth + 1);
                }
            }
        }
        if (value instanceof Map<?, ?> object) {
            Map<String, Object> properties = schema.get("properties") instanceof Map<?, ?> p
                    ? (Map<String, Object>) p : Map.of();
            if (schema.get("required") instanceof List<?> required) {
                for (Object field : required) {
                    if (!object.containsKey(field) || object.get(field) == null) {
                        errors.add(path + "." + field + ": is required");
                    }
                }
            }
            Object additional = schema.get("additionalProperties");
            for (Map.Entry<?, ?> entry : object.entrySet()) {
                String key = String.valueOf(entry.getKey());
                String child = path + "." + key;
                if (properties.containsKey(key)) {
                    Object propertySchema = properties.get(key);
                    if (propertySchema instanceof Map<?, ?> ps) {
                        check((Map<String, Object>) ps, entry.getValue(), child, strict, errors, depth + 1);
                    }
                } else if (Boolean.FALSE.equals(additional)
                        || (additional == null && strict && !properties.isEmpty())) {
                    errors.add(child + ": unknown argument");
                } else if (additional instanceof Map<?, ?> as) {
                    check((Map<String, Object>) as, entry.getValue(), child, strict, errors, depth + 1);
                }
            }
        }
    }

    private interface Comparison {
        boolean ok(int comparison);
    }

    private static void compare(Map<String, Object> schema, String keyword, BigDecimal value,
                                String path, List<String> errors, Comparison test, String symbol) {
        if (schema.get(keyword) instanceof Number bound) {
            if (!test.ok(value.compareTo(new BigDecimal(bound.toString())))) {
                errors.add(path + ": must be " + symbol + " " + bound);
            }
        }
    }

    private static boolean matchesType(Object type, Object value) {
        if (type instanceof List<?> types) {
            return types.stream().anyMatch(t -> matchesType(t, value));
        }
        return switch (String.valueOf(type)) {
            case "object" -> value instanceof Map<?, ?>;
            case "array" -> value instanceof List<?>;
            case "string" -> value instanceof String;
            case "boolean" -> value instanceof Boolean;
            case "null" -> value == null;
            case "number" -> value instanceof Number;
            case "integer" -> value instanceof Number n && isInteger(n);
            default -> true;
        };
    }

    private static boolean isInteger(Number number) {
        try {
            return new BigDecimal(number.toString()).stripTrailingZeros().scale() <= 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static boolean jsonEquals(Object expected, Object actual) {
        if (expected instanceof Number a && actual instanceof Number b) {
            return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString())) == 0;
        }
        return Objects.equals(expected, actual);
    }

    private static String typeName(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Map<?, ?>) {
            return "object";
        }
        if (value instanceof List<?>) {
            return "array";
        }
        if (value instanceof Number) {
            return "number";
        }
        if (value instanceof Boolean) {
            return "boolean";
        }
        return "string";
    }

    private static Pattern compile(String regex) {
        if (regex.length() > 500) {
            return null;
        }
        return PATTERNS.computeIfAbsent(regex, r -> {
            try {
                return Pattern.compile(r);
            } catch (PatternSyntaxException exception) {
                return null;
            }
        });
    }
}
