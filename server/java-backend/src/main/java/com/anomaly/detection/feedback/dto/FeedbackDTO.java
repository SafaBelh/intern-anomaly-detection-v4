package com.anomaly.detection.feedback.dto;

import com.anomaly.detection.alert.enums.AlertStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.Instant;
import java.util.UUID;

@Data
public class FeedbackDTO {
    private UUID id;
    private UUID alertId;
    private UUID seriesId;

    @NotNull
    private AlertStatus decision;

    private String comment;

    private Double oldTolerancePct;
    private Double newTolerancePct;
    private Integer oldToleranceDays;
    private Integer newToleranceDays;
    private Instant createdAt;
}
