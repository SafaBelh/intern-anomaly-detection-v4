package com.anomaly.detection.pipeline.repository;

import com.anomaly.detection.pipeline.entity.Pipeline;
import com.anomaly.detection.pipeline.enums.PipelineStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PipelineRepository extends JpaRepository<Pipeline, UUID> {

    Optional<Pipeline> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Pipeline> findFirstByTenantIdAndConnectorIdAndTemplateKey(UUID tenantId, UUID connectorId, String templateKey);
    List<Pipeline> findAllByTenantIdAndConnectorId(UUID tenantId, UUID connectorId);

    long countByTenantIdAndConnectorId(UUID tenantId, UUID connectorId);
    List<Pipeline> findAllByTenantId(UUID tenantId);
    List<Pipeline> findAllByTenantIdAndStatus(UUID tenantId, PipelineStatus status);
    void deleteByIdAndTenantId(UUID id, UUID tenantId);
    Page<Pipeline> findAllByTenantId(UUID tenantId, Pageable pageable);
    List<Pipeline> findAllByStatus(PipelineStatus status);
    long countByStatus(PipelineStatus status);
    long countByTenantId(UUID tenantId);
    long countByTenantIdAndStatus(UUID tenantId, PipelineStatus status);
}
