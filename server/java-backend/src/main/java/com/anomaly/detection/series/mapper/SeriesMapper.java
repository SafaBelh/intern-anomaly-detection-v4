package com.anomaly.detection.series.mapper;
import com.anomaly.detection.series.entity.Series;

import com.anomaly.detection.series.dto.SeriesDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface SeriesMapper {

    @Mapping(target = "groupCols",       ignore = true)
    @Mapping(target = "groupKeyExtras",  ignore = true)
    @Mapping(target = "monthlyMuMap",    ignore = true)
    @Mapping(target = "lowVolume",       ignore = true)
    @Mapping(target = "highCv",          ignore = true)
    @Mapping(target = "clusterDetected", ignore = true)
    @Mapping(target = "clusterMessage",  ignore = true)
    @Mapping(target = "flagged",         ignore = true)
    @Mapping(target = "activeDocumentIds", ignore = true)
    @Mapping(target = "ignoredDocumentIds", ignore = true)
    @Mapping(target = "noiseDetails",    ignore = true)
    @Mapping(target = "rhythm",          ignore = true)
    SeriesDTO toDTO(Series entity);

    @Mapping(target = "groupCols",      ignore = true)
    @Mapping(target = "monthlyMu",      ignore = true)
    @Mapping(target = "groupKeyExtras", ignore = true)
    @Mapping(target = "tenantId",       ignore = true)
    @Mapping(target = "pipelineId",     ignore = true)
    @Mapping(target = "updatedAt",      ignore = true)
    Series toEntity(SeriesDTO dto);

    @Mapping(target = "groupCols",      ignore = true)
    @Mapping(target = "monthlyMu",      ignore = true)
    @Mapping(target = "groupKeyExtras", ignore = true)
    @Mapping(target = "tenantId",       ignore = true)
    @Mapping(target = "pipelineId",     ignore = true)
    @Mapping(target = "id",             ignore = true)
    @Mapping(target = "updatedAt",      ignore = true)
    void updateEntity(SeriesDTO dto, @MappingTarget Series entity);
}
