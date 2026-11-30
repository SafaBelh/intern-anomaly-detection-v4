package com.anomaly.detection.series.dto;

import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
public class AnomalyDTO {
    private UUID id;
    private UUID documentId;
    private UUID seriesId;
    private UUID tenantId;
    private UUID pipelineId;

    private Double score;
    private Severity severity;
    private AnomalyType anomalyType;
    private String explanation;
    private Double referenceMu;
    private Double maxAcceptable;
    private com.anomaly.detection.series.enums.AnomalyStatus status;
    private Instant detectedAt;

    private Double documentAmount;
    private String documentDate;
    private String documentGroupKey;

    private String recordType;

    private String seriesName;
    private String seriesGroupKey;
    private String seriesGroupLabel;
}
