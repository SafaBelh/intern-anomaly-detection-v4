package com.anomaly.detection.engine.record;

import com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.budget.service.shared.BudgetKeys;
import com.anomaly.detection.common.util.StringUtil;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Component
public class TypedRecordSupport {

    private static final String GROUP_KEY_PAIR_SEP = "|";
    private static final String GROUP_KEY_KV = "=";

    private final ObjectMapper objectMapper;

    public TypedRecordSupport(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Map<String, String> caseInsensitiveView(Map<String, String> raw) {
        Map<String, String> view = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, String> e : raw.entrySet()) {
            if (e.getKey() != null) view.put(e.getKey(), e.getValue());
        }
        return view;
    }

    public boolean isOrderRecord(PipelineConfigDTO config) {
        if (config == null) return false;
        if (config.getKind() == PipelineKind.COMMANDE) return true;
        return config.getRecordType() != null && "COMMANDE".equalsIgnoreCase(config.getRecordType().trim());
    }

    public String buildConfiguredGroupKey(Map<String, String> row, PipelineConfigDTO config) {
        List<String> groupCols = configuredGroupCols(config);
        if (groupCols.isEmpty()) return null;
        StringBuilder key = new StringBuilder();
        boolean any = false;
        for (String col : groupCols) {
            String value = resolveGroupValue(row, col);
            if (value != null && !value.isBlank()) any = true;
            if (!key.isEmpty()) key.append(GROUP_KEY_PAIR_SEP);
            key.append(friendlyAxisLabel(config, col)).append(GROUP_KEY_KV).append(value != null ? value : "");
        }
        return any ? key.toString() : null;
    }

    // Public display label for a grouping/dimension column — used to describe the score-check
    // input fields to an external ERP (widget schema).
    public String axisLabel(PipelineConfigDTO config, String col) {
        return friendlyAxisLabel(config, col);
    }

    private String friendlyAxisLabel(PipelineConfigDTO config, String col) {
        if (config != null && config.getExtraFields() != null && col != null) {
            for (ExtraFieldDTO extra : config.getExtraFields()) {
                if (extra == null) continue;
                if (col.equalsIgnoreCase(extra.getColumn())
                        && extra.getAlias() != null && !extra.getAlias().isBlank()) {
                    return extra.getAlias();
                }
            }
        }
        return labelOf(col);
    }

    public String buildConfiguredGroupLabel(Map<String, String> row, PipelineConfigDTO config) {
        List<String> groupCols = configuredGroupCols(config);
        if (groupCols.isEmpty()) return null;
        List<String> values = new ArrayList<>();
        for (String col : groupCols) {
            String value = resolveGroupValue(row, col);
            if (value != null && !value.isBlank()) values.add(value);
        }
        return values.isEmpty() ? null : String.join(" · ", values);
    }

    public String buildBudgetAxisKey(Map<String, String> row, PipelineConfigDTO config) {
        List<String> axisKeys = configuredBudgetAxisCols(config);
        if (axisKeys.isEmpty()) return null;
        Map<String, String> columns = config != null && config.getBudgetAxisColumns() != null
                ? config.getBudgetAxisColumns() : Map.of();
        List<String> labels = new ArrayList<>();
        List<String> values = new ArrayList<>();
        for (String axisKey : axisKeys) {
            String column = resolveBudgetAxisColumn(config, columns, axisKey);
            String value = resolveGroupValue(row, column);
            if (value == null || value.isBlank()) value = resolveGroupValue(row, axisKey);
            labels.add(labelOf(axisKey));
            values.add(value != null ? value.trim() : "");
        }
        boolean any = values.stream().anyMatch(v -> v != null && !v.isBlank());
        return any ? BudgetKeys.join(labels, values) : null;
    }

    private String resolveBudgetAxisColumn(PipelineConfigDTO config, Map<String, String> columns, String axisKey) {
        String mapped = columns.get(axisKey);
        if (mapped != null && !mapped.isBlank()) return mapped;
        if (config != null && config.getExtraFields() != null && axisKey != null) {
            for (ExtraFieldDTO extra : config.getExtraFields()) {
                if (extra == null) continue;
                if (axisKey.equalsIgnoreCase(extra.getAlias())
                        && extra.getColumn() != null && !extra.getColumn().isBlank()) {
                    return extra.getColumn();
                }
            }
        }
        return axisKey;
    }

