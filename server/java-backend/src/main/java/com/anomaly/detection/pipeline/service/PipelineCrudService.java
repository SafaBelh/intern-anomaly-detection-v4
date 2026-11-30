package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.common.util.JsonUtil;
import com.anomaly.detection.config.TenantContext;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.mapper.PipelineRunMapper;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.pipeline.dto.PipelineDTO;
import com.anomaly.detection.pipeline.dto.PipelineRunDTO;
import com.anomaly.detection.pipeline.dto.PipelineSettingsUpdateRequest;
import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class PipelineCrudService {

    private static final Logger log = LoggerFactory.getLogger(PipelineCrudService.class);

    private final PipelineRepository pipelineRepository;
    private final PipelineRunRepository pipelineRunRepository;
    private final PipelineRunMapper pipelineRunMapper;
    private final PipelineSchedulerManager pipelineSchedulerManager;
    private final PipelineConfigService configService;
    private final PipelineDtoAssembler dtoAssembler;
    private final PipelineDeletionService deletionService;
    private final ObjectMapper objectMapper;

    public PipelineCrudService(PipelineRepository pipelineRepository,
                               PipelineRunRepository pipelineRunRepository,
                               PipelineRunMapper pipelineRunMapper,
                               PipelineSchedulerManager pipelineSchedulerManager,
                               PipelineConfigService configService,
                               PipelineDtoAssembler dtoAssembler,
                               PipelineDeletionService deletionService,
                               ObjectMapper objectMapper) {
        this.pipelineRepository = pipelineRepository;
        this.pipelineRunRepository = pipelineRunRepository;
        this.pipelineRunMapper = pipelineRunMapper;
        this.pipelineSchedulerManager = pipelineSchedulerManager;
        this.configService = configService;
        this.dtoAssembler = dtoAssembler;
        this.deletionService = deletionService;
        this.objectMapper = objectMapper;
    }

    PipelineDTO create(PipelineDTO dto) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline entity = new Pipeline();
        entity.setTenantId(tenantId);
        entity.setName(dto.getName());
        entity.setSourceType(dto.getSourceType());
        entity.setStatus(PipelineStatus.DRAFT);
        PipelineConfigDTO config = dto.getConfig() != null ? dto.getConfig() : new PipelineConfigDTO();
        configService.validateImportWindow(config);
        entity.setConfigJson(JsonUtil.write(objectMapper, config));
        if (dto.getTemplateKey() != null) entity.setTemplateKey(dto.getTemplateKey());
        if (dto.getKind() != null) entity.setKind(dto.getKind());
        if (dto.getIsCustom() != null) entity.setIsCustom(dto.getIsCustom());
        if (TenantContext.getExternalId() != null) {
            entity.setExternalId(TenantContext.getExternalId());
        }
        if (TenantContext.getConnectorId() != null) {
            entity.setConnectorId(TenantContext.getConnectorId());
        }
        Pipeline saved = pipelineRepository.save(entity);
        log.info("Pipeline created: {} type={} tenant={} externalId={}", saved.getId(), saved.getSourceType(), tenantId, saved.getExternalId());
        return dtoAssembler.toDTO(saved);
    }

    Page<PipelineDTO> getAll(Pageable pageable) {
        UUID tenantId = TenantContext.getTenantId();
        return pipelineRepository.findAllByTenantId(tenantId, pageable)
                .map(dtoAssembler::toDTO);
    }

    PipelineDTO updatePipeline(UUID pipelineId, PipelineDTO dto) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);
        if (dto.getName() != null && !dto.getName().isBlank()) pipeline.setName(dto.getName().trim());
        if (dto.getStatus() != null) pipeline.setStatus(dto.getStatus());
        pipelineRepository.saveAndFlush(pipeline);
        try {
            if (pipeline.getStatus() == PipelineStatus.ACTIVE) {
                pipelineSchedulerManager.schedulePipeline(pipeline);
            } else {
                pipelineSchedulerManager.unschedulePipeline(pipeline.getId());
            }
        } catch (Exception e) {
            log.error("Failed to (re)schedule pipeline {} after update: {}", pipelineId, e.getMessage(), e);
        }
        log.info("Pipeline {} updated (name={}, status={})", pipelineId, pipeline.getName(), pipeline.getStatus());
        return dtoAssembler.toDTO(pipeline);
    }

    PipelineDTO updateSettings(UUID pipelineId, PipelineSettingsUpdateRequest request) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);
        PipelineConfigDTO config = configService.deserializeConfig(pipeline);

        if (request.getName() != null && !request.getName().isBlank()) pipeline.setName(request.getName().trim());
        if (request.getDescription() != null) config.setDescription(request.getDescription());
        if (request.getTolerancePct() != null) config.setTolerancePct(request.getTolerancePct());
        if (request.getToleranceDays() != null) config.setToleranceDays(request.getToleranceDays());
        if (request.getKFactor() != null) config.setKFactor(request.getKFactor());
        if (request.getSchedule() != null) config.setSchedule(request.getSchedule());
        if (request.isImportStartDateDefined()) config.setImportStartDate(request.getImportStartDate());
        if (request.isImportEndDateDefined()) config.setImportEndDate(request.getImportEndDate());
        configService.validateImportWindow(config);

        String newConfigJson = JsonUtil.write(objectMapper, config);
        if (pipeline.getConfigJson() != null && !pipeline.getConfigJson().equals(newConfigJson)) {
            int v = pipeline.getConfigVersion() != null ? pipeline.getConfigVersion() : 1;
            pipeline.setConfigVersion(v + 1);
            log.info("[VERSION] pipeline {} settings edited → v{}", pipelineId, v + 1);
        }
        pipeline.setConfigJson(newConfigJson);
        pipelineRepository.saveAndFlush(pipeline);

        try {
            pipelineSchedulerManager.schedulePipeline(pipeline);
        } catch (Exception e) {
            log.error("Failed to schedule pipeline {} after saving settings: {}", pipelineId, e.getMessage(), e);
        }

        log.info("Pipeline {} settings updated", pipelineId);
        return dtoAssembler.toDTO(pipeline);
    }

    // Deep (structural) config edit — STANDALONE pipelines only. A connector-linked pipeline's
    // config is owned by the connector and shared across its tenants, so it must never be deep-edited
    // here. When grouping/roles/source change, the derived data is wiped so the next run rebuilds it.
    PipelineDTO saveStandaloneConfig(UUID pipelineId, PipelineConfigDTO newConfig) {
        UUID tenantId = TenantContext.getTenantId();
        Pipeline pipeline = configService.loadPipeline(pipelineId, tenantId);
        if (pipeline.getConnectorId() != null) {
            throw new IllegalStateException(
                    "Configuration avancée réservée aux pipelines autonomes — un pipeline lié à un connecteur se configure sur le connecteur.");
        }

        PipelineConfigDTO current = configService.deserializeConfig(pipeline);
        String wipe = structuralWipeLevel(current, newConfig);

        newConfig.setIsCustom(Boolean.TRUE);
        configService.validateImportWindow(newConfig);

        String newConfigJson = JsonUtil.write(objectMapper, newConfig);
        if (pipeline.getConfigJson() == null || !pipeline.getConfigJson().equals(newConfigJson)) {
            int v = pipeline.getConfigVersion() != null ? pipeline.getConfigVersion() : 1;
            pipeline.setConfigVersion(v + 1);
            log.info("[VERSION] standalone pipeline {} deep config edited → v{} (wipe={})", pipelineId, v + 1, wipe);
        }
        pipeline.setConfigJson(newConfigJson);
        pipelineRepository.saveAndFlush(pipeline);

        if ("docs".equals(wipe)) {
            deletionService.resetPipelineData(pipelineId, true);
        } else if ("series".equals(wipe)) {
            deletionService.resetPipelineData(pipelineId, false);
        }

        try {
            pipelineSchedulerManager.schedulePipeline(pipeline);
        } catch (Exception e) {
            log.error("Failed to schedule pipeline {} after deep config edit: {}", pipelineId, e.getMessage(), e);
        }
        return dtoAssembler.toDTO(pipeline);
    }

    // "docs"  = source/roles changed → documents themselves are stale (wipe docs + series + anomalies).
    // "series"= only the grouping changed → keep documents, rebuild series + anomalies.
    // "none"  = tuning-only edit (tolerance/schedule/etc.) → nothing to wipe.
    private String structuralWipeLevel(PipelineConfigDTO a, PipelineConfigDTO b) {
        if (sourceOrRolesChanged(a, b)) return "docs";
        if (!setEquals(a.getGroupByCols(), b.getGroupByCols())) return "series";
        return "none";
    }

    private boolean sourceOrRolesChanged(PipelineConfigDTO a, PipelineConfigDTO b) {
        if (!Objects.equals(a.getJdbcUrl(), b.getJdbcUrl())) return true;
        if (!Objects.equals(a.getApiEndpoint(), b.getApiEndpoint())) return true;
        if (!Objects.equals(a.getAdapterSql(), b.getAdapterSql())) return true;
        if (!Objects.equals(a.getSourceKeyColumn(), b.getSourceKeyColumn())) return true;
        FieldMappingDTO fa = a.getFieldMapping();
        FieldMappingDTO fb = b.getFieldMapping();
        String dateA = fa != null ? fa.getDate() : null;
        String dateB = fb != null ? fb.getDate() : null;
        String amtA = fa != null ? fa.getAmount() : null;
        String amtB = fb != null ? fb.getAmount() : null;
        return !Objects.equals(dateA, dateB) || !Objects.equals(amtA, amtB);
    }

    private boolean setEquals(List<String> a, List<String> b) {
        return new HashSet<>(a != null ? a : List.of()).equals(new HashSet<>(b != null ? b : List.of()));
    }

    PipelineDTO getById(UUID pipelineId) {
        UUID tenantId = TenantContext.getTenantId();
        return dtoAssembler.toDTO(configService.loadPipeline(pipelineId, tenantId));
    }

    Page<PipelineRunDTO> getPipelineRuns(UUID pipelineId, Pageable pageable) {
        UUID tenantId = TenantContext.getTenantId();
        configService.loadPipeline(pipelineId, tenantId);
        return pipelineRunRepository
                .findAllByTenantIdAndPipelineIdOrderByStartedAtDesc(tenantId, pipelineId, pageable)
                .map(pipelineRunMapper::toDTO);
    }
}
