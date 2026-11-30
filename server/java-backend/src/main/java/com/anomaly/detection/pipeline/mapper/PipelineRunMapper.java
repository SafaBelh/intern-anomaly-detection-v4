package com.anomaly.detection.pipeline.mapper;
import com.anomaly.detection.pipeline.entity.PipelineRun;

import com.anomaly.detection.pipeline.dto.PipelineRunDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedSourcePolicy = ReportingPolicy.IGNORE)
public interface PipelineRunMapper {

    @Mapping(target = "errors", ignore = true)
    PipelineRunDTO toDTO(PipelineRun entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "tenantId", ignore = true)
    @Mapping(target = "configVersion", ignore = true)
    PipelineRun toEntity(PipelineRunDTO dto);
}
