package com.anomaly.detection.budget.service.shared;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class BudgetKeys {
    public static final String GLOBAL = "GLOBAL";
    public static final String SEP = "|";
    public static final String KV = "=";

    private BudgetKeys() {
    }

    public static String join(List<String> labels, List<String> values) {
        if (values == null || values.isEmpty()) return GLOBAL;
        StringBuilder key = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (!key.isEmpty()) key.append(SEP);
            key.append(clean(labels != null && i < labels.size() ? labels.get(i) : ""));
            key.append(KV);
            key.append(clean(values.get(i)));
        }
        return key.toString();
    }

    public static List<String> values(String key) {
        if (key == null || key.isBlank() || GLOBAL.equals(key)) return List.of();
        List<String> out = new ArrayList<>();
        for (String part : key.split(Pattern.quote(SEP), -1)) {
            int eq = part.indexOf(KV);
            out.add(eq >= 0 ? part.substring(eq + KV.length()) : part);
        }
        return out;
    }

    public static String display(String key) {
        return key == null || key.isBlank() || GLOBAL.equals(key) ? "Global" : String.join(" · ", values(key));
    }

    private static String clean(String value) {
        return value != null ? value.trim() : "";
    }
}
