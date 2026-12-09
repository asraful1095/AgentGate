package com.agentgate.agentgate.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class ArgumentFingerprint {

    private ArgumentFingerprint() {}

    public static String sha256(Map<String, Object> arguments) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, arguments == null ? Map.of() : arguments);

        try {
            byte[] digest = MessageDigest
                    .getInstance("SHA-256")
                    .digest(
                        canonical.toString()
                            .getBytes(StandardCharsets.UTF_8)
                    );

            return HexFormat.of().formatHex(digest);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 unavailable", exception
            );
        }
    }

    private static void append(StringBuilder out, Object value) {
        if (value == null) {
            out.append("null");
            return;
        }

        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> sorted = new TreeMap<>();

            for (var entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw new IllegalArgumentException(
                            "JSON object keys must be strings"
                    );
                }
                sorted.put(key, entry.getValue());
            }

            out.append('{');
            boolean first = true;

            for (var entry : sorted.entrySet()) {
                if (!first) out.append(',');
                first = false;

                quoted(out, entry.getKey());
                out.append(':');
                append(out, entry.getValue());
            }

            out.append('}');
            return;
        }

        if (value instanceof List<?> list) {
            out.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) out.append(',');
                append(out, list.get(i));
            }
            out.append(']');
            return;
        }

        if (value instanceof String text) {
            quoted(out, text);
            return;
        }

        if (value instanceof Boolean) {
            out.append(value);
            return;
        }

        if (value instanceof Number number) {
            if (number instanceof Double d && !Double.isFinite(d)
                    || number instanceof Float f && !Float.isFinite(f)) {
                throw new IllegalArgumentException(
                        "Non-finite numbers are not supported"
                );
            }
            out.append(number);
            return;
        }

        throw new IllegalArgumentException(
                "Unsupported argument value type"
        );
    }

    private static void quoted(StringBuilder out, String value) {
        out.append('"');

        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);

            switch (ch) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        out.append("\\u");
                        for (int shift = 12; shift >= 0; shift -= 4) {
                            out.append(Character.forDigit(
                                    (ch >> shift) & 0xF, 16
                            ));
                        }
                    } else {
                        out.append(ch);
                    }
                }
            }
        }

        out.append('"');
    }
}
