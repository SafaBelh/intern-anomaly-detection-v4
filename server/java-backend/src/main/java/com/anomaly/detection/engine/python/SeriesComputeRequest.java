package com.anomaly.detection.engine.python;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
public class SeriesComputeRequest {

    @JsonProperty("group_cols")
    private List<String> groupCols;

    private List<DocumentRow> documents;

    @Data
    public static class DocumentRow {
        private String id;

        @JsonProperty("group_key")
        private String groupKey;

        @JsonProperty("group_label")
        private String groupLabel;

        @JsonProperty("group_key_extras")
        private java.util.Map<String, String> groupKeyExtras;

        private Double amount;
        private String date;

        @JsonProperty("extra_fields")
        private java.util.Map<String, String> extraFields;
    }
}
