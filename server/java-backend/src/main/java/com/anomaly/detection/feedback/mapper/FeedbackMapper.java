package com.anomaly.detection.feedback.mapper;
import com.anomaly.detection.feedback.entity.Feedback;

import com.anomaly.detection.feedback.dto.FeedbackDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface FeedbackMapper {
    FeedbackDTO toDTO(Feedback entity);

    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "pipelineId", ignore = true)
    @Mapping(target = "tenantId", ignore = true)
    Feedback toEntity(FeedbackDTO dto);
}
