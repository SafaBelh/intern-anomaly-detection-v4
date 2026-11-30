package com.anomaly.detection.connector.service;

import com.anomaly.detection.common.exception.ConflictException;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.dto.ErpConnectorDTO;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class ErpConnectorFamilyService {

    private final ErpConnectorRepository repository;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;
    private final ErpConnectorDtoMapper dtoMapper;

    public ErpConnectorFamilyService(ErpConnectorRepository repository,
                                     TenantErpConnectionRepository tenantErpConnectionRepository,
                                     ErpConnectorDtoMapper dtoMapper) {
        this.repository = repository;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
        this.dtoMapper = dtoMapper;
    }

    @Transactional
    public ErpConnectorDTO duplicate(UUID sourceId, String name, String jdbcUrl,
                                     String jdbcUsername, String jdbcPassword) {
        ErpConnector src = repository.findById(sourceId)
                .orElseThrow(() -> new IllegalArgumentException("Connecteur introuvable: " + sourceId));
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Nom du nouveau connecteur requis");
        if (jdbcUrl == null || jdbcUrl.isBlank()) throw new IllegalArgumentException("URL JDBC de la nouvelle base requise");
        if (repository.existsByName(name.trim()))
            throw new ConflictException("Un connecteur nommé « " + name.trim() + " » existe déjà");

        ErpConnector copy = new ErpConnector();
        copy.setName(name.trim());
        copy.setConnectorType(src.getConnectorType());
        copy.setAuthType(src.getAuthType());
        copy.setPublicKey(src.getPublicKey());
        copy.setColor(src.getColor());
        copy.setLogo(src.getLogo());
        copy.setDescription(src.getDescription());
        copy.setConnectionType(src.getConnectionType());
        copy.setJdbcUrl(jdbcUrl.trim());
        copy.setJdbcUsername(jdbcUsername != null && !jdbcUsername.isBlank() ? jdbcUsername : src.getJdbcUsername());
        copy.setJdbcPassword(jdbcPassword != null && !jdbcPassword.isBlank() ? jdbcPassword : src.getJdbcPassword());
        copy.setJdbcDriverClassName(src.getJdbcDriverClassName());
        copy.setApiEndpoint(src.getApiEndpoint());
        copy.setApiAuthHeader(src.getApiAuthHeader());
        copy.setApiAuthToken(src.getApiAuthToken());
        copy.setCsvSourcesJson(src.getCsvSourcesJson());
        copy.setSchemaTablesJson(src.getSchemaTablesJson());
        copy.setSchemaJoinsJson(src.getSchemaJoinsJson());
        copy.setSchemaConditionsJson(src.getSchemaConditionsJson());
        copy.setFieldMappingJson(src.getFieldMappingJson());
        copy.setExtraFieldsJson(src.getExtraFieldsJson());
        copy.setImportStatusColumn(src.getImportStatusColumn());
        copy.setImportStatusesJson(src.getImportStatusesJson());
        copy.setProvisionalStatusesJson(src.getProvisionalStatusesJson());
        copy.setFinalStatusesJson(src.getFinalStatusesJson());
        copy.setMappingLocked(src.getMappingLocked());
        copy.setPipelineTemplatesJson(src.getPipelineTemplatesJson());
        copy.setBudgetTemplateJson(src.getBudgetTemplateJson());
        copy.setTenantDefaultsJson(src.getTenantDefaultsJson());
        copy.setWidgetConfigJson(src.getWidgetConfigJson());
        copy.setAuthConfigJson(src.getAuthConfigJson());

        String familyKey = src.getFamilyKey() != null && !src.getFamilyKey().isBlank()
                ? src.getFamilyKey() : src.getId().toString();
        if (src.getFamilyKey() == null || src.getFamilyKey().isBlank()) {
            src.setFamilyKey(familyKey);
            repository.save(src);
        }
        copy.setFamilyKey(familyKey);
        ErpConnector saved = repository.save(copy);

        for (TenantErpConnection link : tenantErpConnectionRepository.findByConnectorId(src.getId())) {
            TenantErpConnection l = new TenantErpConnection();
            l.setTenantId(link.getTenantId());
            l.setConnectorId(saved.getId());
            l.setExternalId(link.getExternalId());
            l.setTenantExternalLabel(link.getTenantExternalLabel());
            l.setActive(link.getActive());
            l.setNotes(link.getNotes());
            l.setGroupByOverridesJson(link.getGroupByOverridesJson());
            l.setSourceJdbcUrl(link.getSourceJdbcUrl());
            l.setSourceJdbcUsername(link.getSourceJdbcUsername());
            l.setSourceJdbcPassword(link.getSourceJdbcPassword());
            l.setBudgetTemplateJson(link.getBudgetTemplateJson());
            l.setActivationStatus("NOT_STARTED");
            tenantErpConnectionRepository.save(l);
        }
        return dtoMapper.toDTO(saved);
    }

    @Transactional
    public Map<String, Object> syncFamily(UUID sourceId) {
        ErpConnector src = repository.findById(sourceId)
                .orElseThrow(() -> new IllegalArgumentException("Connecteur introuvable: " + sourceId));
        if (src.getFamilyKey() == null || src.getFamilyKey().isBlank())
            throw new IllegalArgumentException("Ce connecteur n'appartient à aucune famille multi-bases");
        java.util.List<String> updated = new java.util.ArrayList<>();
        for (ErpConnector sibling : repository.findByFamilyKey(src.getFamilyKey())) {
            if (sibling.getId().equals(src.getId())) continue;
            sibling.setPipelineTemplatesJson(src.getPipelineTemplatesJson());
            sibling.setBudgetTemplateJson(src.getBudgetTemplateJson());
            sibling.setTenantDefaultsJson(src.getTenantDefaultsJson());
            repository.save(sibling);
            updated.add(sibling.getName());
        }
        return Map.of("updated", updated.size(), "names", updated);
    }
}
