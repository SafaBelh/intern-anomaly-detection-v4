package com.anomaly.detection.engine.python;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class DetectResponse {
    private Double score;
    private String severity;
    @JsonProperty("anomaly_type")
    private String anomalyType;
    private String explanation;
    @JsonProperty("reference_mu")
    private Double referenceMu;
    @JsonProperty("min_acceptable")
    private Double minAcceptable;
    @JsonProperty("max_acceptable")
    private Double maxAcceptable;

    private Boolean seasonal;

    public static DetectResponse fallback() {
        DetectResponse r = new DetectResponse();
        r.score = 0.0;
        r.severity = "OK";
        r.anomalyType = null;
        r.explanation = "Python engine unavailable — fallback score applied";
        return r;
    }
}
