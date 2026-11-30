package com.anomaly.detection.connector.service;

import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.connector.enums.ConnectorStatus;
import com.anomaly.detection.connector.enums.ConnectorType;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.dto.ErpConnectorDTO;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineTemplateDTO;
import com.anomaly.detection.tenant.dto.TenantDefaultStatusDTO;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Service
public class ErpConnectorDtoMapper {

    private final TenantErpConnectionRepository tenantErpConnectionRepository;
    private final ObjectMapper objectMapper;

    public ErpConnectorDtoMapper(TenantErpConnectionRepository tenantErpConnectionRepository,
                                 ObjectMapper objectMapper) {
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
        this.objectMapper = objectMapper;
    }

    ErpConnector createEntity(ErpConnectorDTO dto) {
        ErpConnector entity = new ErpConnector();
        entity.setName(dto.getName());
        entity.setConnectorType(dto.getConnectorType() != null ? dto.getConnectorType() : ConnectorType.ERP);
        entity.setAuthType(dto.getAuthType());
        entity.setStatus(ConnectorStatus.ACTIVE);
        entity.setPublicKey(dto.getPublicKey());
        entity.setColor(dto.getColor());
        entity.setLogo(dto.getLogo());
        entity.setJdbcUrl(dto.getJdbcUrl());
        entity.setJdbcUsername(dto.getJdbcUsername());
        entity.setJdbcPassword(dto.getJdbcPassword());
        entity.setJdbcDriverClassName(dto.getJdbcDriverClassName());
        entity.setApiEndpoint(dto.getApiEndpoint());
        entity.setApiAuthHeader(dto.getApiAuthHeader());
        entity.setApiAuthToken(dto.getApiAuthToken());
        write(dto.getSchemaTables(), entity::setSchemaTablesJson);
        write(dto.getSchemaJoins(), entity::setSchemaJoinsJson);
        write(dto.getSchemaConditions(), entity::setSchemaConditionsJson);
        write(dto.getFieldMapping(), entity::setFieldMappingJson);
        write(dto.getExtraFields(), entity::setExtraFieldsJson);
        entity.setImportStatusColumn(dto.getImportStatusColumn());
        write(dto.getImportStatuses(), entity::setImportStatusesJson);
        write(dto.getProvisionalStatuses(), entity::setProvisionalStatusesJson);
        write(dto.getFinalStatuses(), entity::setFinalStatusesJson);
        entity.setMappingLocked(Boolean.TRUE.equals(dto.getMappingLocked()));
        entity.setDescription(dto.getDescription());
        entity.setConnectionType(dto.getConnectionType());
        write(dto.getPipelineTemplates(), entity::setPipelineTemplatesJson);
        write(dto.getBudgetTemplate(), entity::setBudgetTemplateJson);
        write(dto.getWidgetConfig(), entity::setWidgetConfigJson);
        write(dto.getAuthConfig(), entity::setAuthConfigJson);
        write(dto.getTenantDefaults(), entity::setTenantDefaultsJson);
        return entity;
    }

    void updateEntity(ErpConnector entity, ErpConnectorDTO dto) {
        updateIdentity(entity, dto);
        updateConnection(entity, dto);
        updateSchema(entity, dto);
        updateImportSettings(entity, dto);
        updateTemplates(entity, dto);
    }

    private void updateIdentity(ErpConnector entity, ErpConnectorDTO dto) {
        if (dto.getName() != null) entity.setName(dto.getName());
        if (dto.getConnectorType() != null) entity.setConnectorType(dto.getConnectorType());
        if (dto.getAuthType() != null) entity.setAuthType(dto.getAuthType());
        if (dto.getStatus() != null) entity.setStatus(dto.getStatus());
        if (dto.getPublicKey() != null) entity.setPublicKey(dto.getPublicKey());
        if (dto.getColor() != null) entity.setColor(dto.getColor());
        if (dto.getLogo() != null) entity.setLogo(dto.getLogo());
        if (dto.getMappingLocked() != null) entity.setMappingLocked(dto.getMappingLocked());
        if (dto.getDescription() != null) entity.setDescription(dto.getDescription());
        if (dto.getConnectionType() != null) entity.setConnectionType(dto.getConnectionType());
    }

    private void updateConnection(ErpConnector entity, ErpConnectorDTO dto) {
        if (dto.getJdbcUrl() != null) entity.setJdbcUrl(dto.getJdbcUrl());
        if (dto.getJdbcUsername() != null) entity.setJdbcUsername(dto.getJdbcUsername());
        if (dto.getJdbcPassword() != null) entity.setJdbcPassword(dto.getJdbcPassword());
        if (dto.getJdbcDriverClassName() != null) entity.setJdbcDriverClassName(dto.getJdbcDriverClassName());
        if (dto.getApiEndpoint() != null) entity.setApiEndpoint(dto.getApiEndpoint());
        if (dto.getApiAuthHeader() != null) entity.setApiAuthHeader(dto.getApiAuthHeader());
        if (dto.getApiAuthToken() != null) entity.setApiAuthToken(dto.getApiAuthToken());
    }

