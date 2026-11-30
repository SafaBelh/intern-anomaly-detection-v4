package com.anomaly.detection.pipeline.dto;

import com.anomaly.detection.pipeline.enums.PipelineRunStatus;
import lombok.Data;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
public class PipelineRunDTO {
    private UUID id;
    private UUID pipelineId;
    private Instant startedAt;
    private Instant finishedAt;
    private PipelineRunStatus status;
    private Integer documentsImported;
    private Integer documentsSkipped;
    private Integer documentsDuplicates;
    private Integer documentsFiltered;
    private Integer anomaliesDetected;
    private Integer alertsCreated;
    private String errorMessage;
    private List<PipelineRunError> errors;

    private String analysisEngine;
    private String pythonExecutable;
    private String engineError;
}
