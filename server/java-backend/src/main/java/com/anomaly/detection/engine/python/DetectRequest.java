package com.anomaly.detection.engine.python;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.Map;

@Data
public class DetectRequest {
    private Double amount;
    private String date;

    @JsonProperty("mu")
    private Double mu;

    @JsonProperty("sigma")
    private Double sigma;

    @JsonProperty("tolerance_pct")
    private Double tolerancePct;

    @JsonProperty("tolerance_days")
    private Integer toleranceDays;

    @JsonProperty("use_seasonality")
    private Boolean useSeasonality;

    @JsonProperty("monthly_mu")
    private Map<Integer, Double> monthlyMu;

    @JsonProperty("median_gap_days")
    private Integer medianGapDays;

    @JsonProperty("last_date")
    private String lastDate;
}
