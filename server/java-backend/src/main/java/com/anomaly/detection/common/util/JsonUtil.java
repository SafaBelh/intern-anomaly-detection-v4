package com.anomaly.detection.common.util;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.function.Consumer;

public final class JsonUtil {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonUtil() {
    }

    public static String write(Object value) {
        return write(MAPPER, value);
    }

    public static String write(ObjectMapper mapper, Object value) {
        try {
            return value != null ? mapper.writeValueAsString(value) : null;
        } catch (Exception e) {
            throw new IllegalStateException("JSON serialization failed", e);
        }
    }

    public static void writeTo(ObjectMapper mapper, Object value, Consumer<String> setter, String errorMessage) {
        try {
            if (value != null) setter.accept(mapper.writeValueAsString(value));
        } catch (Exception e) {
            throw new IllegalArgumentException(errorMessage, e);
        }
    }

    public static <T> T read(String json, TypeReference<T> type, T fallback) {
        return read(MAPPER, json, type, fallback);
    }

    public static <T> T read(ObjectMapper mapper, String json, TypeReference<T> type, T fallback) {
        if (json == null || json.isBlank()) return fallback;
        try {
            T value = mapper.readValue(json, type);
            return value != null ? value : fallback;
        } catch (Exception _) {
            return fallback;
        }
    }
}
