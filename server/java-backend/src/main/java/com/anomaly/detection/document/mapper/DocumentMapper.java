package com.anomaly.detection.document.mapper;
import com.anomaly.detection.document.entity.Document;

import com.anomaly.detection.document.dto.DocumentDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.AfterMapping;
import org.mapstruct.MappingTarget;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Mapper(componentModel = "spring")
public interface DocumentMapper {

    ObjectMapper EXTRA_FIELDS_MAPPER = new ObjectMapper();

    @Mapping(target = "extraFields",    ignore = true)

    @Mapping(target = "mu",             ignore = true)
    @Mapping(target = "sigma",          ignore = true)
    @Mapping(target = "tolerancePct",   ignore = true)
    @Mapping(target = "toleranceDays",  ignore = true)
    @Mapping(target = "useSeasonality", ignore = true)
    @Mapping(target = "monthlyMu",      ignore = true)
    @Mapping(target = "score",          ignore = true)
    @Mapping(target = "severity",       ignore = true)
    @Mapping(target = "anomalyType",    ignore = true)
    @Mapping(target = "explanation",    ignore = true)
    @Mapping(target = "referenceMu",    ignore = true)
    @Mapping(target = "maxAcceptable",  ignore = true)
    @Mapping(target = "isFinal",        source = "final")
    DocumentDTO toDTO(Document entity);

    @Mapping(target = "extraData",   ignore = true)
    @Mapping(target = "importedAt",  ignore = true)
    @Mapping(target = "createdAt",   ignore = true)
    @Mapping(target = "ignored",     ignore = true)
    @Mapping(target = "ignoreReason",ignore = true)
    @Mapping(target = "tenantId",    ignore = true)
    @Mapping(target = "pipelineId",  ignore = true)
    @Mapping(target = "externalId",  ignore = true)
    @Mapping(target = "status",      ignore = true)
    @Mapping(target = "final",       source = "isFinal")
    Document toEntity(DocumentDTO dto);

    @AfterMapping
    default void mapExtraFields(Document entity, @MappingTarget DocumentDTO dto) {
        if (entity.getExtraData() != null && !entity.getExtraData().isEmpty()) {
            try {
                Map<String, String> map = EXTRA_FIELDS_MAPPER.readValue(
                        entity.getExtraData(),
                        new TypeReference<Map<String, String>>() {});
                dto.setExtraFields(map);
            } catch (Exception _) { /* malformed extra-data JSON; leave extra fields unset */ }
        }
    }
}
