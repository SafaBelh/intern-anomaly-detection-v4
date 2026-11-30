package com.anomaly.detection.pipeline.mapper;
import com.anomaly.detection.pipeline.entity.PipelineRunLog;

import com.anomaly.detection.pipeline.dto.PipelineRunLogDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface PipelineRunLogMapper {

    @Mapping(target = "errors", ignore = true)
    PipelineRunLogDTO toDTO(PipelineRunLog entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "errorsJson", ignore = true)
    PipelineRunLog toEntity(PipelineRunLogDTO dto);
}
