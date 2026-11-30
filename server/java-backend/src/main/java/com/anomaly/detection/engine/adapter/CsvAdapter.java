package com.anomaly.detection.engine.adapter;

import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.dto.config.TableConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.engine.join.InMemoryJoiner;
import com.anomaly.detection.engine.join.JoinEdgeParser;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Component
public class CsvAdapter implements DataSourceAdapter {

    private static final Logger log = LoggerFactory.getLogger(CsvAdapter.class);

    @org.springframework.beans.factory.annotation.Value("${app.uploads.dir:uploads}")
    private String uploadsDir;

    private final H2SqlWorkspace h2SqlWorkspace;

    public CsvAdapter(H2SqlWorkspace h2SqlWorkspace) {
        this.h2SqlWorkspace = h2SqlWorkspace;
    }

    @Override
    public List<Map<String, String>> fetch(Pipeline pipeline, PipelineConfigDTO config, java.time.LocalDate since) {
        List<Map<String, String>> allRows;
        if (hasAdapterSql(config)) allRows = h2SqlWorkspace.run(loadCsvTables(config), config.getAdapterSql());
        else if (hasJoinableCsvSources(config)) allRows = fetchJoinedCsv(config);
        else allRows = readSingleCsv(pipeline, config);

        if (since == null) return allRows;
        String dateCol = config.getFieldMapping() != null ? config.getFieldMapping().getDate() : null;
        if (dateCol == null) return allRows;

        return allRows.stream().filter(row -> {
            String d = row.get(dateCol);
            if (d == null) return true;
            try {
                java.time.LocalDate ld = java.time.LocalDate.parse(d);
                return !ld.isBefore(since);
            } catch (Exception _) {
                return true;
            }
        }).toList();
    }

    private List<Map<String, String>> readSingleCsv(Pipeline pipeline, PipelineConfigDTO config) {
        String filePath = extractCsvPath(config.getCsvFilePath());
        if (filePath == null || filePath.isBlank()) {
            log.warn("CSV pipeline {} has no stored file path in config_json", pipeline.getId());
            return Collections.emptyList();
        }
        try (Reader reader = new FileReader(filePath, StandardCharsets.UTF_8)) {
            return parseReader(reader);
        } catch (IOException e) {
            log.error("Failed to read CSV file at {}: {}", filePath, e.getMessage());
            return Collections.emptyList();
        }
    }

    private List<Map<String, String>> fetchJoinedCsv(PipelineConfigDTO config) {
        Map<String, List<Map<String, String>>> sources = new LinkedHashMap<>();
        String baseAlias = null;
        for (TableConfigDTO table : config.getTables()) {
            if (table.getCsvFilePath() == null || table.getCsvFilePath().isBlank()) continue;
            String alias = (table.getAlias() != null && !table.getAlias().isBlank())
                    ? table.getAlias() : table.getName();
            String path = extractCsvPath(table.getCsvFilePath());
            try (Reader reader = new FileReader(path, StandardCharsets.UTF_8)) {
                sources.put(alias, parseReader(reader));
                if (baseAlias == null) baseAlias = alias;
            } catch (IOException e) {
                log.error("Failed to read CSV source {} ({}): {}", alias, path, e.getMessage());
                return Collections.emptyList();
            }
        }
        if (baseAlias == null) return Collections.emptyList();
        List<InMemoryJoiner.JoinEdge> edges = JoinEdgeParser.parse(config.getJoins());
        return InMemoryJoiner.join(baseAlias, sources, edges);
    }

    private boolean hasAdapterSql(PipelineConfigDTO config) {
        return config.getAdapterSql() != null && !config.getAdapterSql().isBlank();
    }

    private Map<String, List<Map<String, String>>> loadCsvTables(PipelineConfigDTO config) {
        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();
        loadConfiguredCsvTables(config, tables);
        if (tables.isEmpty()) loadSingleCsvTable(config, tables);
        return tables;
    }

