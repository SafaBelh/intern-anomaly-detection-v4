package com.anomaly.detection.common.util;

public enum SqlDialect {
    POSTGRES, ORACLE, GENERIC;

    public static SqlDialect from(String jdbcUrl, String driverClass) {
        String s = ((jdbcUrl == null ? "" : jdbcUrl) + " " + (driverClass == null ? "" : driverClass))
                .toLowerCase(java.util.Locale.ROOT);
        if (s.contains("oracle")) return ORACLE;
        if (s.contains("postgres")) return POSTGRES;
        return GENERIC;
    }

    public String quote(String id) {
        SqlIdentifierValidator.assertSafeIdentifier(id);
        if (this == ORACLE) {

            return id;
        }
        return "\"" + id + "\"";
    }

    public String quoteRef(String ref) {
        if (ref == null || ref.isBlank()) return ref;
        String[] segments = ref.split("\\.", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) out.append('.');
            out.append(quote(segments[i]));
        }
        return out.toString();
    }

    public String tableSchemaPattern() {
        return this == POSTGRES ? "public" : null;
    }
}
