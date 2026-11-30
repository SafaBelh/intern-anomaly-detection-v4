package com.anomaly.detection.connector.service;

import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineTemplateDTO;
import com.anomaly.detection.pipeline.dto.config.TableConfigDTO;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.engine.adapter.JdbcAdapter;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.common.util.JsonUtil;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PipelineTemplateService {

    private static final String CONNECTEUR_INTROUVABLE_PREFIX = "Connecteur introuvable: ";

    private final ErpConnectorRepository repository;
    private final ObjectMapper objectMapper;
    private final JdbcAdapter jdbcAdapter;
    private final JoinReconciliationService joinReconciliationService;

    public PipelineTemplateService(ErpConnectorRepository repository,
                                   ObjectMapper objectMapper,
                                   JdbcAdapter jdbcAdapter,
                                   JoinReconciliationService joinReconciliationService) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.jdbcAdapter = jdbcAdapter;
        this.joinReconciliationService = joinReconciliationService;
    }

    public List<Map<String, Object>> validateEnabledPipelineTemplates(UUID connectorId) {
        List<Map<String, Object>> errors = new ArrayList<>();
        ErpConnector erp = repository.findById(connectorId).orElse(null);
        if (erp == null || erp.getJdbcUrl() == null || erp.getJdbcUrl().isBlank()) return errors;
        Map<String, PipelineTemplateDTO> templates;
        try {
            if (erp.getPipelineTemplatesJson() == null) return errors;
            templates = objectMapper.readValue(erp.getPipelineTemplatesJson(),
                    new TypeReference<Map<String, PipelineTemplateDTO>>() {});
        } catch (Exception _) {
            return errors;
        }
        for (Map.Entry<String, PipelineTemplateDTO> e : templates.entrySet()) {
            if (!Boolean.TRUE.equals(e.getValue().getEnabled())) continue;
            String message;
            try {
                message = jdbcAdapter.validate(buildConfigFromTemplate(connectorId, e.getKey()));
            } catch (Exception ex) {
                message = ex.getMessage();
            }
            if (message != null) {
                Map<String, Object> err = new java.util.LinkedHashMap<>();
                err.put("templateKey", e.getKey());
                err.put("message", message);
                errors.add(err);
            }
        }
        return errors;
    }

    public PipelineConfigDTO buildConfigFromSchema(UUID connectorId) {
        ErpConnector erp = repository.findById(connectorId)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTEUR_INTROUVABLE_PREFIX + connectorId));
        PipelineConfigDTO config = new PipelineConfigDTO();
        try {
            if (erp.getSchemaTablesJson() != null)
                config.setTables(objectMapper.readValue(erp.getSchemaTablesJson(), new TypeReference<>(){}));
            if (erp.getSchemaJoinsJson() != null)
                config.setJoins(objectMapper.readValue(erp.getSchemaJoinsJson(), new TypeReference<>(){}));
            if (erp.getSchemaConditionsJson() != null)
                config.setConditions(objectMapper.readValue(erp.getSchemaConditionsJson(), new TypeReference<>(){}));
            if (erp.getFieldMappingJson() != null)
                config.setFieldMapping(objectMapper.readValue(erp.getFieldMappingJson(), FieldMappingDTO.class));
            if (erp.getExtraFieldsJson() != null)
                config.setExtraFields(objectMapper.readValue(erp.getExtraFieldsJson(), new TypeReference<>(){}));
            config.setImportStatusColumn(erp.getImportStatusColumn());
            if (erp.getImportStatusesJson() != null)
                config.setImportStatuses(objectMapper.readValue(erp.getImportStatusesJson(), new TypeReference<>(){}));
            if (erp.getProvisionalStatusesJson() != null)
                config.setProvisionalStatuses(objectMapper.readValue(erp.getProvisionalStatusesJson(), new TypeReference<>(){}));
            if (erp.getFinalStatusesJson() != null)
                config.setFinalStatuses(objectMapper.readValue(erp.getFinalStatusesJson(), new TypeReference<>(){}));
            config.setJdbcUrl(erp.getJdbcUrl());
            config.setJdbcUsername(erp.getJdbcUsername());
            config.setJdbcPassword(erp.getJdbcPassword());
            config.setJdbcDriverClassName(erp.getJdbcDriverClassName());
            config.setApiEndpoint(erp.getApiEndpoint());
            config.setAuthHeader(erp.getApiAuthHeader());
            config.setAuthToken(erp.getApiAuthToken());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to build config from schema", e);
        }
        return config;
    }

    public PipelineConfigDTO buildConfigFromTemplate(UUID connectorId, String templateKey) {
        ErpConnector erp = repository.findById(connectorId)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTEUR_INTROUVABLE_PREFIX + connectorId));

        PipelineTemplateDTO template = enabledTemplate(erp, templateKey);

        PipelineConfigDTO config = new PipelineConfigDTO();
        applyTemplateIdentity(config, template, templateKey);
        applyTemplateMappings(config, template);
        applyTemplateImportSettings(config, template);
        applyConnectorSettings(config, erp);
        attachCsvSources(config, erp);
        reconcileJoins(config, erp);
        return config;
    }

    private PipelineTemplateDTO enabledTemplate(ErpConnector erp, String templateKey) {
        Map<String, PipelineTemplateDTO> templates = readTemplates(erp);
        if (templates == null || templates.isEmpty()) {
            throw new IllegalArgumentException("Connecteur '" + erp.getName() + "' n'a pas de templates configurés");
        }
        PipelineTemplateDTO template = templates.get(templateKey);
        if (template == null || !Boolean.TRUE.equals(template.getEnabled())) {
            throw new IllegalArgumentException("Template '" + templateKey + "' introuvable ou désactivé sur le connecteur '" + erp.getName() + "'");
        }
        return template;
    }

    private Map<String, PipelineTemplateDTO> readTemplates(ErpConnector erp) {
        try {
            if (erp.getPipelineTemplatesJson() != null) {
                return objectMapper.readValue(erp.getPipelineTemplatesJson(), new TypeReference<Map<String, PipelineTemplateDTO>>() {});
            }
        } catch (Exception _) { /* malformed templates JSON; fall back to empty */ }
        return null;
    }

    private void applyTemplateIdentity(PipelineConfigDTO config, PipelineTemplateDTO template, String templateKey) {
        config.setTemplateKey(templateKey);
        config.setKind(template.getKind() != null ? template.getKind() : inferKind(templateKey, template));
        config.setIsCustom(Boolean.TRUE.equals(template.getIsCustom()) || config.getKind() == PipelineKind.CUSTOM);
        config.setRecordType(recordType(template, config.getKind()));
        config.setEnabledChecks(template.getEnabledChecks() != null ? template.getEnabledChecks() : new ArrayList<>());
    }

    private String recordType(PipelineTemplateDTO template, PipelineKind kind) {
        String recordType = template.getRecordType();
        if (recordType != null && !recordType.isBlank()) return recordType;
        if (kind == PipelineKind.COMMANDE) return "COMMANDE";
        if (kind == PipelineKind.FACTURE) return "INVOICE";
        return "OTHER";
    }

    private void applyTemplateMappings(PipelineConfigDTO config, PipelineTemplateDTO template) {
        config.setTables(templateTables(template));
        config.setJoins(template.getJoins());
        config.setConditions(template.getConditions());
        config.setFieldMapping(template.getFieldMappings());
        config.setExtraFields(template.getExtraFields());
        config.setGroupCols(template.getGroupByCols() != null ? template.getGroupByCols() : new ArrayList<>());
        config.setGroupByCols(template.getGroupByCols() != null ? template.getGroupByCols() : new ArrayList<>());
        config.setBudgetAxisCols(template.getBudgetAxisCols() != null ? template.getBudgetAxisCols() : new ArrayList<>());
        config.setBudgetAxisColumns(template.getBudgetAxisColumns() != null ? template.getBudgetAxisColumns() : new java.util.HashMap<>());
        config.setTenantIdColumn(template.getTenantColumn());
    }

    private List<TableConfigDTO> templateTables(PipelineTemplateDTO template) {
        return (template.getTables() != null ? template.getTables() : new ArrayList<String>()).stream().map(tName -> {
            TableConfigDTO t = new TableConfigDTO();
            t.setName(tName);
            t.setAlias(tName.toLowerCase());
            return t;
        }).toList();
    }

    private void applyTemplateImportSettings(PipelineConfigDTO config, PipelineTemplateDTO template) {
        config.setSourceKeyColumn(template.getSourceKeyColumn());
        config.setImportStatusColumn(template.getImportStatusColumn());
        config.setImportStatuses(template.getImportStatuses());
        config.setImportStartDate(template.getImportStartDate());
        config.setImportEndDate(template.getImportEndDate());
        config.setProvisionalStatuses(template.getProvisionalStatuses());
        config.setFinalStatuses(template.getFinalStatuses());
        config.setTolerancePct(template.getTolerancePct());
        config.setToleranceDays(template.getToleranceDays());
        if (template.getSchedule() != null) config.setSchedule(template.getSchedule());
        config.setAdapterSql(template.getAdapterSql());
    }

    private void applyConnectorSettings(PipelineConfigDTO config, ErpConnector erp) {
        config.setJdbcUrl(erp.getJdbcUrl());
        config.setJdbcUsername(erp.getJdbcUsername());
        config.setJdbcPassword(erp.getJdbcPassword());
        config.setJdbcDriverClassName(erp.getJdbcDriverClassName());
        config.setApiEndpoint(erp.getApiEndpoint());
        config.setAuthHeader(erp.getApiAuthHeader());
        config.setAuthToken(erp.getApiAuthToken());
    }

    private void attachCsvSources(PipelineConfigDTO config, ErpConnector erp) {
        Map<String, String> csvSources = readCsvSources(erp);
        if (csvSources.isEmpty()) return;
        for (TableConfigDTO t : config.getTables()) {
            String file = csvSources.get(t.getName());
            if (file != null && !file.isBlank()) t.setCsvFilePath(file);
        }
    }

    private void reconcileJoins(PipelineConfigDTO config, ErpConnector erp) {
        if (config.getAdapterSql() == null || config.getAdapterSql().isBlank()) {
            joinReconciliationService.reconcileJoinsAndTables(config, erp);
        }
    }

    private Map<String, String> readCsvSources(ErpConnector erp) {
        Map<String, String> m = readJson(erp.getCsvSourcesJson(), new TypeReference<Map<String, String>>() {});
        return m != null ? m : Collections.emptyMap();
    }

    public boolean hasCsvSources(ErpConnector erp) {
        return !readCsvSources(erp).isEmpty();
    }

    public Map<String, PipelineTemplateDTO> getPipelineTemplates(UUID connectorId) {
        ErpConnector erp = repository.findById(connectorId)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTEUR_INTROUVABLE_PREFIX + connectorId));
        try {
            if (erp.getPipelineTemplatesJson() != null)
                return objectMapper.readValue(erp.getPipelineTemplatesJson(), new TypeReference<Map<String, PipelineTemplateDTO>>() {});
        } catch (Exception _) { /* malformed templates JSON; fall back to empty */ }
        return new HashMap<>();
    }

    public PipelineTemplateDTO getPipelineTemplate(UUID connectorId, String templateKey) {
        Map<String, PipelineTemplateDTO> templates = getPipelineTemplates(connectorId);
        PipelineTemplateDTO template = templates.get(templateKey);
        if (template == null)
            throw new IllegalArgumentException("Template '" + templateKey + "' introuvable sur le connecteur");
        return template;
    }

    public PipelineKind inferKind(String templateKey, PipelineTemplateDTO template) {
        if (template != null && template.getKind() != null) return template.getKind();
        String key = templateKey != null ? templateKey.toLowerCase() : "";
        if (key.contains("commande") || key.contains("cmd")) return PipelineKind.COMMANDE;
        if (Boolean.TRUE.equals(template != null ? template.getIsCustom() : null) || key.startsWith("custom")) return PipelineKind.CUSTOM;
        return PipelineKind.FACTURE;
    }

    private <T> T readJson(String json, TypeReference<T> type) {
        return JsonUtil.read(json, type, null);
    }
}
