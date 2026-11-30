package com.anomaly.detection.pipeline.dto.config;

import lombok.Data;

@Data
public class TableConfigDTO {
    private String name;
    private String alias;

    private String csvFilePath;
}
