package com.anomaly.detection.engine.adapter;

import com.anomaly.detection.common.util.JoinConditionValidator;
import com.anomaly.detection.common.util.SqlIdentifierValidator;
import com.anomaly.detection.common.util.SqlSelectGuard;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.pipeline.dto.config.Condition;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.JoinConfigDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.dto.config.TableConfigDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class JdbcQueryBuilder {

    private static final String SQL_GTE_PLACEHOLDER = " >= ?";

    private static final Logger log = LoggerFactory.getLogger(JdbcQueryBuilder.class);

    record QueryParts(String sql, List<Object> params) {}

    QueryParts buildKeyQuery(PipelineConfigDTO config, List<String> sourceKeys) {
        StringBuilder sql = new StringBuilder();
        if (!appendSource(sql, config)) {
            return new QueryParts("SELECT 1 WHERE 1=0", Collections.emptyList());
        }

        List<String> whereClauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        appendTenantFilter(config, whereClauses, params);

        String keyCol = safeColumnRef(config.getSourceKeyColumn());
        List<String> placeholders = new ArrayList<>();
        for (String key : sourceKeys) {
            placeholders.add("?");
            params.add(coerceCursorKey(key));
        }
        whereClauses.add(keyCol + " IN (" + String.join(", ", placeholders) + ")");

        sql.append(" WHERE ").append(String.join(" AND ", whereClauses));
        return new QueryParts(sql.toString(), params);
    }

    QueryParts buildQuery(PipelineConfigDTO config, LocalDate since) {
        FieldMappingDTO mapping = config.getFieldMapping() != null ? config.getFieldMapping() : new FieldMappingDTO();
        StringBuilder sql = new StringBuilder();
        if (!appendSource(sql, config)) {
            log.warn("JDBC config has no tables or adapter SQL defined");
            return new QueryParts("SELECT 1 WHERE 1=0", Collections.emptyList());
        }

        List<String> whereClauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        appendConfiguredConditions(config, whereClauses, params);
        appendImportStatuses(config, whereClauses, params);
        appendImportWindow(config, mapping, whereClauses, params);

        boolean hasSourceKey = config.getSourceKeyColumn() != null && !config.getSourceKeyColumn().isBlank();
        boolean compositeCursor = hasSourceKey && mapping.getDate() != null;
        appendCursorFilter(config, mapping, since, compositeCursor, whereClauses, params);
        appendTenantFilter(config, whereClauses, params);

        if (!whereClauses.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", whereClauses));
        }

        if (compositeCursor) {
            sql.append(" ORDER BY ").append(safeColumnRef(mapping.getDate()))
                    .append(", ").append(safeColumnRef(config.getSourceKeyColumn()));
        }

        return new QueryParts(sql.toString(), params);
    }

    private void appendConfiguredConditions(PipelineConfigDTO config, List<String> whereClauses, List<Object> params) {
        if (config.getConditions() == null || config.getConditions().isEmpty()) return;
        for (Condition cond : config.getConditions()) {
            appendCondition(cond, whereClauses, params);
        }
    }

    private void appendCondition(Condition cond, List<String> whereClauses, List<Object> params) {
        String col = safeColumnRef(cond.column());
        String op = normalizedOperator(cond);
        if ("IS NULL".equals(op) || "IS NOT NULL".equals(op)) {
            whereClauses.add(col + " " + op);
        } else if ("IN".equals(op)) {
            whereClauses.add(col + " IN (" + "?" + ")");
            params.add(cond.value());
        } else {
            whereClauses.add(col + " " + op + " ?");
            params.add(cond.value());
        }
    }

    private String normalizedOperator(Condition cond) {
        if (cond.operator() == null || cond.operator().isBlank()) {
            throw new IllegalArgumentException("Operator is required for condition on column: " + cond.column());
        }
        String op = cond.operator().trim().toUpperCase();
        if (!List.of("=", "!=", "<", ">", "<=", ">=", "LIKE", "IS NULL", "IS NOT NULL", "IN").contains(op)) {
            throw new IllegalArgumentException("Invalid operator: " + op);
        }
        return op;
    }

    private void appendImportStatuses(PipelineConfigDTO config, List<String> whereClauses, List<Object> params) {
        List<String> effectiveStatuses = config.effectiveImportStatuses();
        if (config.getImportStatusColumn() == null || effectiveStatuses.isEmpty()) return;
        String statusCol = safeColumnRef(config.getImportStatusColumn());
        List<String> placeholders = new ArrayList<>();
        for (String s : effectiveStatuses) {
            placeholders.add("?");
            params.add(s);
        }
        whereClauses.add(statusCol + " IN (" + String.join(", ", placeholders) + ")");
    }

    private void appendImportWindow(PipelineConfigDTO config, FieldMappingDTO mapping,
            List<String> whereClauses, List<Object> params) {
        if (mapping.getDate() == null) return;
        String dateCol = safeColumnRef(mapping.getDate());
        if (config.getImportStartDate() != null) {
            whereClauses.add(dateCol + SQL_GTE_PLACEHOLDER);
            params.add(isoDate(config.getImportStartDate()));
        }
        if (config.getImportEndDate() != null) {
            whereClauses.add(dateCol + " <= ?");
            params.add(isoDate(config.getImportEndDate()));
        }
    }

    private void appendCursorFilter(PipelineConfigDTO config, FieldMappingDTO mapping, LocalDate since,
            boolean compositeCursor, List<String> whereClauses, List<Object> params) {
        if (since == null || mapping.getDate() == null) return;
        String dateCol = safeColumnRef(mapping.getDate());
        if (compositeCursor) {
            appendCompositeCursor(config, since, dateCol, whereClauses, params);
        } else {
            whereClauses.add(dateCol + SQL_GTE_PLACEHOLDER);
            params.add(isoDate(since));
        }
    }

    // Bind date bounds as ISO 'yyyy-mm-dd' strings, not java.sql.Date. ERP date columns are very
    // often text (e.g. facdat 'yyyy-mm-dd'); a Date bind makes Oracle try an NLS string→date
    // conversion on the text column and fail with ORA-01861. ISO string bounds compare
    // lexicographically (correct for yyyy-mm-dd) on both Postgres and Oracle.
    private static String isoDate(LocalDate date) {
        return date.toString();
    }

    private void appendCompositeCursor(PipelineConfigDTO config, LocalDate since, String dateCol,
            List<String> whereClauses, List<Object> params) {
        if (config.getCursorKey() != null && !config.getCursorKey().isBlank()) {
            String keyCol = safeColumnRef(config.getSourceKeyColumn());
            whereClauses.add("(" + dateCol + " > ? OR (" + dateCol + " = ? AND " + keyCol + " > ?))");
            params.add(isoDate(since));
            params.add(isoDate(since));
            params.add(coerceCursorKey(config.getCursorKey()));
        } else {
            whereClauses.add(dateCol + SQL_GTE_PLACEHOLDER);
            params.add(isoDate(since));
        }
    }

    private void appendTenantFilter(PipelineConfigDTO config, List<String> whereClauses, List<Object> params) {
        if (config.getTenantIdColumn() == null || config.getTenantIdColumn().isBlank()
                || TenantContext.getExternalId() == null) return;
        whereClauses.add(safeColumnRef(config.getTenantIdColumn()) + " = ?");
        params.add(TenantContext.getExternalId());
    }

    private boolean appendSource(StringBuilder sql, PipelineConfigDTO config) {
        String adapterSql = config.getAdapterSql();
        if (adapterSql != null && !adapterSql.isBlank()) {
            String clean = SqlSelectGuard.assertReadOnlySelect(adapterSql);
            sql.append("SELECT * FROM (").append(clean).append(") src");
            return true;
        }
        return appendSelectFromJoins(sql, config);
    }

    private boolean appendSelectFromJoins(StringBuilder sql, PipelineConfigDTO config) {
        List<String> selectCols = selectColumns(config);
        if (selectCols.isEmpty()) {
            selectCols.add("*");
        }
        sql.append("SELECT ").append(String.join(", ", selectCols));
        if (config.getTables() == null || config.getTables().isEmpty()) {
            return false;
        }

        appendFromTable(sql, config.getTables().get(0));
        appendJoins(sql, config.getJoins(), tableByAlias(config.getTables()));
        return true;
    }

    private List<String> selectColumns(PipelineConfigDTO config) {
        List<String> selectCols = new ArrayList<>();
        for (JdbcSelectPlan.SelectColumn column : JdbcSelectPlan.from(config)) {
            assertSafeIdentifier(column.alias());
            selectCols.add(safeColumnRef(column.sourceRef()) + " AS \"" + column.alias() + "\"");
        }
        return selectCols;
    }

    private void appendFromTable(StringBuilder sql, TableConfigDTO fromTable) {
        assertSafeIdentifier(fromTable.getName());
        sql.append(" FROM ").append(fromTable.getName());
        if (fromTable.getAlias() != null && !fromTable.getAlias().isBlank()) {
            assertSafeIdentifier(fromTable.getAlias());
            sql.append(" ").append(fromTable.getAlias());
        }
    }

    private Map<String, TableConfigDTO> tableByAlias(List<TableConfigDTO> tables) {
        Map<String, TableConfigDTO> tableByAlias = new LinkedHashMap<>();
        for (TableConfigDTO t : tables) {
            if (t.getAlias() != null) tableByAlias.put(t.getAlias(), t);
            if (t.getName() != null) tableByAlias.putIfAbsent(t.getName().toLowerCase(), t);
        }
        return tableByAlias;
    }

    private void appendJoins(StringBuilder sql, List<JoinConfigDTO> joins, Map<String, TableConfigDTO> tableByAlias) {
        if (joins == null) return;
        for (int ji = 0; ji < joins.size(); ji++) {
            appendJoin(sql, joins.get(ji), ji, tableByAlias);
        }
    }

    private void appendJoin(StringBuilder sql, JoinConfigDTO join, int index, Map<String, TableConfigDTO> tableByAlias) {
        String toRef = join.resolveToRef();
        String condition = join.resolveCondition();
        if (toRef == null || condition == null) {
            throw new IllegalArgumentException(incompleteJoinMessage(index, toRef, condition));
        }
        TableConfigDTO joinedTable = joinedTable(toRef, tableByAlias);
        assertSafeIdentifier(joinedTable.getName());
        assertSafeIdentifier(joinedTable.getAlias());
        sql.append(" ").append(joinType(join)).append(" JOIN ")
                .append(joinedTable.getName()).append(" ").append(joinedTable.getAlias())
                .append(" ON ").append(JoinConditionValidator.validateEquiJoin(condition));
    }

    private String incompleteJoinMessage(int index, String toRef, String condition) {
        return "Jointure #" + (index + 1) + " incomplète : "
                + (toRef == null ? "table cible manquante" : "table « " + toRef + " »")
                + (condition == null ? ", condition ON manquante" : ", ON « " + condition + " »")
                + " (attendu table + condition ON)";
    }

    private TableConfigDTO joinedTable(String toRef, Map<String, TableConfigDTO> tableByAlias) {
        TableConfigDTO joinedTable = tableByAlias.get(toRef);
        if (joinedTable == null) joinedTable = tableByAlias.get(toRef.toLowerCase());
        if (joinedTable != null) return joinedTable;
        assertSafeIdentifier(toRef);
        joinedTable = new TableConfigDTO();
        joinedTable.setName(toRef);
        joinedTable.setAlias(toRef.toLowerCase());
        tableByAlias.put(toRef.toLowerCase(), joinedTable);
        return joinedTable;
    }

    private String joinType(JoinConfigDTO join) {
        return join.getType() != null && !join.getType().isBlank() ? join.getType().toUpperCase() : "INNER";
    }

    private void assertSafeIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) return;
        SqlIdentifierValidator.assertSafeIdentifier(identifier);
    }

    private static Object coerceCursorKey(String cursorKey) {
        if (cursorKey == null) return null;
        String t = cursorKey.trim();
        if (t.isEmpty()) return cursorKey;
        try { return Long.valueOf(t); } catch (NumberFormatException _) { /* not this numeric type; fall through to the next candidate */ }
        try { return new java.math.BigDecimal(t); } catch (NumberFormatException _) { /* not this numeric type; fall through to the next candidate */ }
        return cursorKey;
    }

    private String safeColumnRef(String ref) {
        if (ref == null || ref.isBlank()) return ref;
        String[] segments = ref.split("\\.", -1);
        for (String segment : segments) {
            if (segment.isBlank())
                throw new IllegalArgumentException("Référence de colonne invalide: " + ref);
            SqlIdentifierValidator.assertSafeIdentifier(segment);
        }
        return String.join(".", segments);
    }
}
