package com.anomaly.detection.tenant.service;

import com.anomaly.detection.budget.dto.BudgetTemplateDTO;
import com.anomaly.detection.budget.service.allocation.BudgetAllocationImporter;
import com.anomaly.detection.common.util.JsonUtil;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.repository.ErpConnectorRepository;
import com.anomaly.detection.connector.service.ErpConnectorService;
import com.anomaly.detection.engine.executor.PipelineExecutor;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRun;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.pipeline.enums.SourceType;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import com.anomaly.detection.pipeline.service.PipelineSchedulerManager;
import com.anomaly.detection.series.service.SeriesService;
import com.anomaly.detection.tenant.enums.ActivationJobStatus;
import com.anomaly.detection.tenant.entity.TenantActivationJob;
import com.anomaly.detection.tenant.entity.TenantActivationPipelineJob;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.tenant.repository.TenantActivationJobRepository;
import com.anomaly.detection.tenant.repository.TenantActivationPipelineJobRepository;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantActivationRunner {

    private static final Logger log = LoggerFactory.getLogger(TenantActivationRunner.class);

    private final TenantActivationJobRepository jobRepository;
    private final TenantActivationPipelineJobRepository pipelineJobRepository;
    private final ErpConnectorRepository erpConnectorRepository;
    private final PipelineRepository pipelineRepository;
    private final PipelineRunRepository pipelineRunRepository;
    private final ErpConnectorService erpConnectorService;
    private final PipelineExecutor pipelineExecutor;
    private final SeriesService seriesService;
    private final PipelineSchedulerManager pipelineSchedulerManager;
    private final ObjectMapper objectMapper;
    private final AdminTenantErpConnectionService tenantErpConnectionService;
    private final BudgetAllocationImporter budgetAllocationImporter;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;

    private static final class ActivationTotals {
        int completed;
        int failed;
        int rowsImported;
        int rowsSkipped;
        int anomaliesDetected;
        int alertsCreated;
        int seriesBuilt;
    }

    private record PreparedPipeline(Pipeline pipeline, PipelineConfigDTO config, boolean alreadyMaterialized) {}

    public TenantActivationRunner(TenantActivationJobRepository jobRepository,
                                  TenantActivationPipelineJobRepository pipelineJobRepository,
                                  ErpConnectorRepository erpConnectorRepository,
                                  PipelineRepository pipelineRepository,
                                  PipelineRunRepository pipelineRunRepository,
                                  ErpConnectorService erpConnectorService,
                                  PipelineExecutor pipelineExecutor,
                                  SeriesService seriesService,
                                  PipelineSchedulerManager pipelineSchedulerManager,
                                  ObjectMapper objectMapper,
                                  AdminTenantErpConnectionService tenantErpConnectionService,
                                  BudgetAllocationImporter budgetAllocationImporter,
                                  TenantErpConnectionRepository tenantErpConnectionRepository) {
        this.jobRepository = jobRepository;
        this.pipelineJobRepository = pipelineJobRepository;
        this.erpConnectorRepository = erpConnectorRepository;
        this.pipelineRepository = pipelineRepository;
        this.pipelineRunRepository = pipelineRunRepository;
        this.erpConnectorService = erpConnectorService;
        this.pipelineExecutor = pipelineExecutor;
        this.seriesService = seriesService;
        this.pipelineSchedulerManager = pipelineSchedulerManager;
        this.objectMapper = objectMapper;
        this.tenantErpConnectionService = tenantErpConnectionService;
        this.budgetAllocationImporter = budgetAllocationImporter;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
    }

    public void runActivation(UUID jobId) {
        TenantActivationJob job = startActivationJob(jobId);
        List<TenantActivationPipelineJob> subJobs = pipelineJobRepository.findByActivationJobId(jobId);
        ActivationTotals totals = new ActivationTotals();

        for (TenantActivationPipelineJob subJob : subJobs) {
            processPendingSubJob(job, subJob, totals);
        }

        totals.failed += refreshBudgetAllocation(job);
        finishActivationJob(job, totals);
        log.info("[ACTIVATION] Job {} finished: {} completed, {} failed, status={}", jobId, totals.completed, totals.failed, job.getStatus());
    }

    private TenantActivationJob startActivationJob(UUID jobId) {
        TenantActivationJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Activation job introuvable: " + jobId));
        job.setStatus(ActivationJobStatus.RUNNING);
        job.setStartedAt(Instant.now());
        return jobRepository.save(job);
    }

    private void processPendingSubJob(TenantActivationJob job, TenantActivationPipelineJob subJob, ActivationTotals totals) {
        if (subJob.getStatus() != ActivationJobStatus.PENDING) return;
        TenantContext.TenantScope scope = activationScope(job);
        try {
            markSubJobRunning(job, subJob);
            PreparedPipeline prepared = preparePipeline(job, subJob);
            subJob.setPipelineId(prepared.pipeline().getId());
            pipelineJobRepository.save(subJob);
            if (prepared.alreadyMaterialized()) {
                completeAlreadyMaterialized(job, subJob, prepared.pipeline(), totals);
            } else {
                executePipeline(job, subJob, prepared, totals);
            }
        } catch (Throwable e) {
            failSubJob(job, subJob, e, totals);
        } finally {
            scope.close();
            subJob.setFinishedAt(Instant.now());
            pipelineJobRepository.save(subJob);
        }
    }

    private TenantContext.TenantScope activationScope(TenantActivationJob job) {
        TenantContext.TenantScope scope = TenantContext.withTenant(job.getTenantId());
        TenantContext.setConnectorId(job.getConnectorId());
        TenantContext.setExternalId(job.getExternalId());
        return scope;
    }

    private void markSubJobRunning(TenantActivationJob job, TenantActivationPipelineJob subJob) {
        subJob.setStatus(ActivationJobStatus.RUNNING);
        subJob.setStartedAt(Instant.now());
        pipelineJobRepository.save(subJob);
        log.info("[ACTIVATION] Starting template '{}' for job {} tenant {}", subJob.getTemplateKey(), job.getId(), job.getTenantId());
    }

    private PreparedPipeline preparePipeline(TenantActivationJob job, TenantActivationPipelineJob subJob) {
        PipelineConfigDTO config = erpConnectorService.buildConfigFromTemplate(job.getConnectorId(), subJob.getTemplateKey());
        config.setTemplateKey(subJob.getTemplateKey());
        applyTenantGroupByOverride(config, job.getConnectorId(), job.getExternalId(), subJob.getTemplateKey());
        ErpConnector erp = erpConnectorRepository.findById(job.getConnectorId()).orElseThrow();
        Pipeline pipeline = activationPipeline(job, subJob);
        boolean alreadyMaterialized = pipeline.getId() != null && pipeline.getLastRunAt() != null;
        configurePipeline(job, subJob, pipeline, config, sourceType(erp));
        return new PreparedPipeline(pipelineRepository.save(pipeline), config, alreadyMaterialized);
    }

    private Pipeline activationPipeline(TenantActivationJob job, TenantActivationPipelineJob subJob) {
        Pipeline pipeline = subJob.getPipelineId() != null
                ? pipelineRepository.findById(subJob.getPipelineId()).orElse(null)
                : null;
        if (pipeline != null) return pipeline;
        return pipelineRepository
                .findFirstByTenantIdAndConnectorIdAndTemplateKey(job.getTenantId(), job.getConnectorId(), subJob.getTemplateKey())
                .orElseGet(Pipeline::new);
    }

    private SourceType sourceType(ErpConnector erp) {
        if (erpConnectorService.hasCsvSources(erp)) return SourceType.CSV;
        return erp.getJdbcUrl() != null ? SourceType.JDBC : SourceType.API;
    }

    private void configurePipeline(TenantActivationJob job, TenantActivationPipelineJob subJob,
            Pipeline pipeline, PipelineConfigDTO config, SourceType sourceType) {
        pipeline.setTenantId(job.getTenantId());
        pipeline.setName(job.getExternalId() + " - " + subJob.getTemplateKey());
        pipeline.setSourceType(sourceType);
        pipeline.setStatus(PipelineStatus.DRAFT);
        updateConfigVersion(pipeline, JsonUtil.write(objectMapper, config));
        pipeline.setConnectorId(job.getConnectorId());
        pipeline.setExternalId(job.getExternalId());
        pipeline.setTemplateKey(subJob.getTemplateKey());
        pipeline.setKind(config.getKind() != null ? config.getKind() : erpConnectorService.inferKind(subJob.getTemplateKey(), null));
        pipeline.setIsCustom(Boolean.TRUE.equals(config.getIsCustom()));
    }

    private void updateConfigVersion(Pipeline pipeline, String newConfigJson) {
        if (pipeline.getConfigJson() != null && !pipeline.getConfigJson().equals(newConfigJson)) {
            int v = pipeline.getConfigVersion() != null ? pipeline.getConfigVersion() : 1;
            pipeline.setConfigVersion(v + 1);
            log.info("[VERSION] pipeline {} config changed on re-activation → v{}", pipeline.getId(), v + 1);
        }
        pipeline.setConfigJson(newConfigJson);
    }

    private void completeAlreadyMaterialized(TenantActivationJob job, TenantActivationPipelineJob subJob,
            Pipeline savedPipeline, ActivationTotals totals) {
        activatePipeline(savedPipeline);
        resetSubJobCounters(subJob);
        markSubJobSuccess(job, subJob, totals);
        log.info("[ACTIVATION] Template '{}' already materialized for pipeline {}; updated config/schedule only",
                subJob.getTemplateKey(), savedPipeline.getId());
    }

    private void resetSubJobCounters(TenantActivationPipelineJob subJob) {
        subJob.setRowsImported(0);
        subJob.setRowsSkipped(0);
        subJob.setAnomaliesDetected(0);
        subJob.setAlertsCreated(0);
        subJob.setSeriesBuilt(0);
    }

    private void executePipeline(TenantActivationJob job, TenantActivationPipelineJob subJob,
            PreparedPipeline prepared, ActivationTotals totals) {
        PipelineRun run = pipelineExecutor.execute(prepared.pipeline(), job.getTenantId());
        copyRunCounters(subJob, run);
        finishPipelineSeries(prepared.pipeline(), job.getTenantId(), prepared.config(), subJob, run);
        addTotals(totals, subJob);
        activatePipeline(prepared.pipeline());
        markSubJobSuccess(job, subJob, totals);
        log.info("[ACTIVATION] Template '{}' completed successfully for job {}", subJob.getTemplateKey(), job.getId());
    }

    private void copyRunCounters(TenantActivationPipelineJob subJob, PipelineRun run) {
        subJob.setRowsImported(valueOrZero(run.getDocumentsImported()));
        subJob.setRowsSkipped(valueOrZero(run.getDocumentsSkipped()));
        subJob.setAnomaliesDetected(valueOrZero(run.getAnomaliesDetected()));
        subJob.setAlertsCreated(valueOrZero(run.getAlertsCreated()));
    }

    private void finishPipelineSeries(Pipeline savedPipeline, UUID tenantId, PipelineConfigDTO config,
            TenantActivationPipelineJob subJob, PipelineRun run) {
        if (savedPipeline.getKind() == com.anomaly.detection.pipeline.enums.PipelineKind.COMMANDE) {
            seriesService.refreshCommandeSeriesStats(savedPipeline.getId(), tenantId);
            subJob.setSeriesBuilt(seriesService.getAllEntitiesForPipeline(savedPipeline.getId(), tenantId).size());
        } else {
            finishSeries(savedPipeline, tenantId, config, subJob, run);
        }
    }

    private void addTotals(ActivationTotals totals, TenantActivationPipelineJob subJob) {
        totals.rowsImported += valueOrZero(subJob.getRowsImported());
        totals.rowsSkipped += valueOrZero(subJob.getRowsSkipped());
        totals.anomaliesDetected += valueOrZero(subJob.getAnomaliesDetected());
        totals.alertsCreated += valueOrZero(subJob.getAlertsCreated());
        totals.seriesBuilt += valueOrZero(subJob.getSeriesBuilt());
    }

    private void activatePipeline(Pipeline savedPipeline) {
        savedPipeline.setStatus(PipelineStatus.ACTIVE);
        pipelineRepository.save(savedPipeline);
        schedule(savedPipeline);
    }

    private void markSubJobSuccess(TenantActivationJob job, TenantActivationPipelineJob subJob, ActivationTotals totals) {
        subJob.setStatus(ActivationJobStatus.SUCCESS);
        tenantErpConnectionService.markProcessedTemplate(job.getTenantId(), job.getConnectorId(), subJob.getTemplateKey());
        totals.completed++;
    }

    private void failSubJob(TenantActivationJob job, TenantActivationPipelineJob subJob, Throwable e, ActivationTotals totals) {
        log.error("[ACTIVATION] Template '{}' failed for job {}: {}", subJob.getTemplateKey(), job.getId(), e.getMessage(), e);
        subJob.setStatus(ActivationJobStatus.FAILED);
        subJob.setErrorMessage(e.getClass().getSimpleName() + ": " + e.getMessage());
        totals.failed++;
    }

    private int refreshBudgetAllocation(TenantActivationJob job) {
        try {
            ErpConnector erp = erpConnectorRepository.findById(job.getConnectorId()).orElse(null);
            BudgetTemplateDTO budgetTemplate = erpConnectorService.tenantBudgetTemplate(job.getTenantId(), job.getConnectorId());
            if (erp != null && budgetTemplate != null) {
                TenantErpConnection link = budgetLink(job);
                budgetAllocationImporter.refresh(erp, link, budgetTemplate);
            }
            return 0;
        } catch (Exception e) {
            log.error("[ACTIVATION] Budget allocation import failed for job {}: {}", job.getId(), e.getMessage(), e);
            return 1;
        }
    }

    private TenantErpConnection budgetLink(TenantActivationJob job) {
        TenantErpConnection link = new TenantErpConnection();
        link.setTenantId(job.getTenantId());
        link.setConnectorId(job.getConnectorId());
        link.setExternalId(job.getExternalId());
        link.setActive(true);
        return link;
    }

    private void finishActivationJob(TenantActivationJob job, ActivationTotals totals) {
        job.setPipelinesCompleted(totals.completed);
        job.setPipelinesFailed(totals.failed);
        job.setTotalRowsImported(totals.rowsImported);
        job.setTotalRowsSkipped(totals.rowsSkipped);
        job.setTotalAnomaliesDetected(totals.anomaliesDetected);
        job.setTotalAlertsCreated(totals.alertsCreated);
        job.setTotalSeriesBuilt(totals.seriesBuilt);
        job.setFinishedAt(Instant.now());
        if (totals.failed == 0) job.setStatus(ActivationJobStatus.SUCCESS);
        else if (totals.completed == 0) job.setStatus(ActivationJobStatus.FAILED);
        else job.setStatus(ActivationJobStatus.PARTIAL_SUCCESS);
        jobRepository.save(job);
        tenantErpConnectionService.markActivationFinished(job.getTenantId(), job.getConnectorId(), job.getStatus().name());
    }

    private void finishSeries(Pipeline savedPipeline, UUID tenantId, PipelineConfigDTO config,
                              TenantActivationPipelineJob subJob, PipelineRun run) {
        try {
            buildSeries(savedPipeline, config, subJob);
            var rescore = pipelineExecutor.rescoreUnmatched(savedPipeline, tenantId, config);
            int rhythmAnomalies = pipelineExecutor.refineSeriesPostDetection(savedPipeline, tenantId);
            applyRescore(run, subJob, rescore.getAnomalies() + rhythmAnomalies, rescore.getAlerts());
        } catch (com.anomaly.detection.common.exception.PythonEngineException pe) {
            run.setStatus(com.anomaly.detection.pipeline.enums.PipelineRunStatus.FAILED);
            run.setEngineError(pe.getMessage());
            run.setErrorMessage(pe.getMessage());
            run.setFinishedAt(Instant.now());
            pipelineRunRepository.save(run);
            log.error("[ACTIVATION] Template '{}' analysis BLOCKED by Python engine: {}", subJob.getTemplateKey(), pe.getMessage());
            throw pe;
        }
    }

    private void buildSeries(Pipeline savedPipeline, PipelineConfigDTO config, TenantActivationPipelineJob subJob) {
        List<String> groupByCols = configuredGroupByCols(config);
        if (groupByCols != null && !groupByCols.isEmpty()) {
            seriesService.confirm(savedPipeline.getId(), groupByCols, Collections.emptyList(), Collections.emptyList());
            subJob.setSeriesBuilt(groupByCols.size());
        } else {
            var grouping = seriesService.autoSelectBestGrouping(savedPipeline.getId());
            seriesService.confirm(savedPipeline.getId(), grouping.getSelectedGroupCols(), Collections.emptyList(), Collections.emptyList());
            subJob.setSeriesBuilt(grouping.getSeriesCount());
        }
    }

    private List<String> configuredGroupByCols(PipelineConfigDTO config) {
        return config.getGroupByCols() != null && !config.getGroupByCols().isEmpty()
                ? config.getGroupByCols()
                : config.getGroupCols();
    }

    private void applyRescore(PipelineRun run, TenantActivationPipelineJob subJob, int extraAnomalies, int alerts) {
        if (extraAnomalies <= 0 && alerts <= 0) return;
        run.setAnomaliesDetected(valueOrZero(run.getAnomaliesDetected()) + extraAnomalies);
        run.setAlertsCreated(valueOrZero(run.getAlertsCreated()) + alerts);
        pipelineRunRepository.save(run);
        subJob.setAnomaliesDetected(valueOrZero(subJob.getAnomaliesDetected()) + extraAnomalies);
        subJob.setAlertsCreated(valueOrZero(subJob.getAlertsCreated()) + alerts);
    }

    private int valueOrZero(Integer value) {
        return value != null ? value : 0;
    }

    private void schedule(Pipeline pipeline) {
        try {
            pipelineSchedulerManager.schedulePipeline(pipeline);
        } catch (Exception e) {
            log.error("[ACTIVATION] Failed to schedule pipeline {}: {}", pipeline.getId(), e.getMessage());
        }
    }

    private void applyTenantGroupByOverride(PipelineConfigDTO config, UUID connectorId,
                                            String externalId, String templateKey) {
        try {
            String json = tenantErpConnectionRepository
                    .findByConnectorIdAndExternalId(connectorId, externalId)
                    .map(TenantErpConnection::getGroupByOverridesJson)
                    .orElse(null);
            if (json == null || json.isBlank()) return;
            Map<String, List<String>> overrides = objectMapper.readValue(json, new TypeReference<Map<String, List<String>>>() {});
            List<String> cols = overrides.get(templateKey);
            if (cols == null || cols.isEmpty()) return;
            config.setGroupCols(cols);
            config.setGroupByCols(cols);
            log.info("[ACTIVATION] Tenant {} uses grouping override {} for template '{}'", externalId, cols, templateKey);
        } catch (Exception e) {
            log.warn("[ACTIVATION] Ignoring unreadable groupByOverridesJson for tenant {}: {}", externalId, e.getMessage());
        }
    }
}
