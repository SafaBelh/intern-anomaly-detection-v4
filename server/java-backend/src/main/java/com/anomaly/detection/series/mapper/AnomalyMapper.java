package com.anomaly.detection.series.mapper;
import com.anomaly.detection.series.enums.AnomalyStatus;
import com.anomaly.detection.series.enums.AnomalyType;
import com.anomaly.detection.series.enums.Severity;
import com.anomaly.detection.series.entity.Anomaly;

import com.anomaly.detection.series.dto.AnomalyDTO;
import com.anomaly.detection.engine.python.DetectResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", imports = {AnomalyType.class, Severity.class, AnomalyStatus.class})
public interface AnomalyMapper {

    @Mapping(target = "id",          ignore = true)
    @Mapping(target = "tenantId",    ignore = true)
    @Mapping(target = "documentId",   ignore = true)
    @Mapping(target = "seriesId",    ignore = true)
    @Mapping(target = "detectedAt",  ignore = true)
    @Mapping(target = "status",      ignore = true)
    @Mapping(target = "severity",    expression = "java(parseSeverity(response.getSeverity()))")
    @Mapping(target = "anomalyType", expression = "java(parseAnomalyType(response.getAnomalyType()))")
    Anomaly toEntity(DetectResponse response);

    @Mapping(target = "documentAmount",   ignore = true)
    @Mapping(target = "documentDate",     ignore = true)
    @Mapping(target = "documentGroupKey", ignore = true)
    @Mapping(target = "seriesName",       ignore = true)
    @Mapping(target = "seriesGroupKey",   ignore = true)
    @Mapping(target = "seriesGroupLabel", ignore = true)
    AnomalyDTO toDTO(Anomaly entity);

    default Severity parseSeverity(String value) {
        if (value == null || value.isBlank()) return Severity.OK;
        try {
            return Severity.valueOf(value);
        } catch (IllegalArgumentException _) {
            return Severity.OK;
        }
    }

    default AnomalyType parseAnomalyType(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return AnomalyType.valueOf(value);
        } catch (IllegalArgumentException _) {
            return null;
        }
    }
}
