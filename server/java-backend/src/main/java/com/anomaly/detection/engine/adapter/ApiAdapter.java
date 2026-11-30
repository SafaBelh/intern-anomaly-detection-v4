package com.anomaly.detection.engine.adapter;

import com.anomaly.detection.pipeline.dto.config.ExtraFieldDTO;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

import static com.anomaly.detection.common.util.StringUtil.firstNonBlank;
import static com.anomaly.detection.common.util.StringUtil.putIfPresent;

@Component
public class ApiAdapter implements DataSourceAdapter {

    private static final Logger log = LoggerFactory.getLogger(ApiAdapter.class);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final H2SqlWorkspace h2SqlWorkspace;

    public ApiAdapter(ObjectMapper objectMapper, H2SqlWorkspace h2SqlWorkspace) {
        this.objectMapper = objectMapper;
        this.h2SqlWorkspace = h2SqlWorkspace;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .build();
    }

    private static final class PageRows {
        List<Map<String, String>> rows = Collections.emptyList();
        boolean stop;
    }

    @Override
    public List<Map<String, String>> fetch(Pipeline pipeline, PipelineConfigDTO config, java.time.LocalDate since) {
        log.debug("API adapter fetching from {} for pipeline {}", config.getApiEndpoint(), pipeline.getId());
        if (hasAdapterSql(config)) {
            List<Map<String, String>> raw = callEndpoint(config, Integer.MAX_VALUE, since, true);
            return h2SqlWorkspace.run(Map.of(apiTableName(config), raw), config.getAdapterSql());
        }
        return callEndpoint(config, Integer.MAX_VALUE, since);
    }

    private boolean hasAdapterSql(PipelineConfigDTO config) {
        return config.getAdapterSql() != null && !config.getAdapterSql().isBlank();
    }

    private String apiTableName(PipelineConfigDTO config) {
        if (config.getTables() != null && !config.getTables().isEmpty()) {
            var t = config.getTables().get(0);
            String n = (t.getName() != null && !t.getName().isBlank()) ? t.getName() : t.getAlias();
            if (n != null && !n.isBlank()) return n;
        }
        return "data";
    }

    @Override
    public PreviewResult preview(PipelineConfigDTO config) {
        List<Map<String, String>> rows = callEndpoint(config, 5, null);
        List<String> columns = rows.isEmpty() ? Collections.emptyList()
                : new ArrayList<>(rows.get(0).keySet());
        return new PreviewResult(columns, rows.stream().limit(5).toList());
    }

    private List<Map<String, String>> callEndpoint(PipelineConfigDTO config, int maxRows, java.time.LocalDate since) {
        return callEndpoint(config, maxRows, since, false);
    }

    private List<Map<String, String>> callEndpoint(PipelineConfigDTO config, int maxRows,
            java.time.LocalDate since, boolean raw) {
        try {
            List<Map<String, String>> allRows = new ArrayList<>();
            for (int page = 1; ; page++) {
                PageRows pageRows = fetchPage(config, maxRows - allRows.size(), since, raw, page);
                allRows.addAll(pageRows.rows);
                if (pageRows.stop || allRows.size() >= maxRows || pageRows.rows.isEmpty()) break;
            }
            return allRows;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            log.error("API adapter failed for {}: {}", config.getApiEndpoint(), e.getMessage());
            return Collections.emptyList();
        }
    }

    private PageRows fetchPage(PipelineConfigDTO config, int remainingRows,
            java.time.LocalDate since, boolean raw, int page) throws Exception {
        PageRows result = new PageRows();
        HttpResponse<String> response = httpClient.send(
                request(config, buildUrl(config, page, since)), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            log.error("API endpoint returned HTTP {}: {}", response.statusCode(), config.getApiEndpoint());
            result.stop = true;
            return result;
        }
        JsonNode array = resolveArray(objectMapper.readTree(response.body()));
        if (array == null || !array.isArray() || array.isEmpty()) {
            result.stop = true;
            return result;
        }
        result.rows = raw ? rawRows(array, remainingRows) : mapRows(array, config, remainingRows);
        return result;
    }

    private String buildUrl(PipelineConfigDTO config, int page, java.time.LocalDate since) {
        String url = config.getApiEndpoint();
        String separator = url.contains("?") ? "&" : "?";
        url += separator + "page=" + page;
        return since != null ? url + "&since=" + since : url;
    }

