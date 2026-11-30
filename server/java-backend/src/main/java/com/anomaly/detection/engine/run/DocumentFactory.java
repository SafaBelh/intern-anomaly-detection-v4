package com.anomaly.detection.engine.run;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.mapper.DocumentMapper;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Component
public class DocumentFactory {

    private static final Logger log = LoggerFactory.getLogger(DocumentFactory.class);

    private final DocumentMapper documentMapper;
    private final ObjectMapper objectMapper;
    private final PipelineRepository pipelineRepository;
    private final DocumentRepository documentRepository;

    public DocumentFactory(DocumentMapper documentMapper,
                           ObjectMapper objectMapper,
                           PipelineRepository pipelineRepository,
                           DocumentRepository documentRepository) {
        this.documentMapper = documentMapper;
        this.objectMapper = objectMapper;
        this.pipelineRepository = pipelineRepository;
        this.documentRepository = documentRepository;
    }

    public Document saveDocumentWithStatus(DocumentDTO dto, UUID pipelineId, UUID tenantId,
                                           String createdBy, DocumentStatus status, String ignoreReason, boolean isFinal) {
        Document entity = buildDocumentEntity(dto, pipelineId, tenantId, createdBy, status, ignoreReason, isFinal);
        return documentRepository.save(entity);
    }

    public Document buildDocumentEntity(DocumentDTO dto, UUID pipelineId, UUID tenantId,
                                        String createdBy, DocumentStatus status, String ignoreReason, boolean isFinal) {
        return buildDocumentEntity(dto, pipelineRepository.findById(pipelineId).orElse(null), tenantId, createdBy, status, ignoreReason, isFinal);
    }

    public Document buildDocumentEntity(DocumentDTO dto, Pipeline pipeline, UUID tenantId,
                                         String createdBy, DocumentStatus status, String ignoreReason, boolean isFinal) {
        Document entity = documentMapper.toEntity(dto);
        UUID pipelineId = pipeline != null ? pipeline.getId() : null;
        entity.setTenantId(tenantId);
        entity.setPipelineId(pipelineId);
        entity.setCreatedBy(createdBy);
        entity.setStatus(status);
        entity.setFinal(isFinal);
        UUID connectorId = pipeline != null ? pipeline.getConnectorId() : TenantContext.getConnectorId();
        String externalId = pipeline != null ? pipeline.getExternalId() : TenantContext.getExternalId();
        if (connectorId != null) entity.setConnectorId(connectorId);
        if (externalId != null) entity.setExternalId(externalId);

        entity.setSourceStatus(dto.getSourceStatus());
        entity.setReceivedDate(dto.getReceivedDate());
        entity.setValidationDate(dto.getValidationDate());
        entity.setSource(dto.getSource());

        if (ignoreReason != null) {
            entity.setIgnored(true);
            entity.setIgnoreReason(ignoreReason);
        }
        if (dto.getExtraFields() != null && !dto.getExtraFields().isEmpty()) {
            entity.setExtraData(writeExtraData(dto));
        }
        return entity;
    }

    public void applyDto(Document entity, DocumentDTO dto) {
        entity.setGroupKey(dto.getGroupKey());
        entity.setGroupLabel(dto.getGroupLabel());
        entity.setSourceKey(dto.getSourceKey());
        entity.setBudgetAxisKey(dto.getBudgetAxisKey());
        entity.setAmount(dto.getAmount());
        entity.setDate(dto.getDate());
        entity.setSourceStatus(dto.getSourceStatus());
        entity.setReceivedDate(dto.getReceivedDate());
        entity.setValidationDate(dto.getValidationDate());
        entity.setSource(dto.getSource());
        entity.setExtraData(writeExtraData(dto));
    }

    private String writeExtraData(DocumentDTO dto) {
        if (dto.getExtraFields() == null || dto.getExtraFields().isEmpty()) return null;
        try {
            return objectMapper.writeValueAsString(dto.getExtraFields());
        } catch (Exception _) {
            log.warn("Could not serialize extra_data for Document groupKey={}", dto.getGroupKey());
            return null;
        }
    }
}
