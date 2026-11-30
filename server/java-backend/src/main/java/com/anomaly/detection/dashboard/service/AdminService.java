package com.anomaly.detection.dashboard.service;

import com.anomaly.detection.alert.dto.AlertDTO;
import com.anomaly.detection.feedback.dto.FeedbackDTO;
import com.anomaly.detection.document.dto.DocumentDTO;
import com.anomaly.detection.pipeline.dto.PipelineDTO;
import com.anomaly.detection.pipeline.dto.PipelineRunLogDTO;
import com.anomaly.detection.dashboard.dto.StatsDTO;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.alert.mapper.AlertMapper;
import com.anomaly.detection.feedback.mapper.FeedbackMapper;
import com.anomaly.detection.document.mapper.DocumentMapper;
import com.anomaly.detection.pipeline.mapper.PipelineMapper;
import com.anomaly.detection.pipeline.mapper.PipelineRunLogMapper;
import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.feedback.repository.FeedbackRepository;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunLogRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import com.anomaly.detection.tenant.repository.TenantRepository;
import com.anomaly.detection.common.exception.AlertNotFoundException;
import com.anomaly.detection.common.exception.DocumentNotFoundException;
import com.anomaly.detection.common.exception.PipelineNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.UUID;

@Service
public class AdminService {

    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    private final DocumentRepository documentRepository;
    private final AlertRepository alertRepository;
    private final FeedbackRepository feedbackRepository;
    private final PipelineRepository pipelineRepository;
    private final PipelineRunLogRepository pipelineRunLogRepository;
    private final PipelineRunRepository pipelineRunRepository;
    private final AnomalyRepository anomalyRepository;
    private final SeriesRepository seriesRepository;
    private final TenantRepository tenantRepository;
    private final ErpConnectorRepository erpConnectorRepository;
    private final DocumentMapper documentMapper;
    private final AlertMapper alertMapper;
    private final FeedbackMapper feedbackMapper;
    private final PipelineMapper pipelineMapper;
    private final PipelineRunLogMapper pipelineRunLogMapper;
    private final com.anomaly.detection.pipeline.mapper.PipelineRunMapper pipelineRunMapper;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    public AdminService(DocumentRepository documentRepository,
                        AlertRepository alertRepository,
                        FeedbackRepository feedbackRepository,
                        PipelineRepository pipelineRepository,
                        PipelineRunLogRepository pipelineRunLogRepository,
                        PipelineRunRepository pipelineRunRepository,
                        AnomalyRepository anomalyRepository,
                        SeriesRepository seriesRepository,
                        TenantRepository tenantRepository,
                        ErpConnectorRepository erpConnectorRepository,
                        DocumentMapper documentMapper,
                        AlertMapper alertMapper,
                        FeedbackMapper feedbackMapper,
                        PipelineMapper pipelineMapper,
                        PipelineRunLogMapper pipelineRunLogMapper,
                        com.anomaly.detection.pipeline.mapper.PipelineRunMapper pipelineRunMapper,
                        tools.jackson.databind.ObjectMapper objectMapper) {
        this.documentRepository = documentRepository;
        this.alertRepository = alertRepository;
        this.feedbackRepository = feedbackRepository;
        this.pipelineRepository = pipelineRepository;
        this.pipelineRunLogRepository = pipelineRunLogRepository;
        this.pipelineRunRepository = pipelineRunRepository;
        this.anomalyRepository = anomalyRepository;
        this.seriesRepository = seriesRepository;
        this.tenantRepository = tenantRepository;
        this.erpConnectorRepository = erpConnectorRepository;
        this.documentMapper = documentMapper;
        this.alertMapper = alertMapper;
        this.feedbackMapper = feedbackMapper;
        this.pipelineMapper = pipelineMapper;
        this.pipelineRunLogMapper = pipelineRunLogMapper;
        this.pipelineRunMapper = pipelineRunMapper;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Page<DocumentDTO> getAllDocuments(Pageable pageable) {
        return documentRepository.findAll(pageable)
                .map(documentMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public Page<DocumentDTO> getDocumentsByTenant(UUID tenantId, Pageable pageable) {
        return getDocumentsByTenant(tenantId, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<DocumentDTO> getDocumentsByTenant(UUID tenantId, String status, Pageable pageable) {
        return getDocumentsByTenant(tenantId, null, status, pageable);
    }

    @Transactional(readOnly = true)
    public Page<DocumentDTO> getDocumentsByTenant(UUID tenantId, UUID pipelineId, String status, Pageable pageable) {
        Page<Document> documents;
        String statusUpper = (status != null) ? status.toUpperCase() : "";
        boolean isAll = status == null || status.isBlank() || "ALL".equals(statusUpper);

        if (pipelineId == null) {
            if (isAll) {
                documents = documentRepository.findAllByTenantId(tenantId, pageable);
            } else {
                documents = documentRepository.findAllByTenantIdAndStatus(tenantId, DocumentStatus.valueOf(statusUpper), pageable);
            }
        } else {
            if (isAll) {
                documents = documentRepository.findAllByTenantIdAndPipelineId(tenantId, pipelineId, pageable);
            } else {
                documents = documentRepository.findAllByTenantIdAndPipelineIdAndStatus(tenantId, pipelineId, DocumentStatus.valueOf(statusUpper), pageable);
            }
        }

        return documents.map(documentMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, Long> getDocumentStatusSummary(UUID tenantId, UUID pipelineId) {
        long total;
        long active;
        long noise;
        long dup;
        long skipped;
        long unmatched;
        long treated;

        if (pipelineId == null) {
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

        return java.util.Map.of(
                "total",     total,
                "ACTIVE",    active,
                "TREATED",   treated,
                "NOISE",     noise,
                "DUPLICATE", dup,
                "SKIPPED",   skipped,
                "UNMATCHED", unmatched
        );
    }

    @Transactional(readOnly = true)
    public DocumentDTO getDocumentById(UUID id) {
        UUID tenantId = com.anomaly.detection.config.TenantContext.getTenantId();
        if (tenantId != null) {
            return documentRepository.findByIdAndTenantId(id, tenantId)
                    .map(documentMapper::toDTO)
                    .orElseThrow(() -> new DocumentNotFoundException("Document not found with id: " + id));
        }

        log.debug("Admin getDocumentById called without tenant context - cross-tenant lookup for id={}", id);
        return documentRepository.findById(id)
                .map(documentMapper::toDTO)
                .orElseThrow(() -> new DocumentNotFoundException("Document not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public Page<AlertDTO> getAllAlerts(Pageable pageable) {
        return alertRepository.findAll(pageable)
                .map(alertMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public Page<AlertDTO> getAlertsByTenant(UUID tenantId, Pageable pageable) {
        return alertRepository.findAllByTenantId(tenantId, pageable)
                .map(alertMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public AlertDTO getAlertById(UUID id) {
        UUID tenantId = com.anomaly.detection.config.TenantContext.getTenantId();
        if (tenantId != null) {
            return alertRepository.findByIdAndTenantId(id, tenantId)
                    .map(alertMapper::toDTO)
                    .orElseThrow(() -> new AlertNotFoundException(id.toString()));
        }

        log.debug("Admin getAlertById called without tenant context — cross-tenant lookup for id={}", id);
        return alertRepository.findById(id)
                .map(alertMapper::toDTO)
                .orElseThrow(() -> new AlertNotFoundException(id.toString()));
    }

    @Transactional(readOnly = true)
    public Page<FeedbackDTO> getAllFeedbacks(Pageable pageable) {
        return feedbackRepository.findAll(pageable)
                .map(feedbackMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public Page<FeedbackDTO> getFeedbacksByTenant(UUID tenantId, Pageable pageable) {
        return feedbackRepository.findAllByTenantIdOrderByCreatedAtDesc(tenantId, pageable)
                .map(feedbackMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public Page<PipelineDTO> getAllPipelines(Pageable pageable) {
        return pipelineRepository.findAll(pageable)
                .map(this::toPipelineDTO);
    }

    @Transactional(readOnly = true)
    public Page<PipelineDTO> getPipelinesByTenant(UUID tenantId, Pageable pageable) {
        return pipelineRepository.findAllByTenantId(tenantId, pageable)
                .map(this::toPipelineDTO);
    }

    @Transactional(readOnly = true)
    public PipelineDTO getPipelineById(UUID id) {
        UUID tenantId = com.anomaly.detection.config.TenantContext.getTenantId();
        if (tenantId != null) {
            return pipelineRepository.findByIdAndTenantId(id, tenantId)
                    .map(this::toPipelineDTO)
                    .orElseThrow(() -> new PipelineNotFoundException("Pipeline not found with id: " + id));
        }

        log.debug("Admin getPipelineById called without tenant context — cross-tenant lookup for id={}", id);
        return pipelineRepository.findById(id)
                .map(this::toPipelineDTO)
                .orElseThrow(() -> new PipelineNotFoundException("Pipeline not found with id: " + id));
    }

    private PipelineDTO toPipelineDTO(com.anomaly.detection.pipeline.entity.Pipeline pipeline) {
        PipelineDTO dto = pipelineMapper.toDTO(pipeline);
        if (pipeline.getConfigJson() != null && !pipeline.getConfigJson().isBlank()) {
            try {
                dto.setConfig(objectMapper.readValue(pipeline.getConfigJson(),
                        com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO.class));
            } catch (Exception e) {
                log.warn("Could not deserialize config for pipeline {}: {}", pipeline.getId(), e.getMessage());
            }
        }
        pipelineRunRepository.findTopByTenantIdAndPipelineIdOrderByStartedAtDesc(pipeline.getTenantId(), pipeline.getId())
                .ifPresent(run -> dto.setLastRunStats(pipelineRunMapper.toDTO(run)));
        return dto;
    }

    @Transactional(readOnly = true)
    public Page<PipelineRunLogDTO> getRunLogs(UUID runId, Pageable pageable) {
        return pipelineRunLogRepository.findAllByRunIdOrderByCreatedAtAsc(runId, pageable)
                .map(pipelineRunLogMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public StatsDTO getStatsForTenant(UUID tenantId) {
        StatsDTO stats = new StatsDTO();

        stats.setTenantsCount(tenantRepository.existsById(tenantId) ? 1 : 0);
        stats.setTotalPipelinesCount(pipelineRepository.countByTenantId(tenantId));
        stats.setActivePipelinesCount(pipelineRepository.countByTenantIdAndStatus(tenantId, com.anomaly.detection.pipeline.enums.PipelineStatus.ACTIVE));

        java.time.Instant sevenDaysAgo = java.time.Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS);
        stats.setExecutionsLast7Days(pipelineRunRepository.countByTenantIdAndStartedAtAfter(tenantId, sevenDaysAgo));
        stats.setFailedRunsLast7Days(
                pipelineRunRepository.countByTenantIdAndStatusAndStartedAtAfter(tenantId, com.anomaly.detection.pipeline.enums.PipelineRunStatus.FAILED, sevenDaysAgo));
        stats.setSuccessfulRunsLast7Days(
                pipelineRunRepository.countByTenantIdAndStatusAndStartedAtAfter(tenantId, com.anomaly.detection.pipeline.enums.PipelineRunStatus.SUCCESS, sevenDaysAgo));

        stats.setDocumentsCount(documentRepository.countByTenantId(tenantId));
        stats.setAnomaliesCount(anomalyRepository.countByTenantId(tenantId));
        stats.setTotalSeries(seriesRepository.countByTenantId(tenantId));
        stats.setTotalDocumentAmount(documentRepository.sumAmountByTenantId(tenantId));
        stats.setAnomalyDocumentAmount(documentRepository.sumAnomalyAmountByTenantId(tenantId));

        stats.setMonthlyTrend(StatsDTO.lastTwelve(documentRepository.monthlyTrendByTenantId(tenantId).stream()
                .map(StatsDTO::toMonthBucket).toList()));
        stats.setAnomaliesByType(anomalyRepository.countGroupedByTypeForTenant(tenantId).stream()
                .map(StatsDTO::toTypeCount).toList());

        stats.setTotalConnectors(erpConnectorRepository.count());

        java.util.Map<String, Long> alertsByStatus = new java.util.LinkedHashMap<>();
        for (Object[] row : alertRepository.countByStatusGroupedByTenantId(tenantId)) {
            com.anomaly.detection.alert.enums.AlertStatus status = (com.anomaly.detection.alert.enums.AlertStatus) row[0];
            Long count = (Long) row[1];
            alertsByStatus.put(status.name(), count);
        }
        stats.setAlertsByStatus(alertsByStatus);

        return stats;
    }
}
