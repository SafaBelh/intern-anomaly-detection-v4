package com.anomaly.detection.alert.dto;

import com.anomaly.detection.alert.enums.AlertStatus;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import lombok.Data;
import java.time.LocalDate;
import java.util.UUID;

@Data
public class AlertDTO {
    private UUID id;
    private UUID seriesId;
    private UUID documentId;
    private AnomalyType anomalyType;
    private Double score;
    private Severity severity;
    private String explanation;
    private LocalDate detectionDate;
    private LocalDate expectedDate;
    private Double actualAmount;
    private Double referenceMu;
    private Double maxAcceptable;
    private AlertStatus status;
    private UUID pipelineId;
    private UUID connectorId;

    private String seriesGroupKey;
    private String seriesGroupLabel;
    private String seriesName;
}
