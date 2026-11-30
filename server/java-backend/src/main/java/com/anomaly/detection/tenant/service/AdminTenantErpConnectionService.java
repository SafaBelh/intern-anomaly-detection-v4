package com.anomaly.detection.tenant.service;

import com.anomaly.detection.tenant.dto.BulkTenantErpConnectionRequest;
import com.anomaly.detection.tenant.dto.BulkTenantErpConnectionResponse;
import com.anomaly.detection.tenant.dto.TenantErpConnectionDTO;
import com.anomaly.detection.alert.entity.Alert;
import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.feedback.repository.FeedbackRepository;
import com.anomaly.detection.budget.repository.BudgetAllocationRepository;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRun;
import com.anomaly.detection.pipeline.repository.PipelineRunLogRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import com.anomaly.detection.pipeline.service.PipelineSchedulerManager;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.common.exception.ConflictException;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import com.anomaly.detection.tenant.repository.TenantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class AdminTenantErpConnectionService {

    private static final String CONNECTION_NOT_FOUND_PREFIX = "Connection not found: ";

    private final TenantErpConnectionRepository repository;
    private final TenantRepository tenantRepository;
    private final ErpConnectorRepository erpConnectorRepository;
    private final PipelineRepository pipelineRepository;
    private final PipelineSchedulerManager pipelineSchedulerManager;
    private final PipelineRunRepository pipelineRunRepository;
    private final PipelineRunLogRepository pipelineRunLogRepository;
    private final DocumentRepository documentRepository;
    private final AnomalyRepository anomalyRepository;
    private final AlertRepository alertRepository;
    private final FeedbackRepository feedbackRepository;
    private final SeriesRepository seriesRepository;
    private final BudgetAllocationRepository budgetAllocationRepository;
    private final ObjectMapper objectMapper;

    public AdminTenantErpConnectionService(TenantErpConnectionRepository repository,
                                            TenantRepository tenantRepository,
                                            ErpConnectorRepository erpConnectorRepository,
                                            PipelineRepository pipelineRepository,
                                            PipelineSchedulerManager pipelineSchedulerManager,
                                            PipelineRunRepository pipelineRunRepository,
                                            PipelineRunLogRepository pipelineRunLogRepository,
                                            DocumentRepository documentRepository,
                                            AnomalyRepository anomalyRepository,
                                            AlertRepository alertRepository,
                                            FeedbackRepository feedbackRepository,
                                            SeriesRepository seriesRepository,
                                            BudgetAllocationRepository budgetAllocationRepository,
                                            ObjectMapper objectMapper) {
        this.pipelineRepository = pipelineRepository;
        this.pipelineSchedulerManager = pipelineSchedulerManager;
        this.pipelineRunRepository = pipelineRunRepository;
        this.pipelineRunLogRepository = pipelineRunLogRepository;
        this.documentRepository = documentRepository;
        this.anomalyRepository = anomalyRepository;
        this.alertRepository = alertRepository;
        this.feedbackRepository = feedbackRepository;
        this.seriesRepository = seriesRepository;
        this.budgetAllocationRepository = budgetAllocationRepository;
        this.repository = repository;
        this.tenantRepository = tenantRepository;
        this.erpConnectorRepository = erpConnectorRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public com.anomaly.detection.tenant.dto.TenantSourceConnectionDTO getSourceConnection(UUID id) {
        TenantErpConnection entity = repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTION_NOT_FOUND_PREFIX + id));
        var dto = new com.anomaly.detection.tenant.dto.TenantSourceConnectionDTO();
        boolean enabled = entity.getSourceJdbcUrl() != null && !entity.getSourceJdbcUrl().isBlank();
        dto.setEnabled(enabled);
        dto.setJdbcUrl(entity.getSourceJdbcUrl());
        dto.setJdbcUsername(entity.getSourceJdbcUsername());
        dto.setHasPassword(entity.getSourceJdbcPassword() != null && !entity.getSourceJdbcPassword().isBlank());
        return dto;
    }

    @Transactional
    public com.anomaly.detection.tenant.dto.TenantSourceConnectionDTO updateSourceConnection(
            UUID id, com.anomaly.detection.tenant.dto.TenantSourceConnectionDTO dto) {
        TenantErpConnection entity = repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTION_NOT_FOUND_PREFIX + id));
        boolean clearing = dto == null || !dto.isEnabled() || dto.getJdbcUrl() == null || dto.getJdbcUrl().isBlank();
        if (clearing) {
            entity.setSourceJdbcUrl(null);
            entity.setSourceJdbcUsername(null);
            entity.setSourceJdbcPassword(null);
        } else {
            entity.setSourceJdbcUrl(dto.getJdbcUrl().trim());
            entity.setSourceJdbcUsername(dto.getJdbcUsername());
            if (dto.getJdbcPassword() != null && !dto.getJdbcPassword().isBlank()) {
                entity.setSourceJdbcPassword(dto.getJdbcPassword());
            }
        }
        repository.save(entity);
        return getSourceConnection(id);
    }

    @Transactional
    public TenantErpConnectionDTO create(UUID tenantId, UUID connectorId, String externalId) {
        return create(tenantId, connectorId, externalId, null, null, null, true);
    }

    @Transactional
    public TenantErpConnectionDTO create(UUID tenantId, UUID connectorId, String externalId,
                                        String tenantExternalLabel, String notes,
                                        String processedTemplatesJson, Boolean active) {
        if (!tenantRepository.existsById(tenantId)) {
            throw new IllegalArgumentException("Tenant not found: " + tenantId);
        }
        if (!erpConnectorRepository.existsById(connectorId)) {
            throw new IllegalArgumentException("Connector not found: " + connectorId);
        }
        if (repository.findByTenantIdAndConnectorId(tenantId, connectorId).isPresent()) {
            throw new IllegalArgumentException("Connection already exists for this tenant and connector");
        }
        if (repository.existsByConnectorIdAndExternalId(connectorId, externalId)) {
            throw new ConflictException("External ID '" + externalId + "' already in use for this connector");
        }
        TenantErpConnection entity = new TenantErpConnection();
        entity.setTenantId(tenantId);
        entity.setConnectorId(connectorId);
        entity.setExternalId(externalId);
        entity.setTenantExternalLabel(tenantExternalLabel);
        entity.setNotes(notes);
        entity.setProcessedTemplatesJson(processedTemplatesJson);
        entity.setActive(!Boolean.FALSE.equals(active));
        entity.setActivationStatus("NOT_STARTED");
        TenantErpConnection saved = repository.save(entity);
        return enrichDTO(toDTO(saved));
    }

    @Transactional(readOnly = true)
    public List<TenantErpConnectionDTO> getAll(UUID tenantId, UUID connectorId) {
        List<TenantErpConnection> connections;
        if (tenantId != null && connectorId != null) {
            connections = repository.findByTenantIdAndConnectorId(tenantId, connectorId)
                .map(List::of)
                .orElseGet(List::of);
        } else if (tenantId != null) {
            connections = repository.findByTenantId(tenantId);
        } else if (connectorId != null) {
            connections = repository.findByConnectorId(connectorId);
        } else {
            connections = repository.findAll();
        }
        return connections.stream()
            .map(this::toDTO)
            .map(this::enrichDTO)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<TenantErpConnectionDTO> getAllForTenant(UUID tenantId) {
        return getAll(tenantId, null);
    }

    @Transactional(readOnly = true)
    public TenantErpConnectionDTO getById(UUID id) {
        TenantErpConnection entity = repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTION_NOT_FOUND_PREFIX + id));
        return enrichDTO(toDTO(entity));
    }

    @Transactional
    public TenantErpConnectionDTO update(UUID id, Boolean active, String notes, String externalId) {
        return update(id, active, notes, externalId, null, null);
    }

    @Transactional
    public TenantErpConnectionDTO update(UUID id, Boolean active, String notes, String externalId,
                                         String tenantExternalLabel, String processedTemplatesJson) {
        TenantErpConnection entity = repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTION_NOT_FOUND_PREFIX + id));
        if (active != null) entity.setActive(active);
        if (notes != null) entity.setNotes(notes);
        if (externalId != null) entity.setExternalId(externalId);
        if (tenantExternalLabel != null) entity.setTenantExternalLabel(tenantExternalLabel);
        if (processedTemplatesJson != null) entity.setProcessedTemplatesJson(processedTemplatesJson);
        TenantErpConnection saved = repository.save(entity);
        return enrichDTO(toDTO(saved));
    }

    @Transactional
    public void delete(UUID id) {
        TenantErpConnection entity = repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTION_NOT_FOUND_PREFIX + id));
        List<Pipeline> pipelines = pipelineRepository.findAllByTenantIdAndConnectorId(
            entity.getTenantId(), entity.getConnectorId());
        for (Pipeline pipeline : pipelines) {
            deleteMaterializedPipeline(entity.getTenantId(), pipeline);
        }
        budgetAllocationRepository.deleteAllByTenantIdAndConnectorIdAndExternalId(
            entity.getTenantId(), entity.getConnectorId(), entity.getExternalId());
        repository.delete(entity);
    }

    private void deleteMaterializedPipeline(UUID tenantId, Pipeline pipeline) {
        UUID pipelineId = pipeline.getId();
        pipelineSchedulerManager.unschedulePipeline(pipelineId);

        for (Alert alert : alertRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId)) {
            feedbackRepository.deleteAllByTenantIdAndAlertId(tenantId, alert.getId());
        }
        alertRepository.deleteAllByTenantIdAndPipelineId(tenantId, pipelineId);

        for (Document document : documentRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId)) {
            anomalyRepository.deleteAllByTenantIdAndDocumentId(tenantId, document.getId());
        }
        for (Series series : seriesRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId)) {
            anomalyRepository.deleteAllByTenantIdAndSeriesId(tenantId, series.getId());
        }
        documentRepository.deleteAllByTenantIdAndPipelineId(tenantId, pipelineId);
        seriesRepository.deleteAllByPipelineIdAndTenantId(pipelineId, tenantId);

        for (PipelineRun run : pipelineRunRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId)) {
            pipelineRunLogRepository.deleteAllByRunIdAndTenantId(run.getId(), tenantId);
        }
        pipelineRunRepository.deleteAllByTenantIdAndPipelineId(tenantId, pipelineId);
        pipelineRepository.deleteByIdAndTenantId(pipelineId, tenantId);
    }

    @Transactional
    public TenantErpConnectionDTO markActivationStarted(UUID id, UUID activationJobId) {
        TenantErpConnection entity = repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException(CONNECTION_NOT_FOUND_PREFIX + id));
        entity.setActivationStatus("PENDING");
        entity.setLastActivationJobId(activationJobId);
        entity.setLastSyncedAt(java.time.Instant.now());
        return enrichDTO(toDTO(repository.save(entity)));
    }

    @Transactional
    public void markProcessedTemplate(UUID tenantId, UUID connectorId, String templateKey) {
        TenantErpConnection entity = repository.findByTenantIdAndConnectorId(tenantId, connectorId)
            .orElse(null);
        if (entity == null || templateKey == null || templateKey.isBlank()) return;
        java.util.LinkedHashSet<String> processed = new java.util.LinkedHashSet<>();
        if (entity.getProcessedTemplatesJson() != null && !entity.getProcessedTemplatesJson().isBlank()) {
            try {
                String raw = entity.getProcessedTemplatesJson().trim();
                if (raw.startsWith("[")) {
                    String body = raw.substring(1, raw.length() - 1).trim();
                    if (!body.isBlank()) for (String item : body.split(",")) processed.add(item.replace("\"", "").trim());
                }
            } catch (Exception _) { /* malformed processed-templates JSON; leave list empty */ }
        }
        processed.add(templateKey);
        entity.setProcessedTemplatesJson(processed.stream().map(s -> "\"" + s.replace("\"", "") + "\"").collect(java.util.stream.Collectors.joining(",", "[", "]")));
        entity.setLastSyncedAt(java.time.Instant.now());
        repository.save(entity);
    }

    @Transactional
    public void markActivationFinished(UUID tenantId, UUID connectorId, String status) {
        TenantErpConnection entity = repository.findByTenantIdAndConnectorId(tenantId, connectorId)
            .orElse(null);
        if (entity == null) return;
        entity.setActivationStatus(status);
        entity.setLastSyncedAt(java.time.Instant.now());
        repository.save(entity);
    }

    private void applySourceDb(TenantErpConnection entity, BulkTenantErpConnectionRequest.Mapping mapping) {
        if (mapping.getSourceJdbcUrl() != null && !mapping.getSourceJdbcUrl().isBlank()) {
            entity.setSourceJdbcUrl(mapping.getSourceJdbcUrl().trim());
            entity.setSourceJdbcUsername(mapping.getSourceJdbcUsername());
            entity.setSourceJdbcPassword(mapping.getSourceJdbcPassword());
        }
    }

    private String writeOverrides(java.util.Map<String, java.util.List<String>> overrides) {
        if (overrides == null || overrides.isEmpty()) return null;
        java.util.Map<String, java.util.List<String>> clean = new java.util.LinkedHashMap<>();
        overrides.forEach((k, v) -> { if (v != null && !v.isEmpty()) clean.put(k, v); });
        if (clean.isEmpty()) return null;
        try {
            return objectMapper.writeValueAsString(clean);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid groupByOverrides payload: " + e.getMessage());
        }
    }

    @Transactional
    public BulkTenantErpConnectionResponse createBulk(BulkTenantErpConnectionRequest request) {
        UUID connectorId = request.getConnectorId();
        if (!erpConnectorRepository.existsById(connectorId)) {
            throw new IllegalArgumentException("Connector not found: " + connectorId);
        }

        List<TenantErpConnectionDTO> created = new ArrayList<>();
        List<BulkTenantErpConnectionResponse.FailedMapping> failed = new ArrayList<>();

        for (BulkTenantErpConnectionRequest.Mapping mapping : request.getMappings()) {
            try {
                created.add(processBulkMapping(connectorId, mapping));
            } catch (Exception e) {
                BulkTenantErpConnectionResponse.FailedMapping fm = new BulkTenantErpConnectionResponse.FailedMapping();
                fm.setTenantId(mapping.getTenantId());
                fm.setExternalId(mapping.getExternalId());
                fm.setReason(e.getMessage());
                failed.add(fm);
            }
        }

        BulkTenantErpConnectionResponse response = new BulkTenantErpConnectionResponse();
        response.setCreated(created);
        response.setFailed(failed);
        response.setTotalRequested(request.getMappings().size());
        response.setTotalCreated(created.size());
        response.setTotalFailed(failed.size());
        return response;
    }

    private TenantErpConnectionDTO processBulkMapping(UUID connectorId, BulkTenantErpConnectionRequest.Mapping mapping) {
        if (!tenantRepository.existsById(mapping.getTenantId())) {
            throw new IllegalArgumentException("Tenant not found: " + mapping.getTenantId());
        }
        TenantErpConnection existing = repository
                .findByTenantIdAndConnectorId(mapping.getTenantId(), connectorId).orElse(null);
        if (existing != null) return updateExistingBulkMapping(existing, mapping);
        if (repository.existsByConnectorIdAndExternalId(connectorId, mapping.getExternalId())) {
            throw new ConflictException("External ID '" + mapping.getExternalId() + "' already in use for this connector");
        }
        return createBulkMapping(connectorId, mapping);
    }

    private TenantErpConnectionDTO updateExistingBulkMapping(TenantErpConnection existing,
            BulkTenantErpConnectionRequest.Mapping mapping) {
        if (!existing.getExternalId().equals(mapping.getExternalId())) {
            throw new IllegalArgumentException("Connection already exists for tenant "
                    + mapping.getTenantId() + " with a different external id");
        }
        if (mapping.getTenantExternalLabel() != null) existing.setTenantExternalLabel(mapping.getTenantExternalLabel());
        if (mapping.getActive() != null) existing.setActive(mapping.getActive());
        existing.setGroupByOverridesJson(writeOverrides(mapping.getGroupByOverrides()));
        applySourceDb(existing, mapping);
        return enrichDTO(toDTO(repository.save(existing)));
    }

    private TenantErpConnectionDTO createBulkMapping(UUID connectorId, BulkTenantErpConnectionRequest.Mapping mapping) {
        TenantErpConnection entity = new TenantErpConnection();
        entity.setTenantId(mapping.getTenantId());
        entity.setConnectorId(connectorId);
        entity.setExternalId(mapping.getExternalId());
        entity.setTenantExternalLabel(mapping.getTenantExternalLabel());
        entity.setActive(!Boolean.FALSE.equals(mapping.getActive()));
        entity.setNotes(mapping.getNotes());
        entity.setProcessedTemplatesJson(mapping.getProcessedTemplatesJson());
        entity.setGroupByOverridesJson(writeOverrides(mapping.getGroupByOverrides()));
        applySourceDb(entity, mapping);
        entity.setActivationStatus("NOT_STARTED");
        return enrichDTO(toDTO(repository.save(entity)));
    }

    private TenantErpConnectionDTO enrichDTO(TenantErpConnectionDTO dto) {
        erpConnectorRepository.findById(dto.getConnectorId()).ifPresent(connector -> {
            dto.setConnectorName(connector.getName());
            dto.setConnectorColor(connector.getColor());
            dto.setConnectorLogo(connector.getLogo());
            dto.setConnectorType(connector.getConnectorType());
        });
        return dto;
    }

    private TenantErpConnectionDTO toDTO(TenantErpConnection entity) {
        TenantErpConnectionDTO dto = new TenantErpConnectionDTO();
        dto.setId(entity.getId());
        dto.setTenantId(entity.getTenantId());
        dto.setConnectorId(entity.getConnectorId());
        dto.setExternalId(entity.getExternalId());
        dto.setActive(entity.getActive());
        dto.setNotes(entity.getNotes());
        dto.setTenantExternalLabel(entity.getTenantExternalLabel());
        dto.setActivationStatus(entity.getActivationStatus());
        dto.setLastActivationJobId(entity.getLastActivationJobId());
        dto.setLastSyncedAt(entity.getLastSyncedAt());
        dto.setProcessedTemplatesJson(entity.getProcessedTemplatesJson());
        dto.setCreatedAt(entity.getCreatedAt());
        return dto;
    }
}
