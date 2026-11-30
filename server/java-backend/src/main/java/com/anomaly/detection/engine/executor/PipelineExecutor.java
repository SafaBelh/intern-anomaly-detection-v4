package com.anomaly.detection.engine.executor;

import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.entity.PipelineRun;
import com.anomaly.detection.pipeline.enums.PipelineRunStatus;
import com.anomaly.detection.common.exception.PipelineExecutionException;
import com.anomaly.detection.engine.run.PostImportRescorer;
import com.anomaly.detection.pipeline.repository.PipelineRunRepository;
import com.anomaly.detection.tenant.repository.TenantErpConnectionRepository;
import com.anomaly.detection.common.exception.PythonEngineException;
import com.anomaly.detection.engine.python.PythonScriptRunner;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Component
public class PipelineExecutor {

    private static final Logger log = LoggerFactory.getLogger(PipelineExecutor.class);

    private final PipelineRunRepository pipelineRunRepository;
    private final ObjectMapper objectMapper;
    private final PythonScriptRunner pythonScriptRunner;
    private final PostImportRescorer postImportRescorer;
    private final GenericPipelineRunExecutor genericPipelineRunExecutor;
    private final TenantErpConnectionRepository tenantErpConnectionRepository;

    public PipelineExecutor(PipelineRunRepository pipelineRunRepository,
                            ObjectMapper objectMapper,
                            PythonScriptRunner pythonScriptRunner,
                            PostImportRescorer postImportRescorer,
                            GenericPipelineRunExecutor genericPipelineRunExecutor,
                            TenantErpConnectionRepository tenantErpConnectionRepository) {
        this.pipelineRunRepository = pipelineRunRepository;
        this.objectMapper = objectMapper;
        this.pythonScriptRunner = pythonScriptRunner;
        this.postImportRescorer = postImportRescorer;
        this.genericPipelineRunExecutor = genericPipelineRunExecutor;
        this.tenantErpConnectionRepository = tenantErpConnectionRepository;
    }

    @Transactional
    public PipelineRun execute(Pipeline pipeline, UUID tenantId) {
        log.info("Pipeline run started: id={} type={} tenant={}", pipeline.getId(), pipeline.getSourceType(), tenantId);
        Instant startedAt = Instant.now();

        if (pipeline.getActive() != null && !pipeline.getActive()) {
            log.warn("Pipeline {} is inactive — skipping run for tenant {}", pipeline.getId(), tenantId);
            throw new PipelineExecutionException("Pipeline is inactive");
        }

        PipelineRun run = new PipelineRun();
        run.setTenantId(tenantId);
        run.setPipelineId(pipeline.getId());
        run.setStartedAt(startedAt);
        run.setStatus(PipelineRunStatus.FAILED);

        run.setAnalysisEngine("PYTHON");
        run.setPythonExecutable(pythonScriptRunner.getResolvedExecutableOrNull());
        run.setConfigVersion(pipeline.getConfigVersion());
        run = pipelineRunRepository.save(run);

        try {
            PipelineConfigDTO config = deserializeConfig(pipeline);
            applyIsolatedSourceDb(pipeline, tenantId, config);

            return genericPipelineRunExecutor.execute(pipeline, tenantId, run, config, startedAt);

        } catch (PythonEngineException pe) {

            log.error("Pipeline run BLOCKED for pipeline {} — Python engine: {}", pipeline.getId(), pe.getMessage(), pe);
            run.setStatus(PipelineRunStatus.FAILED);
            run.setFinishedAt(Instant.now());
            run.setEngineError(pe.getMessage());
            run.setErrorMessage(pe.getMessage());
            pipelineRunRepository.save(run);
            throw pe;
        } catch (Exception e) {

            log.error("Pipeline run FAILED for pipeline {}: {}", pipeline.getId(), e.getMessage(), e);
            run.setStatus(PipelineRunStatus.FAILED);
            run.setFinishedAt(Instant.now());
            run.setErrorMessage(e.getMessage());
            pipelineRunRepository.save(run);
            throw new PipelineExecutionException("Pipeline run failed: " + e.getMessage(), e);
        }
    }

    private PipelineConfigDTO deserializeConfig(Pipeline pipeline) {
        try {
            return objectMapper.readValue(pipeline.getConfigJson(), PipelineConfigDTO.class);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize pipeline config: " + e.getMessage(), e);
        }
    }

    private void applyIsolatedSourceDb(Pipeline pipeline, UUID tenantId, PipelineConfigDTO config) {
        if (pipeline.getConnectorId() == null || config == null) return;
        tenantErpConnectionRepository.findByTenantIdAndConnectorId(tenantId, pipeline.getConnectorId())
            .filter(conn -> conn.getSourceJdbcUrl() != null && !conn.getSourceJdbcUrl().isBlank())
            .ifPresent(conn -> {
                config.setJdbcUrl(conn.getSourceJdbcUrl());
                if (conn.getSourceJdbcUsername() != null) config.setJdbcUsername(conn.getSourceJdbcUsername());
                if (conn.getSourceJdbcPassword() != null) config.setJdbcPassword(conn.getSourceJdbcPassword());
                config.setTenantIdColumn(null);
                log.info("Pipeline {} (tenant {}) reads from an isolated source DB — tenant-column filter disabled",
                        pipeline.getId(), tenantId);
            });
    }

    @org.springframework.transaction.annotation.Transactional
    public PostImportRescorer.RescoreResult rescoreUnmatched(Pipeline pipeline, UUID tenantId, PipelineConfigDTO config) {
        return postImportRescorer.rescoreUnmatched(pipeline, tenantId, config);
    }

    @org.springframework.transaction.annotation.Transactional
    public int refineSeriesPostDetection(Pipeline pipeline, UUID tenantId) {
        return postImportRescorer.refineSeriesPostDetection(pipeline, tenantId);
    }

}
