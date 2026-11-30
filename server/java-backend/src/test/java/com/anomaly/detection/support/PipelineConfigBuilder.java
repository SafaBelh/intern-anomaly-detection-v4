package com.anomaly.detection.support;

import com.anomaly.detection.pipeline.dto.config.FieldMappingDTO;
import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;

import java.util.List;

public final class PipelineConfigBuilder {
    private final PipelineConfigDTO config = new PipelineConfigDTO();

    public PipelineConfigBuilder() {
        FieldMappingDTO mapping = new FieldMappingDTO();
        mapping.setAmount("amount_col");
        mapping.setDate("date_col");
        mapping.setStatus("status_col");
        config.setFieldMapping(mapping);
        config.setGroupByCols(List.of("supplier"));
        config.setEnabledChecks(List.of("AMOUNT"));
    }

    public static PipelineConfigBuilder aPipelineConfig() { return new PipelineConfigBuilder(); }
    public PipelineConfigDTO build() { return config; }
}
