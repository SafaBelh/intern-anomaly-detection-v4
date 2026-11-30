package com.anomaly.detection.common.util;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class SqlSelectGuard {

    private SqlSelectGuard() {}

    private static final Pattern SQL_WORD = Pattern.compile("[A-Za-z]+");
    private static final Set<String> FORBIDDEN_KEYWORDS = Set.of(
            "insert", "update", "delete", "drop", "alter", "create", "truncate", "grant",
            "revoke", "merge", "call", "exec", "execute", "commit", "rollback", "savepoint",
            "into", "copy", "vacuum", "analyze", "lock", "attach", "pragma");

    public static String assertReadOnlySelect(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new IllegalArgumentException("La requête SQL de l'adaptateur est vide.");
        }
        String cleaned = stripComments(sql).trim();
        if (cleaned.endsWith(";")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        if (cleaned.contains(";")) {
            throw new IllegalArgumentException(
                    "Une seule instruction est autorisée (pas de « ; » séparant plusieurs requêtes).");
        }
        String lower = cleaned.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("select") && !lower.startsWith("with")) {
            throw new IllegalArgumentException("La requête doit commencer par SELECT ou WITH.");
        }
        if (containsForbiddenKeyword(cleaned)) {
            throw new IllegalArgumentException(
                    "Mot-clé interdit détecté : seules les requêtes SELECT en lecture seule sont autorisées "
                    + "(INSERT/UPDATE/DELETE/DROP/… sont bloqués).");
        }
        return cleaned;
    }

    private static String stripComments(String sql) {
        String noBlock = sql.replaceAll("(?s)/\\*.*?\\*/", " ");
        return noBlock.replaceAll("(?m)--.*$", " ");
    }

    private static boolean containsForbiddenKeyword(String sql) {
        java.util.regex.Matcher matcher = SQL_WORD.matcher(sql.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            if (FORBIDDEN_KEYWORDS.contains(matcher.group())) return true;
        }
        return false;
    }
}
