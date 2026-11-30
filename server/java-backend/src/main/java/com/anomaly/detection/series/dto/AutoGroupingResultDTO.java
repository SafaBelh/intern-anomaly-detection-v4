package com.anomaly.detection.series.dto;

import lombok.Data;
import java.util.List;

@Data
public class AutoGroupingResultDTO {
    private List<String> selectedGroupCols;
    private String decision;
    private String explanation;

    private Integer seriesCount;
    private Double avgCv;
    private Integer flaggedCount;
    private Integer noiseCount;

    private Integer altSeriesCount;
    private Double altAvgCv;
    private Integer altFlaggedCount;
    private Integer altNoiseCount;

    private List<SeriesDTO> series;
}
