package com.anomaly.detection.pipeline.mapper;
import com.anomaly.detection.pipeline.entity.Pipeline;

import com.anomaly.detection.pipeline.dto.PipelineDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface PipelineMapper {

    @Mapping(target = "config", ignore = true)
    @Mapping(target = "lastRunStats", ignore = true)
    PipelineDTO toDTO(Pipeline entity);

    @Mapping(target = "configJson", ignore = true)
    @Mapping(target = "lastRunAt", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "active", ignore = true)
    @Mapping(target = "tenantId", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "kind", ignore = true)
    Pipeline toEntity(PipelineDTO dto);
}
