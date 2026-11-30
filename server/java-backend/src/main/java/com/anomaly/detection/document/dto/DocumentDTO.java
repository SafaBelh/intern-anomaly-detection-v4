package com.anomaly.detection.document.dto;

import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.document.enums.RecordType;
import com.anomaly.detection.series.enums.Severity;
import lombok.Data;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Data
public class DocumentDTO {
    private UUID id;
    private UUID tenantId;
    private UUID pipelineId;
    private UUID connectorId;
    private String groupKey;
    private String groupLabel;
    private String sourceKey;
    private String budgetAxisKey;
    private Double amount;
    private LocalDate date;
    private com.anomaly.detection.document.enums.DocumentStatus status;
    private RecordType recordType;

    private String sourceStatus;
    private java.time.Instant receivedDate;
    private java.time.Instant validationDate;
    private String source;
    private Map<String, String> extraFields = new HashMap<>();
    private Boolean ignored;
    private String ignoreReason;
    private String createdBy = "import";

    private UUID seriesId;
    private Boolean isFinal;
    private Double mu;
    private Double sigma;
    private Double tolerancePct;
    private Integer toleranceDays;
    private Boolean useSeasonality;
    private String monthlyMu;

    private Double score;
    private Severity severity;
    private AnomalyType anomalyType;
    private String explanation;
    private Double referenceMu;
    private Double maxAcceptable;
}
