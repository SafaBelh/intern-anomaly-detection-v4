package com.anomaly.detection.series.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class MlSummaryDTO {
    private int totalDocuments;
    private int anomalies;
    private double anomalyRate;
    private double suspiciousAmount;
    private double totalAmount;
    private int seriesCount;
    private int groupCount;
    private int minDocuments;

    private List<Map<String, Object>> monthly;
    private List<Map<String, Object>> anomalyByType;
    private List<Map<String, Object>> scoreDistribution;
    private List<Map<String, Object>> groupVolume;
    private List<Map<String, Object>> groupAnomalyRates;
    private List<Map<String, Object>> cvBySeries;
    private List<Map<String, Object>> muBands;
    private List<Map<String, Object>> scatter;
}
