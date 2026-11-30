package com.anomaly.detection.pipeline.service;

import com.anomaly.detection.common.exception.PipelineNotFoundException;
import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.repository.PipelineRepository;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

@Service
public class PipelineConfigService {

    private final PipelineRepository pipelineRepository;
    private final ObjectMapper objectMapper;

    public PipelineConfigService(PipelineRepository pipelineRepository, ObjectMapper objectMapper) {
        this.pipelineRepository = pipelineRepository;
        this.objectMapper = objectMapper;
    }

    Pipeline loadPipeline(UUID pipelineId, UUID tenantId) {
        return pipelineRepository.findByIdAndTenantId(pipelineId, tenantId)
                .orElseThrow(() -> new PipelineNotFoundException(pipelineId.toString()));
    }

    PipelineConfigDTO deserializeConfig(Pipeline pipeline) {
        try {
            if (pipeline.getConfigJson() == null || pipeline.getConfigJson().isBlank()) {
                return new PipelineConfigDTO();
            }
            return objectMapper.readValue(pipeline.getConfigJson(), PipelineConfigDTO.class);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize pipeline config", e);
        }
    }

    void mergeConnectionConfig(PipelineConfigDTO dst, PipelineConfigDTO src) {
        if (src == null) return;
        if (src.getJdbcUrl() != null) dst.setJdbcUrl(src.getJdbcUrl());
        if (src.getJdbcUsername() != null) dst.setJdbcUsername(src.getJdbcUsername());
        if (src.getJdbcPassword() != null) dst.setJdbcPassword(src.getJdbcPassword());
        if (src.getTables() != null && !src.getTables().isEmpty()) dst.setTables(src.getTables());
        if (src.getJoins() != null && !src.getJoins().isEmpty()) dst.setJoins(src.getJoins());
        if (src.getConditions() != null && !src.getConditions().isEmpty()) dst.setConditions(List.copyOf(src.getConditions()));
        if (src.getApiEndpoint() != null) dst.setApiEndpoint(src.getApiEndpoint());
        if (src.getAuthHeader() != null) dst.setAuthHeader(src.getAuthHeader());
        if (src.getAuthToken() != null) dst.setAuthToken(src.getAuthToken());
    }

    void validateImportWindow(PipelineConfigDTO config) {
        if (config == null || config.getImportStartDate() == null || config.getImportEndDate() == null) return;
        if (config.getImportStartDate().isAfter(config.getImportEndDate())) {
            throw new IllegalArgumentException("importStartDate must be before or equal to importEndDate");
        }
    }
}