    private HttpRequest request(PipelineConfigDTO config, String url) {
        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .GET();
        if (config.getAuthHeader() != null && config.getAuthToken() != null) {
            reqBuilder.header(config.getAuthHeader(), config.getAuthToken());
        }
        return reqBuilder.build();
    }

    private JsonNode resolveArray(JsonNode root) {
        if (root.isArray()) return root;

        for (String key : List.of("data", "items", "results", "documents", "records")) {
            if (root.has(key) && root.get(key).isArray()) return root.get(key);
        }
        return null;
    }

    private List<Map<String, String>> mapRows(JsonNode array, PipelineConfigDTO config, int maxRows) {
        List<Map<String, String>> rows = new ArrayList<>();
        FieldMappingDTO mapping = config.getFieldMapping();

        int count = 0;
        for (JsonNode node : array) {
            if (count++ >= maxRows) break;

            Map<String, String> row = new LinkedHashMap<>();
            putStandardFields(row, node, config, mapping);
            putGroupFields(row, node, config.getGroupByCols());
            putGroupFields(row, node, config.getGroupCols());
            putBudgetAxisFields(row, node, config);
            putExtraFields(row, node, config.getExtraFields());
            rows.add(row);
        }

        log.debug("API adapter mapped {} rows", rows.size());
        return rows;
    }

    private void putStandardFields(Map<String, String> row, JsonNode node, PipelineConfigDTO config, FieldMappingDTO mapping) {
        putIfPresent(row, "amount", extractPath(node, mapping.getAmount()));
        putIfPresent(row, "document_date", extractPath(node, mapping.getDate()));
        putIfPresent(row, "source_status", extractPath(node, firstNonBlank(config.getImportStatusColumn(), mapping.getStatus())));
        putIfPresent(row, "source_key", extractPath(node, config.getSourceKeyColumn()));
    }

    private void putGroupFields(Map<String, String> row, JsonNode node, List<String> groupCols) {
        if (groupCols == null) return;
        for (String groupCol : groupCols) {
            putIfPresent(row, axisAlias(groupCol), extractPath(node, groupCol));
        }
    }

    private void putBudgetAxisFields(Map<String, String> row, JsonNode node, PipelineConfigDTO config) {
        if (config.getBudgetAxisColumns() != null && !config.getBudgetAxisColumns().isEmpty()) {
            for (String column : config.getBudgetAxisColumns().values()) {
                putIfPresent(row, axisAlias(column), extractPath(node, column));
            }
        } else {
            putGroupFields(row, node, config.getBudgetAxisCols());
        }
    }

    private void putExtraFields(Map<String, String> row, JsonNode node, List<ExtraFieldDTO> extraFields) {
        if (extraFields == null) return;
        for (ExtraFieldDTO extra : extraFields) {
            putIfPresent(row, extra.getAlias(), extractPath(node, extra.getColumn()));
        }
    }

    private String extractPath(JsonNode node, String path) {
        if (path == null || node == null) return null;
        String[] parts = path.split("\\.");
        JsonNode current = node;
        for (String part : parts) {
            if (current == null || current.isMissingNode()) return null;
            if (current.isArray()) {
                try {
                    current = current.get(Integer.parseInt(part));
                } catch (NumberFormatException _) {
                    return null;
                }
            } else {
                current = current.get(part);
            }
        }
        return current != null && !current.isNull() ? current.asString() : null;
    }

    private String axisAlias(String ref) {
        if (ref == null) return null;
        return ref.contains(".") ? ref.substring(ref.lastIndexOf('.') + 1) : ref;
    }

    private List<Map<String, String>> rawRows(JsonNode array, int maxRows) {
        List<Map<String, String>> rows = new ArrayList<>();
        int count = 0;
        for (JsonNode node : array) {
            if (count++ >= maxRows) break;
            Map<String, String> row = new LinkedHashMap<>();
            if (node != null && node.isObject()) {
                @SuppressWarnings("unchecked")
                Map<String, Object> flat = objectMapper.convertValue(node, Map.class);
                for (Map.Entry<String, Object> e : flat.entrySet()) {
                    row.put(e.getKey(), stringify(e.getValue()));
                }
            }
            rows.add(row);
        }
        return rows;
    }

    private String stringify(Object value) {
        if (value == null) return null;
        if (value instanceof String s) return s;
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception _) {
            return String.valueOf(value);
        }
    }

}
