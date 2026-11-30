package com.anomaly.detection.connector.service;

import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.service.config.BudgetMappingService;
import com.anomaly.detection.common.exception.ConflictException;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.dto.ErpConnectorDTO;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineTemplateDTO;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@Service
public class ErpConnectorService {

    private final ErpConnectorRepository repository;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;
    private final BudgetMappingService budgetMappingService;
    private final PipelineTemplateService pipelineTemplateService;
    private final SchemaDiscoveryService schemaDiscoveryService;
    private final WidgetConfigService widgetConfigService;
    private final ExternalTenantValidationService externalTenantValidationService;
    private final ErpConnectorDtoMapper dtoMapper;
    private final ErpConnectorFamilyService familyService;

    public ErpConnectorService(ErpConnectorRepository repository,
                               TenantErpConnectionRepository tenantErpConnectionRepository,
                               BudgetMappingService budgetMappingService,
                               PipelineTemplateService pipelineTemplateService,
                               SchemaDiscoveryService schemaDiscoveryService,
                               WidgetConfigService widgetConfigService,
                               ExternalTenantValidationService externalTenantValidationService,
                               ErpConnectorDtoMapper dtoMapper,
                               ErpConnectorFamilyService familyService) {
        this.repository = repository;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
        this.budgetMappingService = budgetMappingService;
        this.pipelineTemplateService = pipelineTemplateService;
        this.schemaDiscoveryService = schemaDiscoveryService;
        this.widgetConfigService = widgetConfigService;
        this.externalTenantValidationService = externalTenantValidationService;
        this.dtoMapper = dtoMapper;
        this.familyService = familyService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWidgetConfig(UUID id) {
        return widgetConfigService.getWidgetConfig(id);
    }

    @Transactional
    public Map<String, Object> updateWidgetConfig(UUID id, Map<String, Object> config) {
        return widgetConfigService.updateWidgetConfig(id, config);
    }

    public String connectorName(UUID id) {
        if (id == null) return null;
        return repository.findById(id).map(ErpConnector::getName).orElse(null);
    }

    public java.util.List<Map<String, Object>> validateEnabledPipelineTemplates(UUID connectorId) {
        return pipelineTemplateService.validateEnabledPipelineTemplates(connectorId);
    }

    public void validateExternalTenantExists(UUID connectorId, String externalId) {
        externalTenantValidationService.validateExternalTenantExists(connectorId, externalId);
    }

    @Transactional
    public ErpConnectorDTO create(ErpConnectorDTO dto) {
        validatePipelineTemplateWindows(dto.getPipelineTemplates());
        try {
            ErpConnector saved = repository.save(dtoMapper.createEntity(dto));
            return dtoMapper.toDTO(saved);
        } catch (DataIntegrityViolationException _) {
            throw new ConflictException("Un connecteur avec ce nom existe déjà : " + dto.getName());
        } catch (JpaSystemException e) {
            throw connectorPersistenceException(e);
        }
    }

    @Transactional(readOnly = true)
    public Page<ErpConnectorDTO> getAll(Pageable pageable) {
        return repository.findAll(pageable).map(dtoMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public ErpConnectorDTO getById(UUID id) {
        return dtoMapper.toDTO(getByIdEntity(id));
    }

    @Transactional(readOnly = true)
    public ErpConnector getByIdEntity(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Connecteur introuvable : " + id));
    }

    @Transactional
    public ErpConnectorDTO update(UUID id, ErpConnectorDTO dto) {
        ErpConnector entity = getByIdEntity(id);
        validatePipelineTemplateWindows(dto.getPipelineTemplates());
        dtoMapper.updateEntity(entity, dto);
        try {
            ErpConnector saved = repository.save(entity);
            return dtoMapper.toDTO(saved);
        } catch (DataIntegrityViolationException _) {
            throw new ConflictException("Un connecteur avec ce nom existe déjà : " + entity.getName());
        } catch (JpaSystemException e) {
            throw connectorPersistenceException(e);
        }
    }

    @Transactional
    public void delete(UUID id) {
        ErpConnector connector = getByIdEntity(id);
        if (tenantErpConnectionRepository.existsByConnectorId(id)) {
            java.util.List<String> tenantNamesList = tenantErpConnectionRepository.findTenantNamesByConnectorId(id);
            String tenantNames = String.join(", ", tenantNamesList);
            throw new ConflictException("Impossible de supprimer le connecteur '" + connector.getName() +
                    "' car il est utilisé par les tenants suivants : " + tenantNames +
                    ". Supprimez d'abord leurs liaisons ERP.");
        }
        repository.delete(connector);
    }

    public PipelineConfigDTO buildConfigFromSchema(UUID connectorId) {
        return pipelineTemplateService.buildConfigFromSchema(connectorId);
    }

    public PipelineConfigDTO buildConfigFromTemplate(UUID connectorId, String templateKey) {
        return pipelineTemplateService.buildConfigFromTemplate(connectorId, templateKey);
    }

    public boolean hasCsvSources(ErpConnector erp) {
        return pipelineTemplateService.hasCsvSources(erp);
    }

    public Map<String, PipelineTemplateDTO> getPipelineTemplates(UUID connectorId) {
        return pipelineTemplateService.getPipelineTemplates(connectorId);
    }

    private void validatePipelineTemplateWindows(Map<String, PipelineTemplateDTO> templates) {
        if (templates == null) return;
        for (Map.Entry<String, PipelineTemplateDTO> entry : templates.entrySet()) {
            PipelineTemplateDTO template = entry.getValue();
            if (template == null || template.getImportStartDate() == null || template.getImportEndDate() == null) continue;
            if (template.getImportStartDate().isAfter(template.getImportEndDate())) {
                throw new IllegalArgumentException("Pipeline template '" + entry.getKey() + "' importStartDate must be before or equal to importEndDate");
            }
        }
    }

    public PipelineTemplateDTO getPipelineTemplate(UUID connectorId, String templateKey) {
        return pipelineTemplateService.getPipelineTemplate(connectorId, templateKey);
    }

    public com.anomaly.detection.pipeline.enums.PipelineKind inferKind(String templateKey, PipelineTemplateDTO template) {
        return pipelineTemplateService.inferKind(templateKey, template);
    }

    public Map<String, Object> testConnection(UUID connectorId) {
        return schemaDiscoveryService.testConnection(connectorId);
    }

    public Map<String, Object> testConnection(ErpConnectorDTO dto) {
        return schemaDiscoveryService.testConnection(dto);
    }

    public Map<String, Object> discoverSchema(UUID connectorId) {
        return schemaDiscoveryService.discoverSchema(connectorId);
    }

    public Map<String, Object> discoverSchema(ErpConnectorDTO dto) {
        return schemaDiscoveryService.discoverSchema(dto);
    }

    public Map<String, Object> listTables(UUID connectorId) {
        return schemaDiscoveryService.listTables(connectorId);
    }

    public Map<String, Object> listTables(ErpConnectorDTO dto) {
        return schemaDiscoveryService.listTables(dto);
    }

    public Map<String, Object> describeTables(UUID connectorId, java.util.List<String> tables) {
        return schemaDiscoveryService.describeTables(connectorId, tables);
    }

    public Map<String, Object> describeTables(ErpConnectorDTO dto, java.util.List<String> tables) {
        return schemaDiscoveryService.describeTables(dto, tables);
    }

    public Map<String, Object> previewTable(UUID connectorId, String tableName, int limit) {
        return schemaDiscoveryService.previewTable(connectorId, tableName, limit);
    }

    public Map<String, Object> previewTable(ErpConnectorDTO dto, String tableName, int limit) {
        return schemaDiscoveryService.previewTable(dto, tableName, limit);
    }

    @Transactional
    public ErpConnectorDTO duplicate(UUID sourceId, String name, String jdbcUrl,
                                     String jdbcUsername, String jdbcPassword) {
        return familyService.duplicate(sourceId, name, jdbcUrl, jdbcUsername, jdbcPassword);
    }

    @Transactional
    public Map<String, Object> syncFamily(UUID sourceId) {
        return familyService.syncFamily(sourceId);
    }

    public Map<String, Object> previewAdapterSql(ErpConnectorDTO dto, String sql, int limit,
            java.util.Map<String, java.util.List<java.util.Map<String, String>>> csvTables) {
        return schemaDiscoveryService.previewAdapterSql(dto, sql, limit, csvTables);
    }

    public Map<String, Object> adapterDistinctValues(ErpConnectorDTO dto, String sql, String column,
            java.util.Map<String, java.util.List<java.util.Map<String, String>>> csvTables) {
        return schemaDiscoveryService.adapterDistinctValues(dto, sql, column, csvTables);
    }

    public BudgetTemplateDTO getBudgetTemplate(UUID id) {
        return budgetMappingService.getBudgetTemplate(id);
    }

    @Transactional
    public BudgetTemplateDTO updateBudgetTemplate(UUID id, BudgetTemplateDTO template) {
        return budgetMappingService.updateBudgetTemplate(id, template);
    }

    public BudgetTemplateDTO tenantBudgetTemplate(UUID tenantId, UUID connectorId) {
        return budgetMappingService.tenantBudgetTemplate(tenantId, connectorId);
    }

    @Transactional
    public BudgetTemplateDTO saveTenantBudgetTemplate(UUID tenantId, UUID connectorId, BudgetTemplateDTO template) {
        return budgetMappingService.saveTenantBudgetTemplate(tenantId, connectorId, template);
    }

    public Map<String, Object> budgetAnalysisForTenant(UUID tenantId, LocalDate targetDate, UUID connectorId) {
        return budgetMappingService.budgetAnalysisForTenant(tenantId, targetDate, connectorId);
    }

    public Map<String, Object> budgetConnectorsForTenant(UUID tenantId) {
        return budgetMappingService.budgetConnectorsForTenant(tenantId);
    }

    private IllegalStateException connectorPersistenceException(Exception e) {
        String message = rootCauseMessage(e);
        if (message != null && message.toLowerCase().contains("encryption")) {
            return new IllegalStateException("Impossible d'enregistrer le connecteur: chiffrement des secrets JDBC/API impossible. Vérifiez app.security.encryption.key.", e);
        }
        return new IllegalStateException("Impossible d'enregistrer le connecteur: erreur de persistance backend.", e);
    }

    private String rootCauseMessage(Throwable e) {
        Throwable current = e;
        while (current.getCause() != null) current = current.getCause();
        return current.getMessage();
    }
}
