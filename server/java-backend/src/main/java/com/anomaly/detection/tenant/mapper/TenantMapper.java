package com.anomaly.detection.tenant.mapper;
import com.anomaly.detection.tenant.entity.Tenant;

import com.anomaly.detection.tenant.dto.TenantDTO;
import com.anomaly.detection.tenant.dto.TenantResponseDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface TenantMapper {

    TenantDTO toDTO(Tenant entity);

    TenantResponseDTO toResponseDTO(Tenant entity);

    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "automationEnabled", ignore = true)
    @Mapping(target = "passwordHash", ignore = true)
    Tenant toEntity(TenantDTO dto);

    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "passwordHash", ignore = true)
    void updateEntity(TenantDTO dto, @MappingTarget Tenant entity);
}
