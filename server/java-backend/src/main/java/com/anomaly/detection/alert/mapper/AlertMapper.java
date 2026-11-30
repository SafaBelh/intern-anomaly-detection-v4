package com.anomaly.detection.alert.mapper;
import com.anomaly.detection.alert.entity.Alert;

import com.anomaly.detection.alert.dto.AlertDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface AlertMapper {

    @Mapping(target = "seriesGroupKey",   ignore = true)
    @Mapping(target = "seriesGroupLabel", ignore = true)
    @Mapping(target = "seriesName",       ignore = true)
    AlertDTO toDTO(Alert entity);

    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "anomaly", ignore = true)
    @Mapping(target = "anomalyId", ignore = true)
    @Mapping(target = "pipelineId", ignore = true)
    @Mapping(target = "tenantId", ignore = true)
    @Mapping(target = "externalId", ignore = true)
    Alert toEntity(AlertDTO dto);
}
