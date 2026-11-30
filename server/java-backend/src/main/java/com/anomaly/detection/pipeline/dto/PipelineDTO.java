package com.anomaly.detection.pipeline.dto;

import com.anomaly.detection.pipeline.enums.PipelineStatus;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.pipeline.enums.SourceType;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.Instant;
import java.util.UUID;

@Data
public class PipelineDTO {
    private UUID id;

    @NotBlank
    private String name;

    @NotNull
    private SourceType sourceType;

    private UUID tenantId;
    private PipelineStatus status;
    private PipelineConfigDTO config;
    private Instant lastRunAt;
    private PipelineRunDTO lastRunStats;
    private UUID connectorId;

    private String connectorName;
    private String externalId;
    private String templateKey;
    private PipelineKind kind;
    private Boolean isCustom;

    private String activationStatus;
    private String activationError;

    private Long documentCount;

    private Long currentAnomalyCount;
}
