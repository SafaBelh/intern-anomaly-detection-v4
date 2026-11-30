package com.anomaly.detection.series.dto;

import com.anomaly.detection.pipeline.enums.PipelineKind;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
public class SeriesAnalysisDTO {
    private String id;
    private PipelineKind kind;
    private String displayName;
    private String groupKey;

    private List<Dimension> dimensions = new ArrayList<>();
    private String groupLabel;

    public record Dimension(String key, String value) {}

    private Integer count;
    private Double realisedYtd;
    private Double total;
    private Double average;

    private Boolean seasonal;
    private String rhythm;
    private Integer medianGapDays;
    private Double tolerancePct;
    private Integer toleranceDays;

    private Double mu;
    private Double cv;
    private Double seasonalLow;
    private Double seasonalHigh;
    private Map<Integer, Double> monthlyMu;
    private Map<Integer, Double> monthlyForecast;
    private List<Map<String, Object>> monthlyBehavior;

    private Integer anomalyCount;
    private Double suspiciousAmount;
    private Integer alertCount;
    private List<Integer> anomalyMonths;

    private String forecastNextDate;
    private Double forecastNextAmount;

    private Double budgetAllocated;
    private Double budgetRemaining;

    private String status;
}
