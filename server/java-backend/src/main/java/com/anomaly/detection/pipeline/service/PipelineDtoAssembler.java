package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.connector.service.ErpConnectorService;
import com.anomaly.detection.document.enums.DocumentStatus;
import com.anomaly.detection.document.enums.RecordType;
import com.anomaly.detection.document.repository.DocumentRepository;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.pipeline.mapper.PipelineMapper;
import com.anomaly.detection.pipeline.mapper.PipelineRunMapper;
import com.anomaly.detection.pipeline.enums.PipelineRunStatus;
import com.anomaly.detection.pipeline.dto.PipelineDTO;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import com.anomaly.detection.tenant.repository.TenantActivationPipelineJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PipelineDtoAssembler {

    private static final Logger log = LoggerFactory.getLogger(PipelineDtoAssembler.class);

    private final PipelineMapper pipelineMapper;
    private final PipelineRunMapper pipelineRunMapper;
    private final PipelineRunRepository pipelineRunRepository;
    private final ErpConnectorService erpConnectorService;
    private final TenantActivationPipelineJobRepository activationPipelineJobRepository;
    private final DocumentRepository documentRepository;
    private final PipelineConfigService configService;

    public PipelineDtoAssembler(PipelineMapper pipelineMapper,
                                PipelineRunMapper pipelineRunMapper,
                                PipelineRunRepository pipelineRunRepository,
                                ErpConnectorService erpConnectorService,
                                TenantActivationPipelineJobRepository activationPipelineJobRepository,
                                DocumentRepository documentRepository,
                                PipelineConfigService configService) {
        this.pipelineMapper = pipelineMapper;
        this.pipelineRunMapper = pipelineRunMapper;
        this.pipelineRunRepository = pipelineRunRepository;
        this.erpConnectorService = erpConnectorService;
        this.activationPipelineJobRepository = activationPipelineJobRepository;
        this.documentRepository = documentRepository;
        this.configService = configService;
    }

    PipelineDTO toDTO(Pipeline pipeline) {
        PipelineDTO dto = pipelineMapper.toDTO(pipeline);
        if (pipeline.getConfigJson() != null) {
            dto.setConfig(configService.deserializeConfig(pipeline));
        }

        if (pipeline.getConnectorId() != null) {
            dto.setConnectorName(erpConnectorService.connectorName(pipeline.getConnectorId()));
        }

        var lastRunOpt = pipelineRunRepository.findTopByTenantIdAndPipelineIdOrderByStartedAtDesc(pipeline.getTenantId(), pipeline.getId());
        lastRunOpt.ifPresent(run -> dto.setLastRunStats(pipelineRunMapper.toDTO(run)));

        activationPipelineJobRepository.findTopByPipelineIdOrderByStartedAtDesc(pipeline.getId())
                .ifPresent(job -> {
                    boolean failed = job.getStatus() != null && "FAILED".equals(job.getStatus().name());
                    boolean recovered = failed && lastRunOpt.isPresent()
                            && lastRunOpt.get().getStatus() == PipelineRunStatus.SUCCESS
                            && job.getFinishedAt() != null && lastRunOpt.get().getStartedAt() != null
                            && lastRunOpt.get().getStartedAt().isAfter(job.getFinishedAt());
                    if (recovered) return;
                    if (job.getStatus() != null) dto.setActivationStatus(job.getStatus().name());
                    dto.setActivationError(job.getErrorMessage());
                });

        try {
            dto.setDocumentCount(pipeline.getKind() == PipelineKind.COMMANDE
                    ? documentRepository.countByTenantIdAndPipelineIdAndRecordType(
                            pipeline.getTenantId(), pipeline.getId(), RecordType.COMMANDE)
                    : documentRepository.countByTenantIdAndPipelineId(pipeline.getTenantId(), pipeline.getId()));

            dto.setCurrentAnomalyCount(documentRepository.countByTenantIdAndPipelineIdAndStatus(
                    pipeline.getTenantId(), pipeline.getId(), DocumentStatus.ANOMALY));
        } catch (Exception e) {
            log.debug("Document count unavailable for pipeline {}: {}", pipeline.getId(), e.getMessage());
        }
        return dto;
    }
}
