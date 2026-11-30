package com.anomaly.detection.document.service;

import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.mapper.DocumentMapper;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.enums.RecordType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentMapper documentMapper;
    private final com.anomaly.detection.series.repository.AnomalyRepository anomalyRepository;

    public DocumentService(DocumentRepository documentRepository,
                          DocumentMapper documentMapper,
                          com.anomaly.detection.series.repository.AnomalyRepository anomalyRepository) {
        this.documentRepository = documentRepository;
        this.documentMapper = documentMapper;
        this.anomalyRepository = anomalyRepository;
    }

    private Page<DocumentDTO> withAnomalyScores(UUID tenantId, Page<Document> documents) {
        Page<DocumentDTO> dtos = documents.map(documentMapper::toDTO);
        List<UUID> anomalyDocumentIds = dtos.getContent().stream()
                .filter(d -> d.getStatus() == DocumentStatus.ANOMALY && d.getId() != null)
                .map(DocumentDTO::getId)
                .toList();
        if (anomalyDocumentIds.isEmpty()) return dtos;
        Map<UUID, com.anomaly.detection.series.entity.Anomaly> byDocument =
                anomalyRepository.findAllByTenantIdAndDocumentIdIn(tenantId, anomalyDocumentIds).stream()
                        .collect(Collectors.toMap(com.anomaly.detection.series.entity.Anomaly::getDocumentId, a -> a, (a, b) -> a));
        dtos.getContent().forEach(d -> {
            com.anomaly.detection.series.entity.Anomaly a = byDocument.get(d.getId());
            if (a != null) {
                d.setScore(a.getScore());
                d.setSeverity(a.getSeverity());
                d.setAnomalyType(a.getAnomalyType());
                d.setExplanation(a.getExplanation());
                d.setReferenceMu(a.getReferenceMu());
                d.setMaxAcceptable(a.getMaxAcceptable());
            }
        });
        return dtos;
    }

    @Transactional(readOnly = true)
    public Page<DocumentDTO> getDocumentsByTenant(UUID tenantId, UUID pipelineId, DocumentStatus status,
                                                  RecordType recordType, String budgetAxisKey, Pageable pageable) {
        String axisKey = budgetAxisKey != null && !budgetAxisKey.isBlank() ? budgetAxisKey.trim() : null;
        Page<Document> documents = TenantContext.getExternalId() != null
                ? documentRepository.findPageByTenantConnectorFilters(tenantId, TenantContext.getConnectorId(),
                        TenantContext.getExternalId(), pipelineId, status, recordType, axisKey, pageable)
                : documentRepository.findPageByTenantFilters(tenantId, pipelineId, status, recordType, axisKey, pageable);
        return withAnomalyScores(tenantId, documents);
    }

    @Transactional(readOnly = true)
    public DocumentDTO getDocumentById(UUID tenantId, UUID documentId) {
        Document document;
        if (TenantContext.getExternalId() != null) {
            document = documentRepository.findByIdAndTenantIdAndConnectorIdAndExternalId(
                    documentId, tenantId, TenantContext.getConnectorId(), TenantContext.getExternalId())
                    .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));
        } else {
            document = documentRepository.findByIdAndTenantId(documentId, tenantId)
                    .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));
        }
        return documentMapper.toDTO(document);
    }

    @Transactional(readOnly = true)
    public Map<String, Long> getDocumentStatusSummary(UUID tenantId, UUID pipelineId) {
        long total;
        long active;
        long noise;
        long dup;
        long skipped;
        long unmatched;
        long treated;

        if (TenantContext.getExternalId() != null) {
            UUID connectorId = TenantContext.getConnectorId();
            String externalId = TenantContext.getExternalId();
            if (pipelineId == null) {
                total   = documentRepository.countByTenantIdAndConnectorIdAndExternalId(tenantId, connectorId, externalId);
                active  = documentRepository.countByTenantIdAndConnectorIdAndExternalIdAndStatus(tenantId, connectorId, externalId, DocumentStatus.ACTIVE);
                noise   = documentRepository.countByTenantIdAndConnectorIdAndExternalIdAndStatus(tenantId, connectorId, externalId, DocumentStatus.NOISE);
                dup     = documentRepository.countByTenantIdAndConnectorIdAndExternalIdAndStatus(tenantId, connectorId, externalId, DocumentStatus.DUPLICATE);
                skipped = documentRepository.countByTenantIdAndConnectorIdAndExternalIdAndStatus(tenantId, connectorId, externalId, DocumentStatus.SKIPPED);
                unmatched = documentRepository.countByTenantIdAndConnectorIdAndExternalIdAndStatus(tenantId, connectorId, externalId, DocumentStatus.UNMATCHED);
                treated   = documentRepository.countByTenantIdAndConnectorIdAndExternalIdAndStatus(tenantId, connectorId, externalId, DocumentStatus.TREATED);
            } else {
                total   = documentRepository.countByTenantIdAndPipelineIdAndConnectorIdAndExternalId(tenantId, pipelineId, connectorId, externalId);
                active  = documentRepository.countByTenantIdAndPipelineIdAndConnectorIdAndExternalIdAndStatus(tenantId, pipelineId, connectorId, externalId, DocumentStatus.ACTIVE);
                noise   = documentRepository.countByTenantIdAndPipelineIdAndConnectorIdAndExternalIdAndStatus(tenantId, pipelineId, connectorId, externalId, DocumentStatus.NOISE);
                dup     = documentRepository.countByTenantIdAndPipelineIdAndConnectorIdAndExternalIdAndStatus(tenantId, pipelineId, connectorId, externalId, DocumentStatus.DUPLICATE);
                skipped = documentRepository.countByTenantIdAndPipelineIdAndConnectorIdAndExternalIdAndStatus(tenantId, pipelineId, connectorId, externalId, DocumentStatus.SKIPPED);
                unmatched = documentRepository.countByTenantIdAndPipelineIdAndConnectorIdAndExternalIdAndStatus(tenantId, pipelineId, connectorId, externalId, DocumentStatus.UNMATCHED);
                treated   = documentRepository.countByTenantIdAndPipelineIdAndConnectorIdAndExternalIdAndStatus(tenantId, pipelineId, connectorId, externalId, DocumentStatus.TREATED);
            }
        } else if (pipelineId == null) {
            total   = documentRepository.countByTenantId(tenantId);
            active  = documentRepository.countByTenantIdAndStatus(tenantId, DocumentStatus.ACTIVE);
            noise   = documentRepository.countByTenantIdAndStatus(tenantId, DocumentStatus.NOISE);
            dup     = documentRepository.countByTenantIdAndStatus(tenantId, DocumentStatus.DUPLICATE);
            skipped = documentRepository.countByTenantIdAndStatus(tenantId, DocumentStatus.SKIPPED);
            unmatched = documentRepository.countByTenantIdAndStatus(tenantId, DocumentStatus.UNMATCHED);
            treated   = documentRepository.countByTenantIdAndStatus(tenantId, DocumentStatus.TREATED);
        } else {
            total   = documentRepository.countByTenantIdAndPipelineId(tenantId, pipelineId);
            active  = documentRepository.countByTenantIdAndPipelineIdAndStatus(tenantId, pipelineId, DocumentStatus.ACTIVE);
            noise   = documentRepository.countByTenantIdAndPipelineIdAndStatus(tenantId, pipelineId, DocumentStatus.NOISE);
            dup     = documentRepository.countByTenantIdAndPipelineIdAndStatus(tenantId, pipelineId, DocumentStatus.DUPLICATE);
            skipped = documentRepository.countByTenantIdAndPipelineIdAndStatus(tenantId, pipelineId, DocumentStatus.SKIPPED);
            unmatched = documentRepository.countByTenantIdAndPipelineIdAndStatus(tenantId, pipelineId, DocumentStatus.UNMATCHED);
            treated   = documentRepository.countByTenantIdAndPipelineIdAndStatus(tenantId, pipelineId, DocumentStatus.TREATED);
        }

        return Map.of(
                "total",     total,
                "ACTIVE",    active,
                "TREATED",   treated,
                "NOISE",     noise,
                "DUPLICATE", dup,
                "SKIPPED",   skipped,
                "UNMATCHED", unmatched
        );
    }

}
