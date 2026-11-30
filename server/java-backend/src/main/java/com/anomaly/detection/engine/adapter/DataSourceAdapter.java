package com.anomaly.detection.engine.adapter;

import com.anomaly.detection.pipeline.dto.config.PipelineConfigDTO;
import com.anomaly.detection.pipeline.entity.Pipeline;

import java.util.List;
import java.util.Map;

public interface DataSourceAdapter {

    List<Map<String, String>> fetch(Pipeline pipeline, PipelineConfigDTO config, java.time.LocalDate since);

    default List<Map<String, String>> fetchByKeys(Pipeline pipeline, PipelineConfigDTO config, List<String> sourceKeys) {
        throw new UnsupportedOperationException("Key-based reconcile is not supported by this source type");
    }

    PreviewResult preview(PipelineConfigDTO config);

    record PreviewResult(List<String> columns, List<Map<String, String>> sampleRows) {}
}
