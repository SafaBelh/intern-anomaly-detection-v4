package com.anomaly.detection.pipeline.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.UUID;

@Data
public class AutoPipelineRequest {
    @NotBlank
    private String name;

    @NotNull
    private UUID connectorId;

    @NotBlank
    private String templateKey;

    private String scheduleMode;
    private String cronExpression;

    private Double tolerancePct;
    private Integer toleranceDays;
}