    private void updateSchema(ErpConnector entity, ErpConnectorDTO dto) {
        if (dto.getSchemaTables() != null) write(dto.getSchemaTables(), entity::setSchemaTablesJson);
        if (dto.getSchemaJoins() != null) write(dto.getSchemaJoins(), entity::setSchemaJoinsJson);
        if (dto.getSchemaConditions() != null) write(dto.getSchemaConditions(), entity::setSchemaConditionsJson);
        if (dto.getFieldMapping() != null) write(dto.getFieldMapping(), entity::setFieldMappingJson);
        if (dto.getExtraFields() != null) write(dto.getExtraFields(), entity::setExtraFieldsJson);
    }

    private void updateImportSettings(ErpConnector entity, ErpConnectorDTO dto) {
        if (dto.getImportStatusColumn() != null) entity.setImportStatusColumn(dto.getImportStatusColumn());
        if (dto.getImportStatuses() != null) write(dto.getImportStatuses(), entity::setImportStatusesJson);
        if (dto.getProvisionalStatuses() != null) write(dto.getProvisionalStatuses(), entity::setProvisionalStatusesJson);
        if (dto.getFinalStatuses() != null) write(dto.getFinalStatuses(), entity::setFinalStatusesJson);
    }

    private void updateTemplates(ErpConnector entity, ErpConnectorDTO dto) {
        if (dto.getPipelineTemplates() != null) write(dto.getPipelineTemplates(), entity::setPipelineTemplatesJson);
        if (dto.getBudgetTemplate() != null) write(dto.getBudgetTemplate(), entity::setBudgetTemplateJson);
        if (dto.getWidgetConfig() != null) write(dto.getWidgetConfig(), entity::setWidgetConfigJson);
        if (dto.getAuthConfig() != null) write(dto.getAuthConfig(), entity::setAuthConfigJson);
        if (dto.getTenantDefaults() != null) write(dto.getTenantDefaults(), entity::setTenantDefaultsJson);
    }

    ErpConnectorDTO toDTO(ErpConnector entity) {
        ErpConnectorDTO dto = new ErpConnectorDTO();
        dto.setId(entity.getId());
        dto.setName(entity.getName());
        dto.setConnectorType(entity.getConnectorType());
        dto.setAuthType(entity.getAuthType());
        dto.setStatus(entity.getStatus());
        dto.setPublicKey(entity.getPublicKey());
        dto.setColor(entity.getColor());
        dto.setLogo(entity.getLogo());
        dto.setCreatedAt(entity.getCreatedAt());
        long count = tenantErpConnectionRepository.countByConnectorId(entity.getId());
        dto.setTenantCount((int) count);
        dto.setFamilyKey(entity.getFamilyKey());
        dto.setJdbcUrl(entity.getJdbcUrl());
        dto.setJdbcUsername(entity.getJdbcUsername());
        dto.setJdbcPassword(entity.getJdbcPassword());
        dto.setJdbcDriverClassName(entity.getJdbcDriverClassName());
        dto.setApiEndpoint(entity.getApiEndpoint());
        dto.setApiAuthHeader(entity.getApiAuthHeader());
        dto.setApiAuthToken(entity.getApiAuthToken());
        read(entity.getSchemaTablesJson(), new TypeReference<>() {}, dto::setSchemaTables);
        read(entity.getSchemaJoinsJson(), new TypeReference<>() {}, dto::setSchemaJoins);
        read(entity.getSchemaConditionsJson(), new TypeReference<>() {}, dto::setSchemaConditions);
        read(entity.getFieldMappingJson(), FieldMappingDTO.class, dto::setFieldMapping);
        read(entity.getExtraFieldsJson(), new TypeReference<>() {}, dto::setExtraFields);
        dto.setImportStatusColumn(entity.getImportStatusColumn());
        read(entity.getImportStatusesJson(), new TypeReference<>() {}, dto::setImportStatuses);
        read(entity.getProvisionalStatusesJson(), new TypeReference<>() {}, dto::setProvisionalStatuses);
        read(entity.getFinalStatusesJson(), new TypeReference<>() {}, dto::setFinalStatuses);
        dto.setMappingLocked(entity.getMappingLocked());
        dto.setDescription(entity.getDescription());
        dto.setConnectionType(entity.getConnectionType());
        read(entity.getPipelineTemplatesJson(), new TypeReference<Map<String, PipelineTemplateDTO>>() {}, dto::setPipelineTemplates);
        read(entity.getBudgetTemplateJson(), BudgetTemplateDTO.class, dto::setBudgetTemplate);
        read(entity.getTenantDefaultsJson(), new TypeReference<Map<String, TenantDefaultStatusDTO>>() {}, dto::setTenantDefaults);
        read(entity.getWidgetConfigJson(), new TypeReference<Map<String, Object>>() {}, dto::setWidgetConfig);
        read(entity.getAuthConfigJson(), new TypeReference<Map<String, Object>>() {}, dto::setAuthConfig);
        return dto;
    }

    private void write(Object value, java.util.function.Consumer<String> setter) {
        try {
            if (value != null) setter.accept(objectMapper.writeValueAsString(value));
        } catch (Exception _) { /* malformed JSON column; leave the target property unset */ }
    }

    private <T> void read(String json, TypeReference<T> type, java.util.function.Consumer<T> setter) {
        try {
            if (json != null) setter.accept(objectMapper.readValue(json, type));
        } catch (Exception _) { /* malformed JSON column; leave the target property unset */ }
    }

    private <T> void read(String json, Class<T> type, java.util.function.Consumer<T> setter) {
        try {
            if (json != null) setter.accept(objectMapper.readValue(json, type));
        } catch (Exception _) { /* malformed JSON column; leave the target property unset */ }
    }
}