    public Map<String, String> orderExtraFields(Map<String, String> row, PipelineConfigDTO config) {
        Map<String, String> extraFields = new LinkedHashMap<>();

        for (String col : configuredGroupCols(config)) {
            putGroupValue(extraFields, row, col);
        }

        if (config.getExtraFields() != null) {
            for (ExtraFieldDTO extra : config.getExtraFields()) {
                if (extra == null) continue;
                putIfPresent(extraFields, extra.getAlias(), resolve(row, extra.getAlias(), extra.getColumn()));
            }
        }
        return extraFields;
    }

    public List<String> configuredGroupCols(PipelineConfigDTO config) {
        if (config == null) return List.of();
        if (config.getGroupByCols() != null && !config.getGroupByCols().isEmpty()) return config.getGroupByCols();
        if (config.getGroupCols() != null && !config.getGroupCols().isEmpty()) return config.getGroupCols();
        return List.of();
    }

    public List<String> configuredBudgetAxisCols(PipelineConfigDTO config) {
        if (config == null) return List.of();
        if (config.getBudgetAxisCols() != null && !config.getBudgetAxisCols().isEmpty()) {
            return config.getBudgetAxisCols();
        }
        return List.of();
    }

    public Map<String, String> groupExtras(String extraData, List<String> groupCols) {
        Map<String, String> data = parseExtraData(extraData);
        Map<String, String> extras = new LinkedHashMap<>();
        if (groupCols == null || groupCols.isEmpty() || data == null || data.isEmpty()) return extras;
        Map<String, String> lookup = caseInsensitiveView(data);
        for (String col : groupCols) {
            if (col == null) continue;
            String value = resolveExtraValue(lookup, col);
            if (value != null && !value.isBlank()) extras.put(col, value);
        }
        return extras;
    }

    public String resolveGroupValue(Map<String, String> row, String col) {
        if (col == null || col.isBlank()) return null;
        String value = trimOrNull(row.get(col));
        if ((value == null || value.isBlank()) && col.contains(".")) {
            value = trimOrNull(row.get(col.substring(col.lastIndexOf('.') + 1)));
        }
        return value;
    }

    public String resolve(Map<String, String> row, String canonicalAlias, String mappedRef) {
        String v = canonicalAlias != null ? trimOrNull(row.get(canonicalAlias)) : null;
        if ((v == null || v.isBlank()) && mappedRef != null && !mappedRef.isBlank()) {
            v = trimOrNull(row.get(mappedRef));
            if ((v == null || v.isBlank()) && mappedRef.contains(".")) {
                v = trimOrNull(row.get(mappedRef.substring(mappedRef.lastIndexOf('.') + 1)));
            }
        }
        return v;
    }

    public void putIfPresent(Map<String, String> map, String key, String value) {
        StringUtil.putIfPresent(map, key, value);
    }

    public String firstNonBlank(String... values) {
        return StringUtil.firstNonBlank(values);
    }

    public Map<String, String> parseExtraData(String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            Map<String, String> parsed = objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
            return new LinkedHashMap<>(parsed);
        } catch (Exception _) {
            return new LinkedHashMap<>();
        }
    }

    public String writeJson(Object value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (Exception _) { return "{}"; }
    }

    public String trimOrNull(String val) {
        return StringUtil.trimOrNull(val);
    }

    private String labelOf(String col) {
        if (col == null) return "";
        String c = col.contains(".") ? col.substring(col.lastIndexOf('.') + 1) : col;
        return c.trim();
    }

    private void putGroupValue(Map<String, String> extraFields, Map<String, String> row, String col) {
        String value = resolveGroupValue(row, col);
        putIfPresent(extraFields, col, value);
        if (col != null && col.contains(".")) {
            putIfPresent(extraFields, col.substring(col.lastIndexOf('.') + 1), value);
        }
    }

    private String resolveExtraValue(Map<String, String> data, String col) {
        String value = trimOrNull(data.get(col));
        if ((value == null || value.isBlank()) && col.contains(".")) {
            value = trimOrNull(data.get(col.substring(col.lastIndexOf('.') + 1)));
        }
        return value;
    }
}
