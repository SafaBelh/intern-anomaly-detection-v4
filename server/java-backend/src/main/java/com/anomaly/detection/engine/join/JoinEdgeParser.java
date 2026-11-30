package com.anomaly.detection.engine.join;

import com.anomaly.detection.pipeline.dto.config.JoinConfigDTO;
import com.anomaly.detection.common.util.JoinConditionValidator;

import java.util.ArrayList;
import java.util.List;

public final class JoinEdgeParser {

    private JoinEdgeParser() {}

    public static List<InMemoryJoiner.JoinEdge> parse(List<JoinConfigDTO> joins) {
        List<InMemoryJoiner.JoinEdge> edges = new ArrayList<>();
        if (joins == null) return edges;

        for (int i = 0; i < joins.size(); i++) {
            JoinConfigDTO join = joins.get(i);
            String rightAlias = join.resolveToRef();
            String condition = join.resolveCondition();
            if (rightAlias == null || condition == null) {
                throw new IllegalArgumentException("Jointure #" + (i + 1)
                    + " incomplète (table cible ou condition ON manquante).");
            }

            String validated = JoinConditionValidator.validateEquiJoin(condition);
            if (validated.matches("(?i).*\\bAND\\b.*")) {
                throw new IllegalArgumentException("Jointure #" + (i + 1)
                    + " : les jointures multi-clés (AND) ne sont pas encore supportées en mode CSV.");
            }

            int eq = validated.indexOf('=');
            ColumnRef a = ColumnRef.of(validated.substring(0, eq).trim());
            ColumnRef b = ColumnRef.of(validated.substring(eq + 1).trim());
            boolean leftJoin = join.getType() != null && join.getType().equalsIgnoreCase("LEFT");

            if (rightAlias.equalsIgnoreCase(b.alias)) {
                edges.add(new InMemoryJoiner.JoinEdge(a.alias, a.col, b.alias, b.col, leftJoin));
            } else if (rightAlias.equalsIgnoreCase(a.alias)) {
                edges.add(new InMemoryJoiner.JoinEdge(b.alias, b.col, a.alias, a.col, leftJoin));
            } else {

                edges.add(new InMemoryJoiner.JoinEdge(a.alias, a.col, b.alias, b.col, leftJoin));
            }
        }
        return edges;
    }

    private record ColumnRef(String alias, String col) {
        static ColumnRef of(String ref) {
            int dot = ref.lastIndexOf('.');
            return dot < 0 ? new ColumnRef("", ref)
                           : new ColumnRef(ref.substring(0, dot), ref.substring(dot + 1));
        }
    }
}
