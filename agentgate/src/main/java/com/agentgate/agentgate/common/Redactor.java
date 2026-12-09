package com.agentgate.agentgate.common;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Removes personal data from arbitrary JSON-like values (FR5, FR7).
 * Patterns cover e-mail addresses, Bangladeshi mobile numbers
 * (+880 / 880 / 0 followed by 1[3-9] and eight digits) and Bangladeshi
 * national ID numbers (10, 13 or 17 digits).
 */
public final class Redactor {

    public static final String EMAIL_MASK = "[REDACTED_EMAIL]";
    public static final String PHONE_MASK = "[REDACTED_PHONE]";
    public static final String NID_MASK = "[REDACTED_NID]";

    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    private static final Pattern BD_PHONE = Pattern.compile(
            "(?<![0-9])(?:\\+?880[- ]?|0)1[3-9][0-9]{2}[- ]?[0-9]{6}(?![0-9])");

    private static final Pattern BD_NID = Pattern.compile(
            "(?<![0-9+])(?!8801[3-9][0-9]{8}(?![0-9]))(?:[0-9]{17}|[0-9]{13}|[0-9]{10})(?![0-9])");

    private Redactor() {
    }

    /** Redacts according to clearance; returns a new structure. */
    public static Object redact(Object value, Clearance clearance) {
        if (clearance == Clearance.CONFIDENTIAL) {
            return value;
        }
        return walk(value, clearance);
    }

    /** Full redaction used for audit storage regardless of clearance. */
    public static Object redactAll(Object value) {
        return walk(value, Clearance.PUBLIC);
    }

    public static String redactText(String text, Clearance clearance) {
        if (text == null || clearance == Clearance.CONFIDENTIAL) {
            return text;
        }
        String result = text;
        if (clearance == Clearance.PUBLIC) {
            result = EMAIL.matcher(result).replaceAll(EMAIL_MASK);
            result = BD_PHONE.matcher(result).replaceAll(PHONE_MASK);
        }
        result = BD_NID.matcher(result).replaceAll(NID_MASK);
        return result;
    }

    private static Object walk(Object value, Clearance clearance) {
        if (value instanceof String text) {
            return redactText(text, clearance);
        }
        if (value instanceof Number number) {
            String digits = number.toString();
            String redacted = redactText(digits, clearance);
            return redacted.equals(digits) ? number : redacted;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, item) -> copy.put(String.valueOf(key), walk(item, clearance)));
            return copy;
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            list.forEach(item -> copy.add(walk(item, clearance)));
            return copy;
        }
        return value;
    }
}
