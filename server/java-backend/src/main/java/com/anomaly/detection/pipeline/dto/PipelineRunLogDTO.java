package com.anomaly.detection.pipeline.dto;

import com.anomaly.detection.pipeline.enums.PipelineRunLogStatus;
import lombok.Data;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
public class PipelineRunLogDTO {
    private UUID id;
    private UUID runId;
    private UUID tenantId;
    private String rawSummary;
    private PipelineRunLogStatus status;
    private String reason;
    private Instant createdAt;
    private List<PipelineRunError> errors;
    private String category;
    private String groupKey;
    private Double amount;
    private java.time.LocalDate documentDate;
    private String rawDataJson;
}