    private void loadConfiguredCsvTables(PipelineConfigDTO config, Map<String, List<Map<String, String>>> tables) {
        if (config.getTables() == null) return;
        for (TableConfigDTO table : config.getTables()) {
            if (table.getCsvFilePath() == null || table.getCsvFilePath().isBlank()) continue;
            String name = tableName(table);
            String path = extractCsvPath(table.getCsvFilePath());
            try (Reader reader = new FileReader(path, StandardCharsets.UTF_8)) {
                tables.put(name, parseReader(reader));
            } catch (IOException e) {
                log.error("Failed to read CSV table {} ({}): {}", name, path, e.getMessage());
            }
        }
    }

    private String tableName(TableConfigDTO table) {
        if (table.getName() != null && !table.getName().isBlank()) return table.getName();
        if (table.getAlias() != null && !table.getAlias().isBlank()) return table.getAlias();
        return "t";
    }

    private void loadSingleCsvTable(PipelineConfigDTO config, Map<String, List<Map<String, String>>> tables) {
        String path = extractCsvPath(config.getCsvFilePath());
        if (path == null || path.isBlank()) return;
        try (Reader reader = new FileReader(path, StandardCharsets.UTF_8)) {
            tables.put(singleCsvTableName(path), parseReader(reader));
        } catch (IOException e) {
            log.error("Failed to read single CSV ({}): {}", path, e.getMessage());
        }
    }

    private String singleCsvTableName(String path) {
        String base = java.nio.file.Paths.get(path).getFileName().toString();
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        base = base.replaceAll("\\W", "_");
        return base.isBlank() ? "data" : base;
    }

    private boolean hasJoinableCsvSources(PipelineConfigDTO config) {
        if (config.getTables() == null || config.getJoins() == null || config.getJoins().isEmpty()) {
            return false;
        }
        long csvTables = config.getTables().stream()
                .filter(t -> t.getCsvFilePath() != null && !t.getCsvFilePath().isBlank())
                .count();
        return csvTables >= 2;
    }

    @Override
    public PreviewResult preview(PipelineConfigDTO config) {
        String filePath = extractCsvPath(config.getCsvFilePath());
        if (filePath == null || filePath.isBlank()) {
            return new PreviewResult(Collections.emptyList(), Collections.emptyList());
        }

        try (Reader reader = new FileReader(filePath, StandardCharsets.UTF_8)) {
            List<Map<String, String>> allRows = parseReader(reader);
            List<String> columns = allRows.isEmpty() ? Collections.emptyList()
                    : new ArrayList<>(allRows.get(0).keySet());
            List<Map<String, String>> sample = allRows.stream().limit(5).toList();
            return new PreviewResult(columns, sample);
        } catch (IOException e) {
            log.error("Failed to read CSV file for preview at {}: {}", filePath, e.getMessage());
            return new PreviewResult(Collections.emptyList(), Collections.emptyList());
        }
    }

    public PreviewResult previewFromUpload(MultipartFile file) throws IOException {
        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)) {
            List<Map<String, String>> allRows = parseReader(reader);
            List<String> columns = allRows.isEmpty() ? Collections.emptyList()
                    : new ArrayList<>(allRows.get(0).keySet());
            List<Map<String, String>> sample = allRows.stream().limit(5).toList();
            return new PreviewResult(columns, sample);
        }
    }

    public List<Map<String, String>> fetchFromUpload(MultipartFile file) throws IOException {
        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)) {
            return parseReader(reader);
        }
    }

    private List<Map<String, String>> parseReader(Reader reader) throws IOException {
        List<Map<String, String>> rows = new ArrayList<>();

        try (CSVParser parser = CSVFormat.DEFAULT
                .builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreSurroundingSpaces(true)
                .setNullString("")
                .build()
                .parse(reader)) {

            List<String> headers = parser.getHeaderNames();
            for (CSVRecord csvRecord : parser) {
                Map<String, String> row = new LinkedHashMap<>();
                for (String header : headers) {
                    row.put(header, csvRecord.get(header));
                }
                rows.add(row);
            }
        }

        log.debug("CSV parsed: {} rows, {} columns", rows.size(),
                rows.isEmpty() ? 0 : rows.get(0).size());
        return rows;
    }

    private String extractCsvPath(String raw) {
        if (raw == null || raw.isBlank()) return raw;
        java.nio.file.Path p = java.nio.file.Paths.get(raw);
        if (p.isAbsolute()) return raw;
        return java.nio.file.Paths.get(uploadsDir, raw).normalize().toString();
    }
}
