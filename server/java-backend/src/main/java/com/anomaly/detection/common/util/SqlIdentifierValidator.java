package com.anomaly.detection.common.util;

import java.util.List;
import java.util.Set;

public final class SqlIdentifierValidator {

    private static final Set<String> SQL_KEYWORDS = Set.copyOf(List.of(
        "SELECT", "INSERT", "UPDATE", "DELETE", "DROP", "TRUNCATE",
        "ALTER", "CREATE", "EXEC", "EXECUTE", "UNION", "INTO",
        "WHERE", "FROM", "HAVING", "GROUP", "ORDER", "BY", "OR",
        "AND", "NOT", "IN", "LIKE", "BETWEEN", "IS", "NULL",
        "INNER", "OUTER", "JOIN", "LEFT", "RIGHT", "FULL",
        "ON", "AS", "CASE", "WHEN", "THEN", "ELSE", "END",
        "COUNT", "SUM", "AVG", "MIN", "MAX", "DISTINCT",
        "ALL", "ANY", "SOME", "EXISTS", "WITH", "RECURSIVE",
        "TABLE", "INDEX", "VIEW", "PROCEDURE", "FUNCTION",
        "GRANT", "REVOKE", "DENY", "MERGE", "REPLACE",
        "USE", "SET", "DECLARE", "IF", "WHILE",
        "BREAK", "CONTINUE", "WAITFOR", "CURSOR",
        "INSERTED", "DELETED", "OUTPUT", "TOP", "OFFSET",
        "FETCH", "NEXT", "ROWS", "ONLY", "ASC", "DESC"
    ));

    private static final String ALLOWED_PATTERN = "^[a-zA-Z_]\\w*$";

    private SqlIdentifierValidator() {}

    public static void assertSafeIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("SQL identifier must not be null or blank");
        }
        if (!identifier.matches(ALLOWED_PATTERN)) {
            throw new IllegalArgumentException(
                "Unsafe SQL identifier (must match " + ALLOWED_PATTERN + "): " + identifier);
        }
        if (SQL_KEYWORDS.contains(identifier.toUpperCase())) {
            throw new IllegalArgumentException(
                "SQL identifier must not be a reserved keyword: " + identifier);
        }
    }
}
