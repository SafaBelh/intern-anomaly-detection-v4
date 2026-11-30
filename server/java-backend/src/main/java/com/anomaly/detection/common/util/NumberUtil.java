package com.anomaly.detection.common.util;

public final class NumberUtil {
    private NumberUtil() {
    }

    public static Double parseFlexibleAmount(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            String cleaned = removeCurrencyAndSpacing(raw).trim();
            if (cleaned.isEmpty()) return null;

            int lastDot = cleaned.lastIndexOf('.');
            int lastComma = cleaned.lastIndexOf(',');

            if (lastDot > lastComma) {
                cleaned = cleaned.replace(",", "");
            } else if (lastComma > lastDot) {
                cleaned = cleaned.replace(".", "");
                cleaned = cleaned.replace(",", ".");
            } else if (lastComma != -1) {
                String afterComma = cleaned.substring(lastComma + 1);
                if (afterComma.length() == 3 && cleaned.chars().filter(c -> c == ',').count() <= 1) {
                    cleaned = cleaned.replace(",", "");
                } else {
                    cleaned = cleaned.replace(",", ".");
                }
            }

            double value = Double.parseDouble(cleaned);
            return value < 0 ? null : value;
        } catch (NumberFormatException _) {
            return null;
        }
    }

    private static String removeCurrencyAndSpacing(String raw) {
        StringBuilder cleaned = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (!isCurrencyOrSpacing(ch)) {
                cleaned.append(ch);
            }
        }
        return cleaned.toString();
    }

    private static boolean isCurrencyOrSpacing(char ch) {
        return Character.isWhitespace(ch)
                || ch == '\u20AC'
                || ch == '$'
                || ch == '\u00A3'
                || ch == '\u00A5'
                || ch == '\u00A0'
                || ch == '\u202F'
                || ch == '\u2009'
                || ch == '\uFEFF';
    }

    public static double round(double value, double factor) {
        return Math.round(value * factor) / factor;
    }

    public static double round2(double value) {
        return round(value, 100.0);
    }

    public static Double round2(Double value) {
        return value == null ? null : round2(value.doubleValue());
    }
}
