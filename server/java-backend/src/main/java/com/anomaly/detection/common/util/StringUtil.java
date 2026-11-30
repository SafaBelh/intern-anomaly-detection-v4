package com.anomaly.detection.common.util;

import java.util.Map;

public final class StringUtil {
    private StringUtil() {
    }

    public static String trimOrNull(String value) {
        return value != null ? value.trim() : null;
    }

    public static String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    public static void putIfPresent(Map<String, String> map, String key, String value) {
        if (key != null && value != null && !value.isBlank()) map.put(key, value.trim());
    }
}
