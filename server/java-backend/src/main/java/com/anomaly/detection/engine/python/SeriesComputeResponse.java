package com.anomaly.detection.engine.python;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
public class SeriesComputeResponse {
    private List<SeriesResult> series;

    @Data
    public static class SeriesResult {
        @JsonProperty("group_key")
        private String groupKey;

        @JsonProperty("group_label")
        private String groupLabel;

        @JsonProperty("group_key_extras")
        private java.util.Map<String, String> groupKeyExtras;

        private Integer n;
        private Double mu;
        private Double sigma;
        private Double cv;

        @JsonProperty("median_gap_days")
        private Integer medianGapDays;

        @JsonProperty("last_date")
        private String lastDate;

        @JsonProperty("monthly_mu")
        private java.util.Map<Integer, Double> monthlyMu;

        @JsonProperty("low_volume")
        private Boolean lowVolume;

        @JsonProperty("high_cv")
        private Boolean highCv;

        @JsonProperty("cluster_detected")
        private Boolean clusterDetected;

        @JsonProperty("cluster_message")
        private String clusterMessage;

        @JsonProperty("ignored_document_ids")
        private List<String> ignoredDocumentIds;

        @JsonProperty("noise_details")
        private List<NoiseDetail> noiseDetails;

        @JsonProperty("active_document_ids")
        private List<String> activeDocumentIds;

        @JsonProperty("use_seasonality")
        private Boolean useSeasonality;

        private Boolean flagged;

        @Data
        public static class NoiseDetail {
            private String id;
            private Double amount;
            private String date;
        }
    }
}
