package com.anomaly.detection.alert.dto;

import com.anomaly.detection.alert.enums.AlertStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateAlertStatusRequest(
    @NotNull(message = "status is required")
    AlertStatus status
) {}
