package com.anomaly.detection.engine.adapter;

import com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class JdbcSelectPlan {

    record SelectColumn(String sourceRef, String alias) {}

    private JdbcSelectPlan() {
    }

    static List<SelectColumn> from(PipelineConfigDTO config) {
        FieldMappingDTO mapping = config.getFieldMapping() != null ? config.getFieldMapping() : new FieldMappingDTO();
        Map<String, SelectColumn> columnsByAlias = new LinkedHashMap<>();

        add(columnsByAlias, mapping.getAmount(), "amount");
        add(columnsByAlias, mapping.getDate(), "document_date");
        add(columnsByAlias, firstNonBlank(config.getImportStatusColumn(), mapping.getStatus()), "source_status");

        addConfiguredColumns(columnsByAlias, config.getGroupByCols());
        addConfiguredColumns(columnsByAlias, config.getGroupCols());
        addBudgetAxisColumns(columnsByAlias, config);

        if (config.getExtraFields() != null) {
            for (ExtraFieldDTO extra : config.getExtraFields()) {
                if (extra == null) continue;
                add(columnsByAlias, extra.getColumn(), extra.getAlias());
            }
        }

        add(columnsByAlias, config.getSourceKeyColumn(), "source_key");
        return new ArrayList<>(columnsByAlias.values());
    }

    private static void addBudgetAxisColumns(Map<String, SelectColumn> columnsByAlias, PipelineConfigDTO config) {
        Map<String, String> mapped = config.getBudgetAxisColumns();
        if (mapped != null && !mapped.isEmpty()) {
            for (String column : mapped.values()) {
                add(columnsByAlias, column, aliasFor(column));
            }
        } else {
            addConfiguredColumns(columnsByAlias, config.getBudgetAxisCols());
        }
    }

    private static void addConfiguredColumns(Map<String, SelectColumn> columnsByAlias, List<String> refs) {
        if (refs == null) return;
        for (String ref : refs) {
            add(columnsByAlias, ref, aliasFor(ref));
        }
    }

    private static void add(Map<String, SelectColumn> columnsByAlias, String sourceRef, String alias) {
        if (sourceRef == null || sourceRef.isBlank() || alias == null || alias.isBlank()) return;
        columnsByAlias.putIfAbsent(alias, new SelectColumn(sourceRef, alias));
    }

    private static String aliasFor(String ref) {
        if (ref == null || ref.isBlank()) return ref;
        return ref.contains(".") ? ref.substring(ref.lastIndexOf('.') + 1) : ref;
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) return first;
        return second;
    }
}
