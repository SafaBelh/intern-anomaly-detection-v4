package com.anomaly.detection.engine.join;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class InMemoryJoiner {

    private InMemoryJoiner() {}

    public record JoinEdge(String leftAlias, String leftCol,
                           String rightAlias, String rightCol, boolean leftJoin) {}

    public static List<Map<String, String>> join(
            String baseAlias,
            Map<String, List<Map<String, String>>> sourcesByAlias,
            List<JoinEdge> edges) {

        Objects.requireNonNull(baseAlias, "baseAlias");
        List<Map<String, String>> base = sourcesByAlias.get(baseAlias);
        if (base == null) {
            throw new IllegalArgumentException("Source de base introuvable: " + baseAlias);
        }

        Set<String> uniqueBareColumns = uniqueColumnNames(sourcesByAlias);
        List<Map<String, String>> acc = qualifiedBaseRows(baseAlias, base, uniqueBareColumns);

        for (JoinEdge edge : edges) {
            acc = applyEdge(acc, edge, sourcesByAlias, uniqueBareColumns);
        }
        return acc;
    }

    private static List<Map<String, String>> qualifiedBaseRows(String baseAlias, List<Map<String, String>> base,
            Set<String> uniqueBareColumns) {
        List<Map<String, String>> acc = new ArrayList<>(base.size());
        for (Map<String, String> row : base) {
            acc.add(qualify(baseAlias, row, uniqueBareColumns, new LinkedHashMap<>()));
        }
        return acc;
    }

    private static List<Map<String, String>> applyEdge(List<Map<String, String>> acc, JoinEdge edge,
            Map<String, List<Map<String, String>>> sourcesByAlias, Set<String> uniqueBareColumns) {
        List<Map<String, String>> right = sourcesByAlias.get(edge.rightAlias());
        if (right == null) {
            throw new IllegalArgumentException("Source de jointure introuvable: " + edge.rightAlias());
        }
        Map<String, List<Map<String, String>>> rightByKey = rowsByKey(right, edge.rightCol());
        String leftKey = edge.leftAlias() + "." + edge.leftCol();
        List<Map<String, String>> next = new ArrayList<>();
        for (Map<String, String> accRow : acc) {
            addJoinedRows(next, accRow, edge, uniqueBareColumns, rightByKey, leftKey);
        }
        return next;
    }

    private static Map<String, List<Map<String, String>>> rowsByKey(List<Map<String, String>> rows, String keyColumn) {
        Map<String, List<Map<String, String>>> byKey = new HashMap<>();
        for (Map<String, String> row : rows) {
            byKey.computeIfAbsent(row.get(keyColumn), k -> new ArrayList<>()).add(row);
        }
        return byKey;
    }

    private static void addJoinedRows(List<Map<String, String>> next, Map<String, String> accRow, JoinEdge edge,
            Set<String> uniqueBareColumns, Map<String, List<Map<String, String>>> rightByKey, String leftKey) {
        String leftVal = accRow.get(leftKey);
        List<Map<String, String>> matches = leftVal == null ? null : rightByKey.get(leftVal);
        if (matches == null || matches.isEmpty()) {
            if (edge.leftJoin()) next.add(accRow);
            return;
        }
        for (Map<String, String> r : matches) {
            Map<String, String> merged = new LinkedHashMap<>(accRow);
            qualify(edge.rightAlias(), r, uniqueBareColumns, merged);
            next.add(merged);
        }
    }

    private static Map<String, String> qualify(String alias, Map<String, String> row,
                                               Set<String> uniqueBareColumns,
                                               Map<String, String> into) {
        for (Map.Entry<String, String> e : row.entrySet()) {
            into.put(alias + "." + e.getKey(), e.getValue());
            if (uniqueBareColumns.contains(e.getKey())) {
                into.putIfAbsent(e.getKey(), e.getValue());
            }
        }
        return into;
    }

    private static Set<String> uniqueColumnNames(Map<String, List<Map<String, String>>> sourcesByAlias) {
        Map<String, Integer> counts = new HashMap<>();
        for (List<Map<String, String>> rows : sourcesByAlias.values()) {
            if (rows.isEmpty()) continue;
            for (String col : rows.get(0).keySet()) {
                counts.merge(col, 1, Integer::sum);
            }
        }
        Set<String> unique = new HashSet<>();
        counts.forEach((col, c) -> { if (c == 1) unique.add(col); });
        return unique;
    }
}
