package com.anomaly.detection.common.util;

public final class JoinConditionValidator {

    private JoinConditionValidator() {}

    public static String validateEquiJoin(String condition) {
        if (condition == null || condition.isBlank()) {
            throw new IllegalArgumentException("La condition ON de la jointure est vide.");
        }
        String trimmed = condition.trim();

        if (trimmed.contains(";") || trimmed.contains("--") || trimmed.contains("/*")
                || trimmed.contains("'") || trimmed.contains("\"")
                || trimmed.contains("(") || trimmed.contains(")")) {
            throw new IllegalArgumentException("Condition ON invalide (caractère interdit): " + condition);
        }

        String[] predicates = trimmed.split("(?i)\\bAND\\b");
        for (String predicate : predicates) {
            validateEquality(predicate.trim(), condition);
        }
        return trimmed;
    }

    private static void validateEquality(String predicate, String original) {
        int eq = predicate.indexOf('=');
        if (eq < 0 || predicate.indexOf('=', eq + 1) >= 0) {
            throw new IllegalArgumentException(
                "Condition ON invalide, attendu « table.colonne = table.colonne »: " + original);
        }
        validateColumnRef(predicate.substring(0, eq).trim(), original);
        validateColumnRef(predicate.substring(eq + 1).trim(), original);
    }

    private static void validateColumnRef(String ref, String original) {
        if (ref.isEmpty()) {
            throw new IllegalArgumentException(
                "Condition ON invalide (référence de colonne vide): " + original);
        }
        for (String segment : ref.split("\\.", -1)) {
            SqlIdentifierValidator.assertSafeIdentifier(segment.trim());
        }
    }
}
