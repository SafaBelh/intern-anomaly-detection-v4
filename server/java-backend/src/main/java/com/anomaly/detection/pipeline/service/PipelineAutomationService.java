package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.common.util.JsonUtil;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.connector.entity.ErpConnector;
import com.anomaly.detection.connector.service.ErpConnectorService;
import com.anomaly.detection.engine.executor.PipelineExecutor;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRun;
import com.anomaly.detection.pipeline.mapper.PipelineRunMapper;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.pipeline.enums.ScheduleMode;
import com.anomaly.detection.pipeline.enums.SourceType;
import com.anomaly.detection.pipeline.dto.AutoPipelineRequest;
import com.anomaly.detection.pipeline.dto.PipelineDTO;
import com.anomaly.detection.pipeline.dto.PipelineRunDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.dto.config.ScheduleConfigDTO;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.series.dto.AutoGroupingResultDTO;
import com.anomaly.detection.series.service.SeriesService;
import com.anomaly.detection.tenant.entity.TenantErpConnection;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Service
public class PipelineAutomationService {

    private static final Logger log = LoggerFactory.getLogger(PipelineAutomationService.class);

    private final PipelineRepository pipelineRepository;
    private final PipelineExecutor pipelineExecutor;
    private final PipelineRunMapper pipelineRunMapper;
    private final PipelineSchedulerManager pipelineSchedulerManager;
    private final ErpConnectorService erpConnectorService;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;
    private final SeriesService seriesService;
    private final PipelineConfigService configService;
    private final PipelineDtoAssembler dtoAssembler;
    private final ObjectMapper objectMapper;

    public PipelineAutomationService(PipelineRepository pipelineRepository,
                                     PipelineExecutor pipelineExecutor,
                                     PipelineRunMapper pipelineRunMapper,
                                     PipelineSchedulerManager pipelineSchedulerManager,
                                     ErpConnectorService erpConnectorService,
                                     TenantErpConnectionRepository tenantErpConnectionRepository,
                                     SeriesService seriesService,
                                     PipelineConfigService configService,
                                     PipelineDtoAssembler dtoAssembler,
                                     ObjectMapper objectMapper) {
        this.pipelineRepository = pipelineRepository;
        this.pipelineExecutor = pipelineExecutor;
        this.pipelineRunMapper = pipelineRunMapper;
        this.pipelineSchedulerManager = pipelineSchedulerManager;
        this.erpConnectorService = erpConnectorService;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
        this.seriesService = seriesService;
        this.configService = configService;
        this.dtoAssembler = dtoAssembler;
        this.objectMapper = objectMapper;
    }

    PipelineRunDTO triggerInitialImport(UUID pipelineId) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);
        log.info("Triggering initial import for pipeline {}", pipelineId);
        PipelineRun run = pipelineExecutor.execute(pipeline, tenantId);
        pipeline.setStatus(PipelineStatus.ACTIVE);
        pipelineRepository.save(pipeline);
        try {
            pipelineSchedulerManager.schedulePipeline(pipeline);
        } catch (Exception e) {
            log.error("Failed to schedule pipeline {} after initial import: {}", pipelineId, e.getMessage(), e);
        }
        return pipelineRunMapper.toDTO(run);
    }

    PipelineDTO createAutomatedPipeline(AutoPipelineRequest request) {
        UUID tenantId = TenantContext.getTenantId();

        TenantErpConnection conn = tenantErpConnectionRepository
                .findByTenantIdAndConnectorId(tenantId, request.getConnectorId())
                .orElseThrow(() -> new IllegalStateException(
                        "Ce tenant n'est pas lié à ce connecteur ERP"));

        if (!Boolean.TRUE.equals(conn.getActive()))
            throw new IllegalStateException("Liaison ERP inactive");

        PipelineConfigDTO config;
        try {
            config = erpConnectorService.buildConfigFromTemplate(request.getConnectorId(), request.getTemplateKey());
            log.info("[AUTO] Using template '{}' for connector {}", request.getTemplateKey(), request.getConnectorId());
        } catch (Exception e) {
            log.warn("[AUTO] Template '{}' not available, falling back to schema config: {}", request.getTemplateKey(), e.getMessage());
            config = erpConnectorService.buildConfigFromSchema(request.getConnectorId());
        }

        if (request.getScheduleMode() != null) {
            ScheduleConfigDTO sched = new ScheduleConfigDTO();
            sched.setMode(ScheduleMode.valueOf(request.getScheduleMode()));
            sched.setCron(request.getCronExpression());
            config.setSchedule(sched);
        }

        ErpConnector erp = erpConnectorService.getByIdEntity(request.getConnectorId());
        SourceType sourceType = erp.getJdbcUrl() != null ? SourceType.JDBC : SourceType.API;

        Pipeline pipeline = new Pipeline();
        pipeline.setTenantId(tenantId);
        pipeline.setName(request.getName());
        pipeline.setSourceType(sourceType);
        pipeline.setStatus(PipelineStatus.DRAFT);
        pipeline.setConfigJson(JsonUtil.write(objectMapper, config));
        pipeline.setConnectorId(request.getConnectorId());
        pipeline.setExternalId(conn.getExternalId());
        pipeline.setTemplateKey(request.getTemplateKey());
        pipeline.setKind(config.getKind());
        pipeline.setIsCustom(Boolean.TRUE.equals(config.getIsCustom()));
        Pipeline saved = pipelineRepository.save(pipeline);

        List<String> templateGroupCols = config.getGroupByCols() != null && !config.getGroupByCols().isEmpty()
                ? config.getGroupByCols()
                : config.getGroupCols();

        CompletableFuture.runAsync(() -> {
            TenantContext.setTenantId(tenantId);
            try {
                log.info("[AUTO] Starting automated pipeline run for pipeline {}", saved.getId());
                pipelineExecutor.execute(saved, tenantId);

                if (templateGroupCols != null && !templateGroupCols.isEmpty()) {
                    log.info("[AUTO] Using template groupByCols: {}", templateGroupCols);
                    seriesService.confirm(saved.getId(), templateGroupCols,
                            Collections.emptyList(), Collections.emptyList());
                } else {
                    AutoGroupingResultDTO grouping = seriesService.autoSelectBestGrouping(saved.getId());
                    log.info("[AUTO] Series decision: {}", grouping.getExplanation());
                    seriesService.confirm(saved.getId(), grouping.getSelectedGroupCols(),
                            Collections.emptyList(), Collections.emptyList());
                }
                saved.setStatus(PipelineStatus.ACTIVE);
                pipelineRepository.save(saved);
                scheduleSavedPipeline(saved);
                log.info("[AUTO] Pipeline {} fully configured and scheduled", saved.getId());
            } catch (Exception e) {
                log.error("[AUTO] Automated pipeline setup failed for {}: {}", saved.getId(), e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        });

        return dtoAssembler.toDTO(saved);
    }

    private void scheduleSavedPipeline(Pipeline saved) {
        try {
            pipelineSchedulerManager.schedulePipeline(saved);
        } catch (Exception e) {
            log.error("[AUTO] Failed to schedule pipeline {}: {}", saved.getId(), e.getMessage());
        }
    }
}
