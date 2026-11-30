package com.anomaly.detection.connector.service;

import com.anomaly.detection.connector.dto.ErpConnectorDTO;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.common.util.SqlDialect;
import com.anomaly.detection.common.util.SqlSelectGuard;
import com.anomaly.detection.engine.adapter.ApiAdapter;
import com.anomaly.detection.engine.adapter.H2SqlWorkspace;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class SchemaDiscoveryService {

    private static final String KEY_COLUMNS = "columns";
    private static final String KEY_ERROR = "error";
    private static final String KEY_MESSAGE = "message";
    private static final String KEY_RELS = "rels";
    private static final String KEY_SAMPLE = "sample";
    private static final String KEY_STATUS = "status";
    private static final String KEY_TABLES = "tables";
    private static final String META_TABLE = "TABLE";
    private static final String META_TABLE_NAME = "TABLE_NAME";
    private static final String META_TABLE_TYPE = "TABLE_TYPE";
    private static final String META_VIEW = "VIEW";

    private final ErpConnectorRepository repository;
    private final ApiAdapter apiAdapter;
    private final H2SqlWorkspace h2SqlWorkspace;

    public SchemaDiscoveryService(ErpConnectorRepository repository, ApiAdapter apiAdapter,
            H2SqlWorkspace h2SqlWorkspace) {
        this.repository = repository;
        this.apiAdapter = apiAdapter;
        this.h2SqlWorkspace = h2SqlWorkspace;
    }

    public Map<String, Object> testConnection(UUID connectorId) {
        ErpConnector erp = getConnector(connectorId);
        return testConnection(erp);
    }

    public Map<String, Object> testConnection(ErpConnectorDTO dto) {
        return testConnection(transientConnector(dto));
    }

    private Map<String, Object> testConnection(ErpConnector erp) {
        long started = System.currentTimeMillis();
        try (Connection connection = openJdbcConnection(erp)) {
            return Map.of(
                KEY_STATUS, "ok",
                KEY_MESSAGE, "Connection successful",
                "databaseProduct", connection.getMetaData().getDatabaseProductName(),
                "databaseVersion", connection.getMetaData().getDatabaseProductVersion(),
                "latencyMs", System.currentTimeMillis() - started
            );
        } catch (Exception e) {
            return Map.of(
                KEY_STATUS, KEY_ERROR,
                KEY_MESSAGE, e.getMessage(),
                "latencyMs", System.currentTimeMillis() - started
            );
        }
    }

    public Map<String, Object> discoverSchema(UUID connectorId) {
        ErpConnector erp = getConnector(connectorId);
        return discoverSchema(erp);
    }

    public Map<String, Object> discoverSchema(ErpConnectorDTO dto) {
        return discoverSchema(transientConnector(dto));
    }

    // Full discovery: every table described (columns + FKs + inferred relations). This is the
    // heavy path — it fetches columns and a COUNT(*) for EVERY table. Used by the standalone
    // single-tenant pipeline flow (POST /pipelines/source/schema), where the source is focused and
    // describing it whole is fine. The multi-tenant connector wizard, which may point at a large
    // source (hundreds of tables), instead uses the two-phase listTables() + describeTables() below
    // so only the tables the admin actually selects are described.
    private Map<String, Object> discoverSchema(ErpConnector erp) {
        List<Map<String, Object>> tables = new ArrayList<>();
        List<Map<String, Object>> rels = new ArrayList<>();
        try (Connection connection = openJdbcConnection(erp)) {
            DatabaseMetaData meta = connection.getMetaData();
            String schemaPattern = SqlDialect.from(erp.getJdbcUrl(), erp.getJdbcDriverClassName()).tableSchemaPattern();
            try (ResultSet rs = meta.getTables(null, schemaPattern, "%", tableAndViewTypes())) {
                while (rs.next()) {
                    tables.add(describeTable(connection, meta, schemaPattern,
                            rs.getString(META_TABLE_NAME), rs.getString(META_TABLE_TYPE)));
                }
            }
            rels.addAll(discoverForeignKeyRelations(meta, tables, schemaPattern));
            rels.addAll(inferSchemaRelations(tables, rels));
            return Map.of(KEY_STATUS, "ok", KEY_TABLES, tables, KEY_RELS, rels);
        } catch (Exception e) {
            return Map.of(KEY_STATUS, KEY_ERROR, KEY_MESSAGE, e.getMessage(), KEY_TABLES, tables, KEY_RELS, rels);
        }
    }

    // Phase 1 — cheap: table NAMES (+ type) only. No per-table getColumns / getImportedKeys /
    // COUNT(*), so it stays fast even on a source with hundreds of tables. Drives the wizard's
    // table-selection checklist; the columns/relations are fetched later for the picked tables only.
    public Map<String, Object> listTables(UUID connectorId) {
        return listTables(getConnector(connectorId));
    }

    public Map<String, Object> listTables(ErpConnectorDTO dto) {
        return listTables(transientConnector(dto));
    }

    private Map<String, Object> listTables(ErpConnector erp) {
        List<Map<String, Object>> tables = new ArrayList<>();
        try (Connection connection = openJdbcConnection(erp)) {
            DatabaseMetaData meta = connection.getMetaData();
            String schemaPattern = SqlDialect.from(erp.getJdbcUrl(), erp.getJdbcDriverClassName()).tableSchemaPattern();
            try (ResultSet rs = meta.getTables(null, schemaPattern, "%", tableAndViewTypes())) {
                while (rs.next()) {
                    Map<String, Object> table = new LinkedHashMap<>();
                    table.put("name", rs.getString(META_TABLE_NAME));
                    table.put("type", rs.getString(META_TABLE_TYPE));
                    table.put("cols", List.of());
                    tables.add(table);
                }
            }
            return Map.of(KEY_STATUS, "ok", KEY_TABLES, tables, KEY_RELS, List.of());
        } catch (Exception e) {
            return Map.of(KEY_STATUS, KEY_ERROR, KEY_MESSAGE, e.getMessage(), KEY_TABLES, tables, KEY_RELS, List.of());
        }
    }

    // Phase 2 — scoped: describe ONLY the selected tables (columns + FKs) and infer relations over
    // that subset only. This is what keeps a large source usable: the O(n) getColumns/COUNT(*) work
    // and the O(n²) relation inference run over the handful of selected tables, not the whole schema.
    public Map<String, Object> describeTables(UUID connectorId, List<String> selectedTableNames) {
        return describeTables(getConnector(connectorId), selectedTableNames);
    }

    public Map<String, Object> describeTables(ErpConnectorDTO dto, List<String> selectedTableNames) {
        return describeTables(transientConnector(dto), selectedTableNames);
    }

    private Map<String, Object> describeTables(ErpConnector erp, List<String> selectedTableNames) {
        List<Map<String, Object>> tables = new ArrayList<>();
        List<Map<String, Object>> rels = new ArrayList<>();
        if (selectedTableNames == null || selectedTableNames.isEmpty()) {
            return Map.of(KEY_STATUS, "ok", KEY_TABLES, tables, KEY_RELS, rels);
        }
        try (Connection connection = openJdbcConnection(erp)) {
            DatabaseMetaData meta = connection.getMetaData();
            String schemaPattern = SqlDialect.from(erp.getJdbcUrl(), erp.getJdbcDriverClassName()).tableSchemaPattern();
            // Map the actual table names + types once (names-only enumeration is cheap), then
            // describe only the ones the user selected, matching case-insensitively.
            Map<String, String> typeByName = new LinkedHashMap<>();
            try (ResultSet rs = meta.getTables(null, schemaPattern, "%", tableAndViewTypes())) {
                while (rs.next()) {
                    typeByName.put(rs.getString(META_TABLE_NAME), rs.getString(META_TABLE_TYPE));
                }
            }
            for (String requested : selectedTableNames) {
                String actual = resolveActualName(typeByName.keySet(), requested);
                if (actual == null) continue;
                tables.add(describeTable(connection, meta, schemaPattern, actual, typeByName.get(actual)));
            }
            rels.addAll(discoverForeignKeyRelations(meta, tables, schemaPattern));
            rels.addAll(inferSchemaRelations(tables, rels));
            return Map.of(KEY_STATUS, "ok", KEY_TABLES, tables, KEY_RELS, rels);
        } catch (Exception e) {
            return Map.of(KEY_STATUS, KEY_ERROR, KEY_MESSAGE, e.getMessage(), KEY_TABLES, tables, KEY_RELS, rels);
        }
    }

    private String[] tableAndViewTypes() {
        return new String[] { META_TABLE, META_VIEW };
    }

    private String resolveActualName(Set<String> actualNames, String requested) {
        if (requested == null) return null;
        if (actualNames.contains(requested)) return requested;
        for (String name : actualNames) {
            if (name.equalsIgnoreCase(requested)) return name;
        }
        return null;
    }

    // Describe a single table: columns (name/type/nullable), the flat column-name list and a
    // COUNT(*). Shared by the full discovery and the scoped describeTables() so both produce the
    // identical table shape the wizard expects.
    private Map<String, Object> describeTable(Connection connection, DatabaseMetaData meta,
            String schemaPattern, String tableName, String tableType) throws java.sql.SQLException {
        List<Map<String, Object>> columns = new ArrayList<>();
        try (ResultSet cols = meta.getColumns(null, schemaPattern, tableName, "%")) {
            while (cols.next()) {
                Map<String, Object> col = new LinkedHashMap<>();
                col.put("name", cols.getString("COLUMN_NAME"));
                col.put("type", cols.getString("TYPE_NAME"));
                col.put("nullable", cols.getInt("NULLABLE") == DatabaseMetaData.columnNullable);
                columns.add(col);
            }
        }
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("name", tableName);
        table.put("type", tableType);
        table.put("cols", columns.stream().map(c -> c.get("name")).toList());
        table.put(KEY_COLUMNS, columns);
        table.put("rowCount", countRows(connection, tableName));
        return table;
    }

    private List<Map<String, Object>> discoverForeignKeyRelations(DatabaseMetaData meta, List<Map<String, Object>> tables, String schemaPattern) {
        List<Map<String, Object>> rels = new ArrayList<>();
        Set<String> tableNames = tables.stream().map(t -> String.valueOf(t.get("name"))).collect(Collectors.toSet());
        Set<String> seen = new HashSet<>();
        for (String tableName : tableNames) {
            try (ResultSet fk = meta.getImportedKeys(null, schemaPattern, tableName)) {
                while (fk.next()) {
                    String from = fk.getString("FKTABLE_NAME");
                    String to = fk.getString("PKTABLE_NAME");
                    String col = fk.getString("FKCOLUMN_NAME");
                    String toCol = fk.getString("PKCOLUMN_NAME");
                    addRelation(rels, seen, new SchemaRelation(from, to, col, toCol, "N:1", "foreign_key"));
                }
            } catch (Exception _) { /* driver metadata unavailable; skip foreign-key relations */ }
        }
        return rels;
    }

    private List<Map<String, Object>> inferSchemaRelations(List<Map<String, Object>> tables, List<Map<String, Object>> existing) {
        List<Map<String, Object>> rels = new ArrayList<>();
        Set<String> seen = existing.stream()
            .map(r -> r.get("from") + ":" + r.get("to") + ":" + r.get("col"))
            .collect(Collectors.toCollection(HashSet::new));

        Map<String, Set<String>> tableCols = new LinkedHashMap<>();
        for (Map<String, Object> table : tables) {
            Set<String> cols = new LinkedHashSet<>();
            Object rawCols = table.get("cols");
            if (rawCols instanceof java.util.Collection<?> collection) {
                for (Object col : collection) cols.add(String.valueOf(col));
            }
            tableCols.put(String.valueOf(table.get("name")), cols);
        }

        for (Map.Entry<String, Set<String>> fromEntry : tableCols.entrySet()) {
            String from = fromEntry.getKey();
            for (String col : fromEntry.getValue()) {
                String target = inferTargetTable(col, tableCols.keySet());
                if (target != null && !target.equals(from) && tableCols.getOrDefault(target, Set.of()).contains(col)) {
                    addRelation(rels, seen, new SchemaRelation(from, target, col, col, "N:1", "inferred"));
                }
            }
        }
        return rels;
    }

    private String inferTargetTable(String column, Set<String> tableNames) {
        String lower = column == null ? "" : column.toLowerCase();
        if (!(lower.endsWith("_id") || lower.endsWith("_code"))) return null;
        String base = lower.replaceAll("_(id|code)$", "");
        for (String table : tableNames) {
            String normalized = table.toLowerCase();
            if (normalized.equals(base) || normalized.equals(base + "s") || normalized.contains(base)) return table;
        }
        return null;
    }

    private void addRelation(List<Map<String, Object>> rels, Set<String> seen, SchemaRelation relation) {
        if (relation.from() == null || relation.to() == null || relation.col() == null || relation.from().equals(relation.to())) return;
        String key = relation.from() + ":" + relation.to() + ":" + relation.col();
        if (!seen.add(key)) return;
        Map<String, Object> rel = new LinkedHashMap<>();
        rel.put("from", relation.from());
        rel.put("to", relation.to());
        rel.put("col", relation.col());
        rel.put("toCol", relation.toCol());
        rel.put("type", relation.type());
        rel.put("source", relation.source());
        rels.add(rel);
    }

    private record SchemaRelation(String from, String to, String col, String toCol, String type, String source) {}

    public Map<String, Object> previewTable(UUID connectorId, String tableName, int limit) {
        ErpConnector erp = getConnector(connectorId);
        return previewTable(erp, tableName, limit);
    }

    public Map<String, Object> previewTable(ErpConnectorDTO dto, String tableName, int limit) {
        return previewTable(transientConnector(dto), tableName, limit);
    }

    private Map<String, Object> previewTable(ErpConnector erp, String tableName, int limit) {
        validateSimpleIdentifier(tableName);
        int safeLimit = Math.clamp(limit, 1, 100);
        List<Map<String, Object>> rows = new ArrayList<>();
        List<String> columns = new ArrayList<>();
        try (Connection connection = openJdbcConnection(erp);
             Statement statement = connection.createStatement()) {
            statement.setMaxRows(safeLimit);
            SqlDialect dialect = SqlDialect.from(erp.getJdbcUrl(), erp.getJdbcDriverClassName());
            requireTable(connection, dialect, tableName);
            String tq = dialect.quote(tableName);
            try (ResultSet rs = statement.executeQuery("SELECT * FROM " + tq)) {
                ResultSetMetaData meta = rs.getMetaData();
                for (int i = 1; i <= meta.getColumnCount(); i++) columns.add(meta.getColumnLabel(i));
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (String col : columns) row.put(col, rs.getObject(col));
                    rows.add(row);
                }
                return Map.of(KEY_STATUS, "ok", KEY_COLUMNS, columns, KEY_SAMPLE, rows);
            }
        } catch (Exception e) {
            return Map.of(KEY_STATUS, KEY_ERROR, KEY_MESSAGE, e.getMessage(), KEY_COLUMNS, columns, KEY_SAMPLE, rows);
        }
    }

    private ErpConnector getConnector(UUID id) {
        return repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Connecteur introuvable: " + id));
    }

    private Connection openJdbcConnection(ErpConnector erp) throws java.sql.SQLException {
        if (erp.getJdbcUrl() == null || erp.getJdbcUrl().isBlank()) {
            throw new IllegalArgumentException("Connector has no JDBC URL configured");
        }
        return DriverManager.getConnection(erp.getJdbcUrl(), erp.getJdbcUsername(), erp.getJdbcPassword());
    }

    private ErpConnector transientConnector(ErpConnectorDTO dto) {
        ErpConnector erp = new ErpConnector();
        erp.setJdbcUrl(dto.getJdbcUrl());
        erp.setJdbcUsername(dto.getJdbcUsername());
        erp.setJdbcPassword(dto.getJdbcPassword());
        erp.setJdbcDriverClassName(dto.getJdbcDriverClassName());
        erp.setConnectionType(dto.getConnectionType());
        return erp;
    }

    private long countRows(Connection connection, String tableName) {
        validateSimpleIdentifier(tableName);
        try {
            SqlDialect dialect = SqlDialect.from(connection.getMetaData().getURL(), null);
            requireTable(connection, dialect, tableName);
            String tq = dialect.quote(tableName);
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM " + tq)) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        } catch (Exception _) {
            return -1;
        }
    }

    private String validateSimpleIdentifier(String identifier) {
        if (identifier == null || !identifier.matches("[A-Za-z_]\\w*")) {
            throw new IllegalArgumentException("Invalid SQL identifier: " + identifier);
        }
        return identifier;
    }

    public Map<String, Object> previewAdapterSql(ErpConnectorDTO dto, String sql, int limit,
            Map<String, List<Map<String, String>>> csvTables) {
        ErpConnector erp = transientConnector(dto);
        int safeLimit = Math.clamp(limit, 1, 200);
        List<Map<String, Object>> rows = new ArrayList<>();
        List<String> columns = new ArrayList<>();
        try {
            String clean = SqlSelectGuard.assertReadOnlySelect(sql);
            if (csvTables != null && !csvTables.isEmpty()) {
                return stagedPreview(h2SqlWorkspace.run(csvTables, clean), safeLimit);
            }
            String type = dto.getConnectionType() != null ? dto.getConnectionType().toLowerCase() : "jdbc";
            if (type.equals("api") || type.equals("rest")) {
                PipelineConfigDTO cfg = new PipelineConfigDTO();
                cfg.setAdapterSql(clean);
                cfg.setApiEndpoint(dto.getApiEndpoint());
                cfg.setAuthHeader(dto.getApiAuthHeader());
                cfg.setAuthToken(dto.getApiAuthToken());
                return stagedPreview(apiAdapter.fetch(new Pipeline(), cfg, null), safeLimit);
            }
            try (Connection connection = openJdbcConnection(erp);
                 Statement statement = connection.createStatement()) {
                connection.setReadOnly(true);
                statement.setMaxRows(safeLimit);
                statement.setQueryTimeout(60);
                try (ResultSet rs = statement.executeQuery("SELECT * FROM (" + clean + ") src")) {
                    ResultSetMetaData meta = rs.getMetaData();
                    for (int i = 1; i <= meta.getColumnCount(); i++) columns.add(meta.getColumnLabel(i));
                    while (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        for (int i = 1; i <= meta.getColumnCount(); i++) {
                            Object v = rs.getObject(i);
                            row.put(columns.get(i - 1), v == null ? null : v.toString());
                        }
                        rows.add(row);
                    }
                }
            }
            return Map.of(KEY_STATUS, "ok", KEY_COLUMNS, columns, KEY_SAMPLE, rows);
        } catch (Exception e) {
            return Map.of(KEY_STATUS, KEY_ERROR, KEY_MESSAGE, String.valueOf(e.getMessage()),
                    KEY_COLUMNS, columns, KEY_SAMPLE, rows);
        }
    }

    private Map<String, Object> stagedPreview(List<Map<String, String>> rows, int limit) {
        List<String> columns = rows.isEmpty() ? List.of() : new ArrayList<>(rows.get(0).keySet());
        List<Map<String, String>> sample = rows.stream().limit(limit).toList();
        return Map.of(KEY_STATUS, "ok", KEY_COLUMNS, columns, KEY_SAMPLE, sample);
    }

    public Map<String, Object> adapterDistinctValues(ErpConnectorDTO dto, String sql, String column,
            Map<String, List<Map<String, String>>> csvTables) {
        validateSimpleIdentifier(column);
        List<Map<String, Object>> values = new ArrayList<>();
        try {
            String clean = com.anomaly.detection.common.util.SqlSelectGuard.assertReadOnlySelect(sql);
            // CSV / uploaded-source path: there is no JDBC connection, so count distinct values
            // over the CSV rows staged in H2 (same workspace the preview uses).
            if (csvTables != null && !csvTables.isEmpty()) {
                java.util.LinkedHashMap<String, Long> counts = new java.util.LinkedHashMap<>();
                for (Map<String, String> row : h2SqlWorkspace.run(csvTables, clean)) {
                    counts.merge(valueIgnoreCase(row, column), 1L, Long::sum);
                }
                counts.entrySet().stream()
                        .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                        .forEach(e -> {
                            Map<String, Object> entry = new LinkedHashMap<>();
                            entry.put("value", e.getKey());
                            entry.put("count", e.getValue());
                            values.add(entry);
                        });
                return Map.of(KEY_STATUS, "ok", "values", values);
            }
            ErpConnector erp = transientConnector(dto);
            try (Connection connection = openJdbcConnection(erp);
                 Statement statement = connection.createStatement()) {
                connection.setReadOnly(true);
                String safeColumn = requireProjectedColumn(connection, clean, column);
                String probe = "SELECT src." + safeColumn + " AS v, COUNT(*) AS n FROM (" + clean
                        + ") src GROUP BY src." + safeColumn + " ORDER BY n DESC";
                statement.setMaxRows(100);
                statement.setQueryTimeout(60);
                try (ResultSet rs = statement.executeQuery(probe)) {
                    while (rs.next()) {
                        Object v = rs.getObject(1);
                        Map<String, Object> entry = new LinkedHashMap<>();
                        entry.put("value", v == null ? null : v.toString());
                        entry.put("count", rs.getLong(2));
                        values.add(entry);
                    }
                }
            }
            return Map.of(KEY_STATUS, "ok", "values", values);
        } catch (Exception e) {
            return Map.of(KEY_STATUS, KEY_ERROR, KEY_MESSAGE, String.valueOf(e.getMessage()), "values", values);
        }
    }

    // Case-insensitive column read: H2 output labels may differ in case from the requested column.
    private static String valueIgnoreCase(Map<String, String> row, String column) {
        if (row.containsKey(column)) return row.get(column);
        for (Map.Entry<String, String> e : row.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(column)) return e.getValue();
        }
        return null;
    }

    private void requireTable(Connection connection, SqlDialect dialect, String tableName) throws java.sql.SQLException {
        if (!tableExists(connection, dialect, tableName)) {
            throw new IllegalArgumentException("Unknown table: " + tableName);
        }
    }

    private boolean tableExists(Connection connection, SqlDialect dialect, String tableName) throws java.sql.SQLException {
        DatabaseMetaData meta = connection.getMetaData();
        String schemaPattern = dialect.tableSchemaPattern();
        for (String pattern : identifierPatterns(tableName)) {
            try (ResultSet tables = meta.getTables(null, schemaPattern, pattern, tableAndViewTypes())) {
                while (tables.next()) {
                    if (tableName.equalsIgnoreCase(tables.getString(META_TABLE_NAME))) return true;
                }
            }
        }
        return false;
    }

    private String requireProjectedColumn(Connection connection, String clean, String column) throws java.sql.SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT * FROM (" + clean + ") src WHERE 1 = 0")) {
            ResultSetMetaData meta = rs.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                String label = meta.getColumnLabel(i);
                if (column.equalsIgnoreCase(label)) return validateSimpleIdentifier(label);
            }
        }
        throw new IllegalArgumentException("Unknown column: " + column);
    }

    private java.util.List<String> identifierPatterns(String identifier) {
        return java.util.List.of(identifier, identifier.toUpperCase(java.util.Locale.ROOT), identifier.toLowerCase(java.util.Locale.ROOT));
    }
}
