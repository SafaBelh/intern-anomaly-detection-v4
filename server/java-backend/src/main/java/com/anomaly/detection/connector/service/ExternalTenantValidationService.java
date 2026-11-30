package com.anomaly.detection.connector.service;

import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineTemplateDTO;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.budget.service.config.BudgetMappingService;
import com.anomaly.detection.common.util.SqlDialect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;

@Service
public class ExternalTenantValidationService {

    private static final Logger log = LoggerFactory.getLogger(ExternalTenantValidationService.class);

    private final ErpConnectorRepository repository;
    private final ObjectMapper objectMapper;
    private final BudgetMappingService budgetMappingService;

    public ExternalTenantValidationService(ErpConnectorRepository repository,
                                           ObjectMapper objectMapper,
                                           BudgetMappingService budgetMappingService) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.budgetMappingService = budgetMappingService;
    }

    public void validateExternalTenantExists(UUID connectorId, String externalId) {
        if (externalId == null || externalId.isBlank()) return;
        ErpConnector erp = repository.findById(connectorId).orElse(null);
        if (erp == null || erp.getJdbcUrl() == null || erp.getJdbcUrl().isBlank()) return;

        java.util.LinkedHashMap<String, String> checks = tenantChecks(connectorId, erp);

        if (checks.isEmpty()) {
            log.info("External tenant '{}' existence check skipped for connector {}: no tenant column configured (single-tenant source).",
                    externalId, connectorId);
            return;
        }

        SqlDialect dialect = SqlDialect.from(erp.getJdbcUrl(), erp.getJdbcDriverClassName());
        try (Connection conn = openJdbcConnection(erp)) {
            if (hasExternalTenant(conn, dialect, checks, externalId, connectorId)) return;
        } catch (Exception e) {
            throw new IllegalArgumentException("Impossible de vérifier le tenant externe « " + externalId
                    + " » : connexion à la source ERP échouée (" + e.getMessage() + ")");
        }
        throw new IllegalArgumentException("External ERP tenant \"" + externalId + "\" not found in ERP source data.");
    }

    private java.util.LinkedHashMap<String, String> tenantChecks(UUID connectorId, ErpConnector erp) {
        java.util.LinkedHashMap<String, String> checks = new java.util.LinkedHashMap<>();
        addPipelineTenantChecks(checks, erp);
        addBudgetTenantCheck(checks, connectorId);
        return checks;
    }

    private void addPipelineTenantChecks(java.util.Map<String, String> checks, ErpConnector erp) {
        try {
            if (erp.getPipelineTemplatesJson() != null) {
                Map<String, PipelineTemplateDTO> templates = objectMapper.readValue(
                        erp.getPipelineTemplatesJson(), new TypeReference<Map<String, PipelineTemplateDTO>>() {});
                for (PipelineTemplateDTO t : templates.values()) addPipelineTenantCheck(checks, t);
            }
        } catch (Exception _) { /* existence probe failed; treat as not applicable */ }
    }

    private void addPipelineTenantCheck(java.util.Map<String, String> checks, PipelineTemplateDTO template) {
        if (!Boolean.TRUE.equals(template.getEnabled())) return;
        String table = template.getTables() != null && !template.getTables().isEmpty() ? template.getTables().get(0) : null;
        addTenantCheck(checks, table, template.getTenantColumn());
    }

    private void addBudgetTenantCheck(java.util.Map<String, String> checks, UUID connectorId) {
        BudgetTemplateDTO budgetTemplate = budgetMappingService.getBudgetTemplate(connectorId);
        if (budgetTemplate != null && budgetTemplate.getBudgetSource() != null) {
            addTenantCheck(checks, budgetTemplate.getBudgetSource().getTable(), budgetTemplate.getBudgetSource().getTenantColumn());
        }
    }

    private boolean hasExternalTenant(Connection conn, SqlDialect dialect, Map<String, String> checks,
            String externalId, UUID connectorId) throws java.sql.SQLException {
        for (Map.Entry<String, String> e : checks.entrySet()) {
            if (hasExternalTenantForCheck(conn, dialect, e.getKey(), e.getValue(), externalId, connectorId)) return true;
        }
        return false;
    }

    private boolean hasExternalTenantForCheck(Connection conn, SqlDialect dialect, String table, String col,
            String externalId, UUID connectorId) throws java.sql.SQLException {
        if (!hasTableColumn(conn, dialect, table, col)) {
            log.warn("Tenant existence probe skipped on {}.{} for connector {}: column not found in source metadata",
                    table, col, connectorId);
            return false;
        }
        return hasExternalTenantValue(conn, dialect, table, col, externalId, connectorId);
    }

    private boolean hasExternalTenantValue(Connection conn, SqlDialect dialect, String table, String col, String externalId, UUID connectorId) {
        try (PreparedStatement ps = conn.prepareStatement(tenantProbeSql(dialect, table, col))) {
            ps.setMaxRows(1);
            ps.setObject(1, externalId);
            return hasAnyRow(ps);
        } catch (Exception probeErr) {
            log.warn("Tenant existence probe failed on {}.{} for connector {}: {}",
                    table, col, connectorId, probeErr.getMessage());
            return false;
        }
    }

    private String tenantProbeSql(SqlDialect dialect, String table, String col) {
        validateSimpleIdentifier(table);
        validateSimpleIdentifier(col);
        return "SELECT " + dialect.quote(col) + " FROM " + dialect.quote(table)
                + " WHERE " + dialect.quote(col) + " = ?";
    }

    private boolean hasAnyRow(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }

    private void addTenantCheck(java.util.Map<String, String> checks, String table, String column) {
        if (column == null || column.isBlank()) return;
        String col = column;
        int dot = column.indexOf('.');
        if (dot > 0) {
            if (table == null || table.isBlank()) table = column.substring(0, dot);
            col = column.substring(dot + 1);
        }
        if (table == null || table.isBlank()) return;
        try { validateSimpleIdentifier(table); validateSimpleIdentifier(col); }
        catch (Exception _) { return; }
        checks.putIfAbsent(table, col);
    }

    private Connection openJdbcConnection(ErpConnector erp) throws java.sql.SQLException {
        if (erp.getJdbcUrl() == null || erp.getJdbcUrl().isBlank()) {
            throw new IllegalArgumentException("Connector has no JDBC URL configured");
        }
        return DriverManager.getConnection(erp.getJdbcUrl(), erp.getJdbcUsername(), erp.getJdbcPassword());
    }

    private boolean hasTableColumn(Connection conn, SqlDialect dialect, String table, String column) throws java.sql.SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        String schemaPattern = dialect.tableSchemaPattern();
        for (String tablePattern : identifierPatterns(table)) {
            for (String columnPattern : identifierPatterns(column)) {
                try (ResultSet cols = meta.getColumns(null, schemaPattern, tablePattern, columnPattern)) {
                    while (cols.next()) {
                        String foundTable = cols.getString("TABLE_NAME");
                        String foundColumn = cols.getString("COLUMN_NAME");
                        if (table.equalsIgnoreCase(foundTable) && column.equalsIgnoreCase(foundColumn)) return true;
                    }
                }
            }
        }
        return false;
    }

    private java.util.List<String> identifierPatterns(String identifier) {
        return java.util.List.of(identifier, identifier.toUpperCase(java.util.Locale.ROOT), identifier.toLowerCase(java.util.Locale.ROOT));
    }

    private void validateSimpleIdentifier(String identifier) {
        if (identifier == null || !identifier.matches("[A-Za-z_]\\w*")) {
            throw new IllegalArgumentException("Invalid SQL identifier: " + identifier);
        }
    }
}
