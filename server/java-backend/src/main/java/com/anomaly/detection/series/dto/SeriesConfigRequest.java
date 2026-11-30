package com.anomaly.detection.series.dto;

public record SeriesConfigRequest(
        Double tolerancePct,
        Integer toleranceDays,
        Boolean forecastStartToday,
        Boolean active
) {}
