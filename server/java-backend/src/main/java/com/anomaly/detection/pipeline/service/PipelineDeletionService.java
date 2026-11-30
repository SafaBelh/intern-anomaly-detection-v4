package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.alert.entity.Alert;
import com.anomaly.detection.alert.repository.AlertRepository;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.document.entity.Document;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.feedback.repository.FeedbackRepository;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRun;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunLogRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import com.anomaly.detection.series.entity.Series;
import com.anomaly.detection.series.repository.AnomalyRepository;
import com.anomaly.detection.series.repository.SeriesRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class PipelineDeletionService {

    private static final Logger log = LoggerFactory.getLogger(PipelineDeletionService.class);

    private final PipelineSchedulerManager pipelineSchedulerManager;
    private final AlertRepository alertRepository;
    private final FeedbackRepository feedbackRepository;
    private final DocumentRepository documentRepository;
    private final AnomalyRepository anomalyRepository;
    private final SeriesRepository seriesRepository;
    private final PipelineRunRepository pipelineRunRepository;
    private final PipelineRunLogRepository pipelineRunLogRepository;
    private final PipelineRepository pipelineRepository;
    private final PipelineConfigService configService;

    public PipelineDeletionService(PipelineSchedulerManager pipelineSchedulerManager,
                                   AlertRepository alertRepository,
                                   FeedbackRepository feedbackRepository,
                                   DocumentRepository documentRepository,
                                   AnomalyRepository anomalyRepository,
                                   SeriesRepository seriesRepository,
                                   PipelineRunRepository pipelineRunRepository,
                                   PipelineRunLogRepository pipelineRunLogRepository,
                                   PipelineRepository pipelineRepository,
                                   PipelineConfigService configService) {
        this.pipelineSchedulerManager = pipelineSchedulerManager;
        this.alertRepository = alertRepository;
        this.feedbackRepository = feedbackRepository;
        this.documentRepository = documentRepository;
        this.anomalyRepository = anomalyRepository;
        this.seriesRepository = seriesRepository;
        this.pipelineRunRepository = pipelineRunRepository;
        this.pipelineRunLogRepository = pipelineRunLogRepository;
        this.pipelineRepository = pipelineRepository;
        this.configService = configService;
    }

    // Wipes a pipeline's derived data after a structural config change so it can be rebuilt on the
    // next run. Series identity is the group key, so any grouping/roles/source change invalidates the
    // existing series + anomalies + alerts. includeDocuments=true also clears the imported documents
    // (needed when the source/roles/adapter SQL changed, i.e. the documents themselves are stale).
    void resetPipelineData(UUID pipelineId, boolean includeDocuments) {
        UUID tenantId = TenantContext.getTenantId();
        configService.loadPipeline(pipelineId, tenantId);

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
        seriesRepository.deleteAllByPipelineIdAndTenantId(pipelineId, tenantId);

        if (includeDocuments) {
            documentRepository.deleteAllByTenantIdAndPipelineId(tenantId, pipelineId);
        }
        log.info("Reset derived data for pipeline {} (includeDocuments={})", pipelineId, includeDocuments);
    }

    void deletePipeline(UUID pipelineId) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);

        try {
            pipelineSchedulerManager.unschedulePipeline(pipelineId);
        } catch (Exception e) {
            log.error("Failed to unschedule pipeline {} during deletion: {}", pipelineId, e.getMessage(), e);
        }

        log.info("Deleting pipeline {} ({}) for tenant {}", pipelineId, pipeline.getName(), tenantId);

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
        log.info("Pipeline {} deleted for tenant {}", pipelineId, tenantId);
    }
}
