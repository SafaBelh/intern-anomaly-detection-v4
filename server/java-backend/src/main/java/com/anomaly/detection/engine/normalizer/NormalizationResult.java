package com.anomaly.detection.engine.normalizer;

import com.anomaly.detection.document.dto.DocumentDTO;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Getter
@Setter
public class NormalizationResult {
    private List<DocumentDTO> validDocuments = new ArrayList<>();
    private List<SkippedRow> skippedRows = new ArrayList<>();

    @Getter
    @Setter
    public static class SkippedRow {
        private Map<String, String> rawData;
        private String reason;
        private int lineNumber;

        public SkippedRow(Map<String, String> rawData, String reason, int lineNumber) {
            this.rawData = rawData;
            this.reason = reason;
            this.lineNumber = lineNumber;
        }
    }
}
