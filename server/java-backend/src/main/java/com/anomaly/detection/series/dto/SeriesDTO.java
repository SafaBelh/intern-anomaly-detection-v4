package com.anomaly.detection.series.dto;

import lombok.Data;
import com.anomaly.detection.pipeline.enums.PipelineKind;
import com.anomaly.detection.series.enums.SeriesState;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
public class SeriesDTO {
    private UUID id;
    private PipelineKind kind;
    private String templateKey;
    private String displayName;
    private String groupKey;
    private String groupLabel;
    private List<String> groupCols;
    private Integer n;
    private Double mu;
    private Double sigma;
    private Double cv;
    private Integer medianGapDays;
    private String rhythm;
    private LocalDate lastDate;
    private Boolean useSeasonality;
    private Double tolerancePct;
    private Integer toleranceDays;
    private Boolean forecastStartToday;
    private Boolean active;
    private SeriesState state;

    private Boolean lowVolume;
    private Boolean highCv;
    private Boolean clusterDetected;
    private String clusterMessage;
    private Boolean flagged;

    private Map<String, String> groupKeyExtras;

    private Map<Integer, Double> monthlyMuMap;

    private Double seasonalLow;
    private Double seasonalHigh;
    private List<Double> monthlyProfile;
    private List<Map<String, Object>> monthlyBehavior;
    private String budgetCode;
    private String budgetLabel;
    private Double totalAmountYtd;

    private List<UUID> ignoredDocumentIds;
    private List<NoiseDetailDTO> noiseDetails;
    private List<UUID> activeDocumentIds;

    @Data
    public static class NoiseDetailDTO {
        private String id;
        private Double amount;
        private String date;
    }
}
