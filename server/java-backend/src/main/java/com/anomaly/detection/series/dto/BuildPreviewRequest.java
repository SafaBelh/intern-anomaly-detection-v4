package com.anomaly.detection.series.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record BuildPreviewRequest(
        @NotEmpty(message = "groupCols cannot be empty") List<String> groupCols
) {}
